package org.btcmap.map

import kotlin.time.Clock
import kotlin.time.Instant
import org.btcmap.db.table.event.Event
import org.btcmap.db.table.note.Note
import org.btcmap.db.table.place.Marker

/**
 * The single-feature writers the map sources are assembled from, shared by the
 * per-kind GeoJSON builders and by the caller that merges every kind into one
 * collection. Written by hand because the map parses these strings directly and
 * a session's worth of them is built on every camera rest.
 */

/** Appends one place/pin feature carrying its glyph, badge and sort order. */
fun StringBuilder.appendMarkerFeature(
    marker: Marker,
    kind: String,
    now: Instant = Clock.System.now(),
) {
    append("{\"type\":\"Feature\",\"geometry\":{\"type\":\"Point\",\"coordinates\":[")
    append(marker.lon)
    append(',')
    append(marker.lat)
    append("]},\"properties\":{\"id\":")
    append(marker.id)
    append(",\"kind\":")
    appendJsonString(kind)
    append(",\"count\":1,\"iconId\":")
    appendJsonString(marker.icon)
    append(",\"comments\":")
    append(marker.comments)
    append(",\"boosted\":")
    append(marker.isBoosted(now))
    append(",\"outdated\":")
    append(marker.isOutdated(now))
    append(",\"sortKey\":")
    append(-marker.lat)
    append("}}")
}

/** Appends one event feature carrying the category its pin is chosen from. */
fun StringBuilder.appendEventFeature(event: Event) {
    append("{\"type\":\"Feature\",\"geometry\":{\"type\":\"Point\",\"coordinates\":[")
    append(event.lon)
    append(',')
    append(event.lat)
    append("]},\"properties\":{\"id\":")
    append(event.id)
    append(",\"kind\":")
    appendJsonString(MAP_OBJECT_KIND_EVENT)
    append(",\"type\":")
    appendJsonString(eventPinType(event.type))
    append("}}")
}

/** Appends one note feature carrying the icon its pin draws. */
fun StringBuilder.appendNoteFeature(note: Note) {
    append("{\"type\":\"Feature\",\"geometry\":{\"type\":\"Point\",\"coordinates\":[")
    append(note.lon)
    append(',')
    append(note.lat)
    append("]},\"properties\":{\"id\":")
    append(note.id)
    append(",\"kind\":")
    appendJsonString(MAP_OBJECT_KIND_NOTE)
    append(",\"icon\":")
    appendJsonString(note.icon)
    append("}}")
}
