package org.btcmap.comment

import kotlin.time.Instant
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import org.btcmap.db.table.comment.Comment
import org.btcmap.platform.currentLanguage
import org.btcmap.util.rethrowIfCancellation

/** Formats a comment's created instant for display. */
fun interface CommentDateFormatter {
    fun format(instant: Instant): String
}

/**
 * Builds the formatter used for a place's comments.
 *
 * The formatter is built per render rather than kept as a constant so it
 * follows the current [timeZone] and [language] (the device ones by default)
 * instead of the values that were active when the process started.
 */
expect fun commentDateFormatter(
    timeZone: String = TimeZone.currentSystemDefault().id,
    language: String = currentLanguage(),
): CommentDateFormatter

/**
 * Maps a stored comment to its list item using an already built [formatter].
 *
 * The stored [Comment.createdAt] is an instant, so the formatter converts it to
 * the device zone before formatting; otherwise a comment posted late in the day
 * could be shown with the previous day's date.
 */
fun Comment.toAdapterItem(
    formatter: CommentDateFormatter,
    authorName: String? = null,
): CommentsAdapterItem =
    CommentsAdapterItem(
        id = id,
        comment = comment,
        localizedDate = formatter.format(createdAt),
        authorId = authorId,
        authorName = authorName,
    )

/**
 * Maps a place's comments to list items immediately, leaving the public
 * author names unresolved so callers can render the comments while the names
 * are fetched.
 */
fun List<Comment>.toAdapterItems(
    formatter: CommentDateFormatter,
): List<CommentsAdapterItem> = map { it.toAdapterItem(formatter) }

/**
 * Resolves the public usernames for each distinct [Comment.authorId] and
 * reports every resolved name through [onResolved] as soon as it arrives.
 *
 * Lookups run concurrently so one slow author does not hold up the others.
 * Failures are ignored so the comment still renders, while coroutine
 * cancellation propagates.
 */
suspend fun List<Comment>.resolveAuthorNames(
    loadAuthorName: suspend (Long) -> String?,
    onResolved: suspend (authorId: Long, name: String) -> Unit,
): Unit = mapNotNull { it.authorId }.resolveAuthorNames(loadAuthorName, onResolved)

/**
 * Resolves the public usernames for each distinct id in this collection and
 * reports every resolved name through [onResolved] as soon as it arrives.
 *
 * Lookups run concurrently so one slow author does not hold up the others.
 * Failures are ignored so the item still renders, while coroutine cancellation
 * propagates.
 */
suspend fun Collection<Long>.resolveAuthorNames(
    loadAuthorName: suspend (Long) -> String?,
    onResolved: suspend (authorId: Long, name: String) -> Unit,
): Unit = coroutineScope {
    val authorIds = distinct()
    if (authorIds.isEmpty()) return@coroutineScope

    val resolved = Channel<Pair<Long, String>>(Channel.UNLIMITED)
    val lookups = authorIds.map { id ->
        launch {
            val name = try {
                loadAuthorName(id)
            } catch (t: Throwable) {
                t.rethrowIfCancellation()
                null
            }
            if (!name.isNullOrBlank()) resolved.send(id to name)
        }
    }
    launch {
        for ((id, name) in resolved) {
            onResolved(id, name)
        }
    }
    lookups.joinAll()
    resolved.close()
}

/** Fills [name] and optionally [avatarUrl] into the items whose public author is [authorId]. */
fun List<CommentsAdapterItem>.withAuthorName(
    authorId: Long,
    name: String,
    avatarUrl: String? = null,
): List<CommentsAdapterItem> = map { item ->
    if (item.authorId == authorId) {
        item.copy(
            authorName = name,
            authorAvatarUrl = avatarUrl ?: item.authorAvatarUrl,
        )
    } else {
        item
    }
}

/**
 * Maps a stored comment to its list item.
 *
 * Prefer [toAdapterItem] with a shared formatter when mapping several comments;
 * this overload exists for callers that handle a single comment.
 */
fun Comment.toAdapterItem(
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
    language: String = currentLanguage(),
): CommentsAdapterItem = toAdapterItem(commentDateFormatter(timeZone.id, language))
