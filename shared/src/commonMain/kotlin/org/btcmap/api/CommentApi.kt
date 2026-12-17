package org.btcmap.api

import io.ktor.http.HttpMethod
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.btcmap.util.toJsonArray
import org.btcmap.util.toJsonObject
import kotlin.time.Instant

data class GetCommentsItem(
    val id: Long,
    val placeId: Long,
    val comment: String,
    val createdAt: String,
    val updatedAt: String,
    val deletedAt: String?,
    /** The public comment author's user id, or null when anonymous. */
    val authorId: Long? = null,
    /** Whether the comment hides its author's identity. */
    val anonymous: Boolean = authorId == null,
)

data class CommentQuoteResponse(
    val quoteSat: Long,
    val adminQuoteSat: Long,
)

data class AddCommentResponse(
    val invoiceId: String,
    val invoice: String,
)

suspend fun Api.getComments(updatedSince: Instant?, limit: Long): List<GetCommentsItem> {
    val url = buildUrl("v4", "place-comments") {
        parameters.append("limit", "$limit")
        parameters.append("include_deleted", "true")
        addUpdatedSince(updatedSince)
    }

    return call(HttpMethod.Get, url) { it.toGetCommentsItems() }
}

/**
 * Moderation search across place comments (`GET /v4/place-comments/search`),
 * newest updated first. Restricted to area managers, admins and roots; a
 * geofenced moderator only sees comments inside their fence unless [areaIds]
 * names areas within it, which the server enforces.
 */
suspend fun Api.searchComments(
    includeDeleted: Boolean = false,
    areaIds: List<Long> = emptyList(),
    limit: Int = 100,
    offset: Int = 0,
): List<GetCommentsItem> {
    val url = buildUrl("v4", "place-comments", "search") {
        if (includeDeleted) parameters.append("include_deleted", "true")
        if (areaIds.isNotEmpty()) {
            parameters.append("area_ids", areaIds.joinToString(","))
        }
        parameters.append("limit", "$limit")
        parameters.append("offset", "$offset")
    }

    return call(HttpMethod.Get, url) { it.toGetCommentsItems() }
}

/**
 * Lists the authenticated user's own comments (`GET /v4/users/me/comments`),
 * including anonymous ones, oldest updated first. Comments awaiting payment
 * are omitted. With [includeDeleted] soft-deleted comments are returned too so
 * the author can restore them.
 */
suspend fun Api.getMyComments(includeDeleted: Boolean = false): List<GetCommentsItem> {
    val url = buildUrl("v4", "users", "me", "comments") {
        if (includeDeleted) parameters.append("include_deleted", "true")
    }

    return call(HttpMethod.Get, url) { it.toGetCommentsItems() }
}

/**
 * Switches one of the authenticated user's comments between anonymous and
 * public (`PATCH /v4/place-comments/{id}`). Bumps `updated_at` server-side so
 * the public author id follows the change on sync.
 */
suspend fun Api.updateCommentAnonymity(id: Long, anonymous: Boolean): GetCommentsItem {
    val url = buildUrl("v4", "place-comments", "$id")
    val req = buildJsonObject {
        put("anonymous", anonymous)
    }

    return call(HttpMethod.Patch, url, body = req) { it.toJsonObject().toGetCommentsItem() }
}

/** Soft-deletes a comment (`DELETE /v4/place-comments/{id}`). */
suspend fun Api.deleteComment(id: Long): GetCommentsItem {
    val url = buildUrl("v4", "place-comments", "$id")

    return call(HttpMethod.Delete, url) { it.toJsonObject().toGetCommentsItem() }
}

/** Restores a soft-deleted comment (`POST /v4/place-comments/{id}/restore`). */
suspend fun Api.restoreComment(id: Long): GetCommentsItem {
    val url = buildUrl("v4", "place-comments", "$id", "restore")

    return call(HttpMethod.Post, url) { it.toJsonObject().toGetCommentsItem() }
}

suspend fun Api.getCommentQuote(): CommentQuoteResponse {
    val url = buildUrl("v4", "place-comments", "quote")

    return call(HttpMethod.Get, url) { body ->
        val parsed = body.toJsonObject()

        val quoteSat = parsed.long("quote_sat")
        CommentQuoteResponse(
            quoteSat = quoteSat,
            adminQuoteSat = parsed.longOrNull("admin_quote_sat") ?: quoteSat,
        )
    }
}

/**
 * Orders a comment for [placeId]. [anonymous] controls whether the published
 * comment exposes the signed-in author's identity; the server records the
 * author for authorized requests either way but only exposes it when public.
 */
suspend fun Api.addComment(
    placeId: Long,
    comment: String,
    anonymous: Boolean,
): AddCommentResponse {
    val url = buildUrl("v4", "place-comments")

    val req = buildJsonObject {
        put("place_id", placeId.toString())
        put("comment", comment)
        put("anonymous", anonymous)
    }

    return call(HttpMethod.Post, url, body = req) { it.toAddCommentResponse() }
}

private fun String.toGetCommentsItems(): List<GetCommentsItem> {
    return toJsonArray().map { it.toGetCommentsItem() }
}

internal fun JsonObject.toGetCommentsItem(): GetCommentsItem {
    val authorId = longOrNull("user_id")
    return GetCommentsItem(
        id = long("id"),
        placeId = long("place_id"),
        comment = string("text"),
        createdAt = string("created_at"),
        updatedAt = string("updated_at"),
        deletedAt = nonBlankStringOrNull("deleted_at"),
        authorId = authorId,
        anonymous = booleanOrNull("anonymous") ?: (authorId == null),
    )
}

private fun String.toAddCommentResponse(): AddCommentResponse {
    val body = toJsonObject()

    return AddCommentResponse(
        invoiceId = body.string("invoice_id"),
        invoice = body.string("invoice"),
    )
}
