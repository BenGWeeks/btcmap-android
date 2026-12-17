@file:OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)

package org.btcmap.api

import io.ktor.http.HttpMethod
import kotlin.io.encoding.Base64
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.btcmap.util.toJsonObject

/** Metadata of the profile picture stored for a user. */
data class UserAvatar(
    val userId: Long,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val createdAt: String,
)

/**
 * The public URL serving a user's profile picture. The endpoint resizes on the
 * fly, so callers request only the dimensions they draw.
 */
fun Api.userAvatarUrl(
    userId: Long,
    width: Int? = null,
    height: Int? = null,
): String {
    return buildUrl("v4", "users", "$userId", "avatar") {
        width?.let { parameters.append("w", "$it") }
        height?.let { parameters.append("h", "$it") }
    }.toString()
}

/**
 * Sets or replaces the signed-in user's profile picture (`PUT
 * /v4/users/me/avatar`). The image must be base64-encoded PNG, JPEG or WebP
 * within the API's size and dimension limits.
 */
suspend fun Api.setMyAvatar(photo: ByteArray): UserAvatar {
    val url = buildUrl("v4", "users", "me", "avatar")

    val req = buildJsonObject {
        put("data_base64", Base64.encode(photo))
    }

    return call(HttpMethod.Put, url, body = req) { body ->
        body.toJsonObject().toUserAvatar()
    }
}

/**
 * Deletes the signed-in user's profile picture (`DELETE /v4/users/me/avatar`).
 * Deleting when no picture is set returns 404.
 */
suspend fun Api.deleteMyAvatar(): UserAvatar {
    val url = buildUrl("v4", "users", "me", "avatar")

    return call(HttpMethod.Delete, url) { body ->
        body.toJsonObject().toUserAvatar()
    }
}

private fun JsonObject.toUserAvatar(): UserAvatar {
    return UserAvatar(
        userId = long("user_id"),
        width = int("width"),
        height = int("height"),
        sizeBytes = long("size_bytes"),
        createdAt = string("created_at"),
    )
}
