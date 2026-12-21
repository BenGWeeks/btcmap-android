package org.btcmap.ui.map

import kotlin.time.Clock
import kotlin.time.Instant
import org.btcmap.db.table.event.Event
import org.btcmap.db.table.note.Note
import org.btcmap.db.table.place.Marker
import org.btcmap.map.MAP_OBJECT_KIND_EXCHANGE
import org.btcmap.map.MAP_OBJECT_KIND_MERCHANT
import org.btcmap.map.appendEventFeature
import org.btcmap.map.appendMarkerFeature
import org.btcmap.map.appendNoteFeature

/**
 * Every visible map object as one GeoJSON collection of individual points.
 *
 * All kinds share a single source so MapLibre's built-in clustering groups
 * them together: a merchant, an event, an exchange and a note near each other
 * become one cluster carrying the total count instead of separate overlapping
 * bubbles. The features carry a `kind` property, and each kind's marker layers
 * filter on it, so the shared source still draws the right pin, glyph and badge
 * for every object. Hidden kinds are left out by the caller, so a cluster never
 * counts an object the user has toggled off.
 */
fun mapObjectsGeoJson(
    visibleKinds: Set<MarkerKind>,
    merchants: Iterable<Marker>,
    exchanges: Iterable<Marker>,
    events: Iterable<Event>,
    notes: Iterable<Note>,
    now: Instant = Clock.System.now(),
): String {
    val sb = StringBuilder(1024)
    sb.append("{\"type\":\"FeatureCollection\",\"features\":[")
    var first = true

    fun separate(block: StringBuilder.() -> Unit) {
        if (!first) sb.append(',')
        first = false
        sb.block()
    }

    if (MarkerKind.Merchants in visibleKinds) {
        for (marker in merchants) {
            separate { appendMarkerFeature(marker, MAP_OBJECT_KIND_MERCHANT, now) }
        }
    }
    if (MarkerKind.Exchanges in visibleKinds) {
        for (marker in exchanges) {
            separate { appendMarkerFeature(marker, MAP_OBJECT_KIND_EXCHANGE, now) }
        }
    }
    if (MarkerKind.Events in visibleKinds) {
        for (event in events) separate { appendEventFeature(event) }
    }
    if (MarkerKind.Notes in visibleKinds) {
        for (note in notes) separate { appendNoteFeature(note) }
    }

    sb.append("]}")
    return sb.toString()
}
