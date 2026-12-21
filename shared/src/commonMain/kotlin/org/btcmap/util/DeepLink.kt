package org.btcmap.util

import io.ktor.http.Parameters
import io.ktor.http.Url
import io.ktor.http.parseQueryString

private val DEEP_LINK_HOSTS = setOf("btcmap.org", "app.btcmap.org")
private const val MERCHANT_PATH_SEGMENT = "merchant"
private const val EVENT_PATH_SEGMENT = "event"
private const val EVENTS_PATH_SEGMENT = "events"
private const val AREA_PATH_SEGMENT = "area"
private const val AREAS_PATH_SEGMENT = "areas"
private const val OSM_PATH_SEGMENT = "osm"
private const val CALLBACK_PATH_SEGMENT = "callback"

sealed interface DeepLink {
    data class Place(val id: Long) : DeepLink
    data class Event(val id: Long) : DeepLink

    /**
     * An area address: `/area/<id>` names a numeric id, while `/areas/<alias>`
     * (and `/area/<alias>`) names the area's URL alias.
     */
    data class Area(val id: Long? = null, val alias: String? = null) : DeepLink {
        constructor(id: Long) : this(id = id, alias = null)
        constructor(alias: String) : this(id = null, alias = alias)
    }

    /**
     * The OpenStreetMap OAuth redirect at `/osm/callback`, carrying either the
     * `code`/`state` pair or an OAuth `error` returned by OSM.
     */
    data class OsmCallback(
        val code: String?,
        val state: String?,
        val error: String?,
        val errorDescription: String? = null,
    ) : DeepLink
}

/**
 * Parses a btcmap.org or app.btcmap.org URL, such as
 * `https://btcmap.org/merchant/6556`, `https://app.btcmap.org/events/5`,
 * `https://btcmap.org/area/7`,
 * `https://app.btcmap.org/areas/bitcoin-powerhouse` or
 * `https://app.btcmap.org/osm/callback?code=...&state=...`.
 */
fun Url.deepLink(): DeepLink? {
    if (host !in DEEP_LINK_HOSTS) return null

    return deepLinkForSegments(pathSegments, parameters)
}

/**
 * Parses a URL path on its own, without a host. The web host only knows the
 * path it is served from (the browser's `location.pathname`), and resolving a
 * link there must not depend on which host name the site was reached by.
 * [query] is the browser's `location.search` without the leading `?`.
 */
fun deepLinkForPath(path: String, query: String = ""): DeepLink? =
    deepLinkForSegments(path.split('/'), parseQueryString(query.removePrefix("?")))

private fun deepLinkForSegments(segments: List<String>, parameters: Parameters): DeepLink? {
    val parts = segments.filter { it.isNotEmpty() }
    if (parts.size != 2) return null

    if (parts[0] == OSM_PATH_SEGMENT && parts[1] == CALLBACK_PATH_SEGMENT) {
        return DeepLink.OsmCallback(
            code = parameters["code"],
            state = parameters["state"],
            error = parameters["error"],
            errorDescription = parameters["error_description"],
        )
    }

    val second = parts[1]
    return when (parts[0]) {
        MERCHANT_PATH_SEGMENT -> second.toLongOrNull()?.let { DeepLink.Place(it) }
        EVENT_PATH_SEGMENT, EVENTS_PATH_SEGMENT -> second.toLongOrNull()?.let { DeepLink.Event(it) }
        AREA_PATH_SEGMENT, AREAS_PATH_SEGMENT -> {
            val id = second.toLongOrNull()
            if (id != null) DeepLink.Area(id = id) else DeepLink.Area(alias = second)
        }
        else -> null
    }
}
