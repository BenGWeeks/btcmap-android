package org.btcmap.ui.map

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import org.maplibre.compose.expression.dsl.all
import org.maplibre.compose.expression.dsl.const
import org.maplibre.compose.expression.dsl.convertToString
import org.maplibre.compose.expression.dsl.feature
import org.maplibre.compose.expression.dsl.image
import org.maplibre.compose.expression.value.SymbolAnchor
import org.maplibre.compose.layer.LayerDefaults
import org.maplibre.compose.layer.SymbolLayer
import org.maplibre.compose.source.GeoJsonData
import org.maplibre.compose.source.rememberGeoJsonSource

const val MAP_CLUSTER_BACKGROUND_LAYER_ID = "map_cluster_background"
const val MAP_CLUSTER_COUNT_LAYER_ID = "map_cluster_count"

/**
 * Every visible map object kind drawn from one source. Keeping the kinds in a
 * single source is what lets a cluster count a merchant, an event, an exchange
 * and a note together; separate sources each clustered only their own kind.
 *
 * The clustering itself happens in the database-facing GeoJSON builders, which
 * group markers into grid cells sized by the current zoom: the map is handed a
 * few hundred cluster features at a world view instead of every place on the
 * planet. A cluster is an ordinary feature carrying `point_count`, so the
 * source must not cluster again or the counts would be of cells, not places.
 *
 * The source's features carry a `kind` property, and each kind's marker layers
 * filter on it, so the shared source still draws the right pin, glyph and badge
 * for every object. Hidden kinds are left out of the source by the caller, so a
 * cluster never counts an object the user has toggled off.
 */
@Composable
fun MapObjectLayers(
    geoJson: String,
    visibleKinds: Set<MarkerKind>,
    clusterBackgroundColor: Color,
    clusterTextColor: Color,
    badgeBackgroundColor: Color,
    badgeTextColor: Color,
    usingOpenFreeMap: Boolean,
    showMarkers: Boolean,
    onMarkerClick: MarkerClickHandler,
    onNoteClick: MarkerClickHandler,
) {
    val source = rememberGeoJsonSource(data = GeoJsonData.JsonString(geoJson))

    // A bitmap rather than a CircleLayer: this renderer draws circle edges
    // without antialiasing, so the bubble would show a stair-stepped border.
    SymbolLayer(
        id = MAP_CLUSTER_BACKGROUND_LAYER_ID,
        source = source,
    ) {
        filter = feature.has("point_count")
        iconImage = image(CLUSTER_BUBBLE_IMAGE_ID)
        iconAnchor = const(SymbolAnchor.Center)
        iconAllowOverlap = const(true)
        iconIgnorePlacement = const(true)
    }

    SymbolLayer(
        id = MAP_CLUSTER_COUNT_LAYER_ID,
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
        // A count must never disappear because it collided with another symbol
        // such as a nearby event pin: it is the only content of its bubble.
        textAllowOverlap = const(true)
        textIgnorePlacement = const(true)
    }

    if (showMarkers) {
        if (MarkerKind.Merchants in visibleKinds) {
            MerchantMarkerLayers(source = source, onMarkerClick = onMarkerClick)
        }
        if (MarkerKind.Events in visibleKinds) {
            EventMarkerLayers(source = source, onMarkerClick = onMarkerClick)
        }
        if (MarkerKind.Exchanges in visibleKinds) {
            ExchangeMarkerLayers(
                source = source,
                badgeBackgroundColor = badgeBackgroundColor,
                badgeTextColor = badgeTextColor,
                onMarkerClick = onMarkerClick,
            )
        }
        if (MarkerKind.Notes in visibleKinds) {
            NoteMarkerLayers(source = source, onMarkerClick = onNoteClick)
        }
    }
}
