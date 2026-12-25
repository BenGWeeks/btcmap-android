package org.btcmap.ui.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.maplibre.compose.expression.dsl.const
import org.maplibre.compose.expression.dsl.convertToString
import org.maplibre.compose.expression.dsl.feature
import org.maplibre.compose.expression.dsl.image
import org.maplibre.compose.expression.value.SymbolAnchor
import org.maplibre.compose.interaction.ClickResult
import org.maplibre.compose.interaction.FeatureClickHandler
import org.maplibre.compose.layer.LayerDefaults
import org.maplibre.compose.layer.SymbolLayer
import org.maplibre.compose.map.LocalMapState
import org.maplibre.compose.source.GeoJsonData
import org.maplibre.compose.source.rememberGeoJsonSource

const val MAP_CLUSTER_BACKGROUND_LAYER_ID = "map_cluster_background"
const val MAP_CLUSTER_COUNT_LAYER_ID = "map_cluster_count"

/** The zoom at which MapLibre stops grouping nearby markers into clusters. */
const val MAP_CLUSTER_MAX_ZOOM = 14

/** How close, in screen pixels, markers must be to join one cluster. */
const val MAP_CLUSTER_RADIUS = 50

/**
 * Every visible map object kind drawn from one clustered source. Keeping the
 * kinds in a single source is what lets a cluster count a merchant, an event, an
 * exchange and a note together; separate sources each clustered only their own
 * kind.
 *
 * The source hands each marker's real position to MapLibre's built-in
 * clustering, which groups points by screen distance and places each cluster at
 * its members' centroid instead of snapping it to a grid cell.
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
    val source = rememberGeoJsonSource(data = GeoJsonData.JsonString(geoJson)) {
        cluster = true
        clusterMaxZoom = MAP_CLUSTER_MAX_ZOOM
        clusterRadius = MAP_CLUSTER_RADIUS
    }

    val map = checkNotNull(LocalMapState.current)
    val scope = rememberCoroutineScope()
    // A source handle can survive a refresh that reuses a cluster ID.
    val generation = remember(geoJson, source) { Any() }
    val latestGeneration = rememberUpdatedState(generation)
    val onClusterClick = FeatureClickHandler { event ->
        val cluster = event.hits.first().feature
        scope.launch {
            map.zoomToCluster(source, cluster) { latestGeneration.value === generation }
        }
        ClickResult.Consume
    }

    // A bitmap rather than a CircleLayer: this renderer draws circle edges
    // without antialiasing, so the bubble would show a stair-stepped border.
    SymbolLayer(
        id = MAP_CLUSTER_BACKGROUND_LAYER_ID,
        source = source,
    ) {
        interactions { onClick(handler = onClusterClick) }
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
        interactions { onClick(handler = onClusterClick) }
        filter = feature.has("point_count")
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
