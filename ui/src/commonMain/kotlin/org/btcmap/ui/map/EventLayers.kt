package org.btcmap.ui.map

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.btcmap.db.table.event.TYPE_CONFERENCE
import org.btcmap.db.table.event.TYPE_MEETUP
import org.btcmap.map.MAP_OBJECT_KIND_EVENT
import org.maplibre.compose.expression.dsl.all
import org.maplibre.compose.expression.dsl.branch
import org.maplibre.compose.expression.dsl.case
import org.maplibre.compose.expression.dsl.const
import org.maplibre.compose.expression.dsl.convertToString
import org.maplibre.compose.expression.dsl.eq
import org.maplibre.compose.expression.dsl.feature
import org.maplibre.compose.expression.dsl.image
import org.maplibre.compose.expression.dsl.neq
import org.maplibre.compose.expression.value.SymbolAnchor
import org.maplibre.compose.layer.CircleLayer
import org.maplibre.compose.layer.LayerDefaults
import org.maplibre.compose.layer.SymbolLayer
import org.maplibre.compose.source.GeoJsonData
import org.maplibre.compose.source.GeoJsonSource
import org.maplibre.compose.source.rememberGeoJsonSource

const val EVENT_CLUSTER_BACKGROUND_LAYER_ID = "event_cluster_background"
const val EVENT_CLUSTER_COUNT_LAYER_ID = "event_cluster_count"
const val EVENT_MARKER_LAYER_ID = "event_marker"

/**
 * The event layer pipeline, ported from `org.btcmap.map.layer.createEventLayers`.
 * Its markers use a single bitmap carrying the normal marker pin and event
 * glyph, so MapLibre's collision placement can hide one marker as a whole when
 * two events are too close to draw without overlapping.
 */
@Composable
fun EventLayers(
    geoJson: String,
    clusterBackgroundColor: Color,
    clusterTextColor: Color,
    usingOpenFreeMap: Boolean,
    showMarkers: Boolean,
    onMarkerClick: MarkerClickHandler,
) {
    val source = rememberGeoJsonSource(data = GeoJsonData.JsonString(geoJson)) {
        cluster = true
        clusterMaxZoom = 14
        clusterRadius = 30
    }

    CircleLayer(
        id = EVENT_CLUSTER_BACKGROUND_LAYER_ID,
        source = source,
    ) {
        filter = feature.has("point_count")
        color = const(clusterBackgroundColor)
        radius = const(23.dp)
    }

    SymbolLayer(
        id = EVENT_CLUSTER_COUNT_LAYER_ID,
        source = source,
    ) {
        textField = feature["point_count"].convertToString().cast()
        textSize = const(18.sp)
        textColor = const(clusterTextColor)
        textFont = if (usingOpenFreeMap) {
            const(listOf("Noto Sans Bold"))
        } else {
            LayerDefaults.FontNames
        }
        textAllowOverlap = const(true)
        textIgnorePlacement = const(true)
    }

    if (showMarkers) {
        EventMarkerLayers(source = source, onMarkerClick = onMarkerClick)
    }
}

/**
 * The event markers alone, drawn from a source that may also carry other map
 * object kinds. The `kind` filter keeps a shared clustered source from drawing
 * another kind's features with the event pin and glyph.
 */
@Composable
internal fun EventMarkerLayers(
    source: GeoJsonSource,
    onMarkerClick: MarkerClickHandler,
) {
    SymbolLayer(
        id = EVENT_MARKER_LAYER_ID,
        source = source,
    ) {
        filter = eventMarkerFilter()
        iconImage = image(eventPinImage())
        iconAnchor = const(SymbolAnchor.Bottom)
        // Let MapLibre place event markers without overlap: two events in
        // different grid cells can still be close enough for their pins to
        // cover each other at low zoom. Without ignore-placement, each placed
        // marker also reserves its box so a later event cannot cover it.
        iconAllowOverlap = const(false)
        iconIgnorePlacement = const(false)
        interactions {
            onClick { event -> event.onMarkerClick(event.hits.map { it.feature }) }
        }
    }
}

private fun eventMarkerFilter() = all(
    feature["cluster"].neq(const(true)),
    feature["kind"].convertToString().eq(const(MAP_OBJECT_KIND_EVENT)),
)

/**
 * The pin image by feature category: a meetup and a conference each have their
 * own glyph, while every other type falls back to the universal event pin.
 */
private fun eventPinImage() = case(
    branch(
        test = feature["type"].convertToString().eq(const(TYPE_MEETUP)),
        output = const(EVENT_MEETUP_PIN_IMAGE_ID),
    ),
    branch(
        test = feature["type"].convertToString().eq(const(TYPE_CONFERENCE)),
        output = const(EVENT_CONFERENCE_PIN_IMAGE_ID),
    ),
    fallback = const(EVENT_PIN_IMAGE_ID),
)
