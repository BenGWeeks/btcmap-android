package org.btcmap.comment

import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import org.btcmap.db.table.comment.Comment
import org.btcmap.platform.currentLanguage
import org.junit.Assert
import org.junit.Test
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

class CommentExtTest {

    private fun comment(
        createdAt: String,
        authorId: Long? = null,
    ): Comment = Comment(
        id = 7L,
        placeId = 100L,
        comment = "Great coffee!",
        createdAt = Instant.parse(createdAt),
        updatedAt = Instant.parse(createdAt),
        authorId = authorId,
    )

    private fun expectedDate(
        createdAt: String,
        timeZone: String,
        language: String = currentLanguage(),
    ): String =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
            .withLocale(Locale.forLanguageTag(language))
            .withZone(ZoneId.of(timeZone))
            .format(java.time.Instant.ofEpochSecond(Instant.parse(createdAt).epochSeconds))

    @Test
    fun toAdapterItem_copiesIdAndComment() {
        val item = comment("2024-06-01T10:00:00Z").toAdapterItem(TimeZone.of("UTC"))

        Assert.assertEquals(7L, item.id)
        Assert.assertEquals("Great coffee!", item.comment)
    }

    @Test
    fun toAdapterItems_mapsCommentsImmediatelyWithoutAuthorNames() {
        val comments = listOf(
            comment("2024-06-01T10:00:00Z", authorId = 42L),
            comment("2024-06-01T11:00:00Z"),
        )

        val items = comments.toAdapterItems(commentDateFormatter("UTC"))
            .withAuthorName(
                authorId = 42L,
                name = "satoshi",
                avatarUrl = "https://api.example/v4/users/42/avatar",
            )

        Assert.assertEquals(42L, items[0].authorId)
        Assert.assertEquals("satoshi", items[0].authorName)
        Assert.assertEquals(
            "https://api.example/v4/users/42/avatar",
            items[0].authorAvatarUrl,
        )
        Assert.assertNull(items[1].authorId)
        Assert.assertNull(items[1].authorName)
        Assert.assertNull(items[1].authorAvatarUrl)
    }

    @Test
    fun resolveAuthorNames_reportsDistinctAuthorsAsEachLookupFinishes() = runTest {
        val comments = listOf(
            comment("2024-06-01T10:00:00Z", authorId = 42L),
            comment("2024-06-01T11:00:00Z", authorId = 42L),
            comment("2024-06-01T12:00:00Z", authorId = 43L),
            comment("2024-06-01T13:00:00Z"),
        )
        val slow = CompletableDeferred<String?>()
        val lookups = mutableListOf<Long>()
        val resolved = mutableListOf<Pair<Long, String>>()

        val job = launch {
            comments.resolveAuthorNames(
                loadAuthorName = { id ->
                    lookups += id
                    when (id) {
                        42L -> "satoshi"
                        43L -> slow.await()
                        else -> null
                    }
                },
                onResolved = { id, name -> resolved += id to name },
            )
        }

        runCurrent()
        // The fast author is reported while the slow lookup is still pending.
        Assert.assertEquals(listOf(42L to "satoshi"), resolved)

        slow.complete("alice")
        job.join()

        Assert.assertEquals(setOf(42L, 43L), lookups.toSet())
        Assert.assertEquals(2, lookups.size)
        Assert.assertEquals(
            mapOf(42L to "satoshi", 43L to "alice"),
            resolved.toMap(),
        )
    }

    @Test
    fun resolveAuthorNames_ignoresFailuresAndBlankNames() = runTest {
        val comments = listOf(
            comment("2024-06-01T10:00:00Z", authorId = 42L),
            comment("2024-06-01T11:00:00Z", authorId = 43L),
            comment("2024-06-01T12:00:00Z", authorId = 44L),
        )
        val resolved = mutableListOf<Pair<Long, String>>()

        comments.resolveAuthorNames(
            loadAuthorName = { id ->
                when (id) {
                    42L -> "satoshi"
                    43L -> throw RuntimeException("offline")
                    else -> "  "
                }
            },
            onResolved = { id, name -> resolved += id to name },
        )

        Assert.assertEquals(listOf(42L to "satoshi"), resolved)
    }

    @Test
    fun toAdapterItem_formatsDateInTheGivenZone() {
        val createdAt = "2024-06-01T23:30:00Z"
        val tokyo = TimeZone.of("Asia/Tokyo")

        val item = comment(createdAt).toAdapterItem(tokyo)

        Assert.assertEquals(expectedDate(createdAt, tokyo.id), item.localizedDate)
    }

    /**
     * A comment posted shortly before midnight UTC lands on the next day for a
     * user east of UTC; before the zone conversion it kept the UTC date.
     */
    @Test
    fun toAdapterItem_doesNotKeepTheApiZoneDate() {
        val createdAt = "2024-06-01T23:30:00Z"

        val utcDate = comment(createdAt).toAdapterItem(TimeZone.of("UTC")).localizedDate
        val tokyoDate = comment(createdAt).toAdapterItem(TimeZone.of("Asia/Tokyo")).localizedDate

        Assert.assertNotEquals(utcDate, tokyoDate)
    }

    /**
     * A comment posted shortly after midnight UTC lands on the previous day for
     * a user west of UTC; the zone must be applied in both directions.
     */
    @Test
    fun toAdapterItem_formatsTheDateInAZoneWestOfUtc() {
        val createdAt = "2024-06-01T00:30:00Z"
        val losAngeles = TimeZone.of("America/Los_Angeles")

        val item = comment(createdAt).toAdapterItem(losAngeles)

        Assert.assertEquals(expectedDate(createdAt, losAngeles.id), item.localizedDate)
        Assert.assertNotEquals(
            comment(createdAt).toAdapterItem(TimeZone.of("UTC")).localizedDate,
            item.localizedDate,
        )
    }

    @Test
    fun toAdapterItem_keepsTheDateWhenNoConversionIsNeeded() {
        val createdAt = "2024-06-01T10:00:00Z"

        val item = comment(createdAt).toAdapterItem(TimeZone.of("UTC"))

        Assert.assertEquals(expectedDate(createdAt, "UTC"), item.localizedDate)
    }

    /**
     * The formatter is rebuilt per call so it follows the language it is given
     * (the device language in production) instead of the one active at startup.
     */
    @Test
    fun toAdapterItem_formatsTheDateInTheGivenLocale() {
        val createdAt = "2024-06-01T10:00:00Z"
        val utc = TimeZone.of("UTC")

        val us = comment(createdAt).toAdapterItem(utc, "en-US")
        val germany = comment(createdAt).toAdapterItem(utc, "de-DE")

        Assert.assertEquals(expectedDate(createdAt, utc.id, "en-US"), us.localizedDate)
        Assert.assertEquals(expectedDate(createdAt, utc.id, "de-DE"), germany.localizedDate)
        Assert.assertNotEquals(us.localizedDate, germany.localizedDate)
    }
}
