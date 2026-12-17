package org.btcmap.ui.map

import androidx.compose.runtime.Composable
import org.btcmap.map.MAP_OBJECT_KIND_NOTE
import org.maplibre.compose.expression.dsl.all
import org.maplibre.compose.expression.dsl.const
import org.maplibre.compose.expression.dsl.convertToString
import org.maplibre.compose.expression.dsl.eq
import org.maplibre.compose.expression.dsl.feature
import org.maplibre.compose.expression.dsl.image
import org.maplibre.compose.expression.dsl.neq
import org.maplibre.compose.expression.dsl.plus
import org.maplibre.compose.expression.value.SymbolAnchor
import org.maplibre.compose.layer.SymbolLayer
import org.maplibre.compose.source.GeoJsonData
import org.maplibre.compose.source.GeoJsonSource
import org.maplibre.compose.source.rememberGeoJsonSource

const val NOTE_MARKER_LAYER_ID = "note_marker"

/**
 * The signed-in user's personal notes, drawn as their own marker layer.
 *
 * The source is a plain GeoJSON source when used alone. The main map draws them
 * from a shared clustered source instead, so a note can join a cluster with
 * other map object kinds.
 */
@Composable
fun NoteLayers(
    geoJson: String,
    showMarkers: Boolean,
    onMarkerClick: MarkerClickHandler,
) {
    val source = rememberGeoJsonSource(data = GeoJsonData.JsonString(geoJson)) {
        cluster = false
    }

    if (showMarkers) {
        NoteMarkerLayers(source = source, onMarkerClick = onMarkerClick)
    }
}

/** The note markers alone, from a source that may carry other map object kinds. */
@Composable
internal fun NoteMarkerLayers(
    source: GeoJsonSource,
    onMarkerClick: MarkerClickHandler,
) {
    SymbolLayer(
        id = NOTE_MARKER_LAYER_ID,
        source = source,
    ) {
        filter = all(
            feature["cluster"].neq(const(true)),
            feature["kind"].convertToString().eq(const(MAP_OBJECT_KIND_NOTE)),
        )
        iconImage = image(
            const(NOTE_MARKER_IMAGE_PREFIX) + feature["icon"].convertToString(),
        )
        iconAnchor = const(SymbolAnchor.Bottom)
        iconAllowOverlap = const(true)
        iconIgnorePlacement = const(true)
        interactions {
            onClick { event -> event.onMarkerClick(event.hits.map { it.feature }) }
        }
    }
}
