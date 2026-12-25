package org.btcmap.api

import io.ktor.http.HttpMethod
import io.ktor.http.URLBuilder
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import org.btcmap.json.parseJson

/** A resolved OpenStreetMap user's avatar URL, or a cached absence. */
internal data class CachedOsmUserAvatar(val url: String?)

/**
 * Resolves an OpenStreetMap user's profile image URL from the public OSM API.
 *
 * Both found and missing images are cached for the session, and lookups are
 * serialized so opening a place with many OSM editors does not burst requests
 * at the OSM infrastructure. Transport failures are not cached.
 */
suspend fun Api.getOsmUserAvatarUrl(osmUserId: Long): String? {
    readOsmAvatarCache(osmUserId)?.let { return it.url }

    return osmAvatarFetchMutex.withLock {
        readOsmAvatarCache(osmUserId)?.let { return@withLock it.url }

        val url = URLBuilder(
            "${osmApiBaseUrl.trimEnd('/')}/api/0.6/user/$osmUserId.json",
        ).build()
        val href = try {
            call(HttpMethod.Get, url) { body ->
                if (body.isBlank()) return@call null
                val root = parseJson(body) as? JsonObject ?: return@call null
                val user = root["user"] as? JsonObject ?: return@call null
                val img = user["img"] as? JsonObject ?: return@call null
                img.nonBlankStringOrNull("href")
            }
        } catch (e: ApiException) {
            if (e.code == 404) null else throw e
        }

        writeOsmAvatarCache(osmUserId, CachedOsmUserAvatar(href))
        href
    }
}
