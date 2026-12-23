package org.btcmap.map

import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.btcmap.db.table.event.Event
import org.btcmap.db.table.place.Marker
import org.btcmap.json.parseJson
import org.junit.Assert
import org.junit.Test
import kotlin.time.Instant

class MarkerGeoJsonTest {
    private val now = Instant.parse("2026-06-01T00:00:00Z")

    @Test
    fun isBoosted_trueForFutureBoost() {
        val marker = marker(boostedUntil = Instant.parse("2026-06-02T00:00:00Z"))

        Assert.assertTrue(marker.isBoosted(now))
    }

    @Test
    fun isBoosted_falseForExpiredBoost() {
        val marker = marker(boostedUntil = Instant.parse("2026-05-31T23:59:59Z"))

        Assert.assertFalse(marker.isBoosted(now))
    }

    @Test
    fun isBoosted_falseWhenBoostIsNull() {
        val marker = marker(boostedUntil = null)

        Assert.assertFalse(marker.isBoosted(now))
    }

    @Test
    fun markerImageName_usesBoostedVariantOnlyWhileActive() {
        val active = marker(boostedUntil = Instant.parse("2026-06-02T00:00:00Z"))
        val expired = marker(boostedUntil = Instant.parse("2026-05-31T23:59:59Z"))

        Assert.assertTrue(active.markerImageName(now).endsWith("-boosted"))
        Assert.assertFalse(expired.markerImageName(now).contains("-boosted"))
    }

    @Test
    fun markerName_preservesBoostAndCommentCountWhenVerificationIsOld() {
        Assert.assertEquals(
            "merchant-marker-cafe-outdated-boosted-b9p",
            merchantMarkerImageName("cafe", boosted = true, outdated = true, comments = 11),
        )
        Assert.assertEquals(
            "merchant-marker-cafe-outdated",
            merchantMarkerImageName("cafe", boosted = false, outdated = true, comments = 0),
        )
    }

    @Test
    fun toMarkerGeoJson_marksExpiredBoostAsNotBoosted() {
        val json = listOf(marker(boostedUntil = Instant.parse("2026-05-31T23:59:59Z")))
            .toMarkerGeoJson(now)

        Assert.assertTrue(json.contains("\"boosted\":false"))
    }

    @Test
    fun isOutdated_trueWhenNeverVerified() {
        val marker = marker(boostedUntil = null, verifiedAt = null)

        Assert.assertTrue(marker.isOutdated(now))
    }

    @Test
    fun isOutdated_trueWhenVerifiedOverAYearAgo() {
        val marker = marker(
            boostedUntil = null,
            verifiedAt = Instant.parse("2025-05-31T00:00:00Z"),
        )

        Assert.assertTrue(marker.isOutdated(now))
    }

    @Test
    fun isOutdated_falseWhenVerifiedWithinTheLastYear() {
        val marker = marker(
            boostedUntil = null,
            verifiedAt = Instant.parse("2026-05-01T00:00:00Z"),
        )

        Assert.assertFalse(marker.isOutdated(now))
    }

    @Test
    fun toMarkerGeoJson_escapesSpecialCharactersInTheIcon() {
        // The icon name comes from the API unchecked, so a character that is
        // special in JSON must not be able to corrupt the whole collection.
        val icon = "a\"b\\c\nd\te"

        val json = listOf(marker(boostedUntil = null, icon = icon)).toMarkerGeoJson(now)

        val properties = parseJson(json).jsonObject
            .getValue("features").jsonArray[0].jsonObject
            .getValue("properties").jsonObject
        Assert.assertEquals(icon, properties.getValue("iconId").jsonPrimitive.content)
    }

    @Test
    fun toMarkerGeoJson_carriesTheRequestedKind() {
        val merchant = parseJson(listOf(marker(boostedUntil = null)).toMarkerGeoJson(now))
            .jsonObject.getValue("features").jsonArray[0].jsonObject
            .getValue("properties").jsonObject
        val exchange = parseJson(
            listOf(marker(boostedUntil = null))
                .toMarkerGeoJson(now, MAP_OBJECT_KIND_EXCHANGE),
        ).jsonObject.getValue("features").jsonArray[0].jsonObject
            .getValue("properties").jsonObject

        Assert.assertEquals(
            MAP_OBJECT_KIND_MERCHANT,
            merchant.getValue("kind").jsonPrimitive.content,
        )
        Assert.assertEquals(
            MAP_OBJECT_KIND_EXCHANGE,
            exchange.getValue("kind").jsonPrimitive.content,
        )
    }


    @Test
    fun eventPinGlyph_givesMeetupsAndConferencesTheirOwnIcons() {
        Assert.assertEquals(EVENT_MEETUP_ICON, eventPinGlyph("meetup"))
        Assert.assertEquals(EVENT_MEETUP_ICON, eventPinGlyph(" Meetup "))
        Assert.assertEquals(EVENT_CONFERENCE_ICON, eventPinGlyph("conference"))
        Assert.assertEquals(EVENT_CONFERENCE_ICON, eventPinGlyph("CONFERENCE"))
    }

    @Test
    fun eventPinGlyph_fallsBackToTheUniversalEventIcon() {
        Assert.assertEquals(EVENT_ICON, eventPinGlyph("other"))
        Assert.assertEquals(EVENT_ICON, eventPinGlyph("festival"))
        Assert.assertEquals(EVENT_ICON, eventPinGlyph(""))
        Assert.assertEquals(EVENT_ICON, eventPinGlyph(null))
    }

    @Test
    fun eventGeoJson_carriesTheNormalizedType() {
        val event = Event(
            id = 1L,
            lat = 1.0,
            lon = 2.0,
            name = "Meetup",
            website = null,
            startsAt = now,
            endsAt = null,
            type = "Conference",
        )

        val properties = parseJson(listOf(event).toEventGeoJson())
            .jsonObject.getValue("features").jsonArray[0].jsonObject
            .getValue("properties").jsonObject

        Assert.assertEquals("conference", properties.getValue("type").jsonPrimitive.content)
    }

    @Test
    fun eventGeoJson_marksUnknownTypesAsOther() {
        val event = Event(
            id = 1L,
            lat = 1.0,
            lon = 2.0,
            name = "Festival",
            website = null,
            startsAt = now,
            endsAt = null,
            type = "festival",
        )

        val properties = parseJson(listOf(event).toEventGeoJson())
            .jsonObject.getValue("features").jsonArray[0].jsonObject
            .getValue("properties").jsonObject

        Assert.assertEquals("other", properties.getValue("type").jsonPrimitive.content)
    }

    private fun marker(
        boostedUntil: Instant?,
        verifiedAt: Instant? = Instant.parse("2026-05-01T00:00:00Z"),
        icon: String = "local_cafe",
    ): Marker {
        return Marker(
            id = 1,
            lat = 0.0,
            lon = 0.0,
            icon = icon,
            boostedUntil = boostedUntil,
            requiredAppUrl = null,
            comments = 0,
            verifiedAt = verifiedAt,
        )
    }
}
