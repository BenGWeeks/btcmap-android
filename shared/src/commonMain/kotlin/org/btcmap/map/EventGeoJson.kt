package org.btcmap.map

import org.btcmap.db.table.event.Event

/**
 * The events as a GeoJSON collection, one feature per event.
 *
 * Events share one source with the other map kinds, so MapLibre's clustering
 * can group an event and a merchant near each other into one cluster.
 */
fun Iterable<Event>.toEventGeoJson(): String {
    val sizeHint = if (this is Collection<*>) size else 0
    val sb = StringBuilder(sizeHint * 128 + 64)

    sb.append("{\"type\":\"FeatureCollection\",\"features\":[")
    forEachIndexed { index, event ->
        if (index > 0) sb.append(',')
        sb.appendEventFeature(event)
    }
    sb.append("]}")

    return sb.toString()
}
