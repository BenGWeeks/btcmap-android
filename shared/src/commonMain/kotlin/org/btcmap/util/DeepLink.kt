package org.btcmap.util

import io.ktor.http.Url

private val DEEP_LINK_HOSTS = setOf("btcmap.org", "app.btcmap.org")
private const val MERCHANT_PATH_SEGMENT = "merchant"
private const val EVENT_PATH_SEGMENT = "event"
private const val EVENTS_PATH_SEGMENT = "events"
private const val AREA_PATH_SEGMENT = "area"
private const val AREAS_PATH_SEGMENT = "areas"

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
}

/**
 * Parses a btcmap.org or app.btcmap.org URL, such as
 * `https://btcmap.org/merchant/6556`, `https://app.btcmap.org/events/5`,
 * `https://btcmap.org/area/7` or
 * `https://app.btcmap.org/areas/bitcoin-powerhouse`.
 */
fun Url.deepLink(): DeepLink? {
    if (host !in DEEP_LINK_HOSTS) return null

    return deepLinkForSegments(pathSegments)
}

/**
 * Parses a URL path on its own, without a host. The web host only knows the
 * path it is served from (the browser's `location.pathname`), and resolving a
 * link there must not depend on which host name the site was reached by.
 */
fun deepLinkForPath(path: String): DeepLink? = deepLinkForSegments(path.split('/'))

private fun deepLinkForSegments(segments: List<String>): DeepLink? {
    val parts = segments.filter { it.isNotEmpty() }
    if (parts.size != 2) return null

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
