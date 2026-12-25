package org.btcmap.ui.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import org.btcmap.db.table.place.Marker
import org.btcmap.map.EMPTY_GEOJSON
import org.btcmap.map.markerImageName
import org.btcmap.map.toMarkerGeoJson
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.interaction.ClickResult
import org.maplibre.compose.interaction.MapInteractions
import org.maplibre.compose.map.MapUiOptions
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.style.StyleLoadState
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.style.BaseStyle
import org.maplibre.spatialk.geojson.Position

/**
 * The place's own preview map, non-interactive, ported from the `MapView` at the
 * top of `place_fragment.xml`. It shows the place's marker with the same bitmap
 * the main map draws, and drops MapLibre's logo and attribution pill because the
 * main map carries the attribution.
 */
@Composable
fun PlacePreviewMap(
    lat: Double,
    lon: Double,
    marker: Marker?,
    styleUrl: String,
    styleJson: String? = null,
    palette: MarkerPalette,
    usingOpenFreeMap: Boolean,
    iconFont: FontFamily?,
    modifier: Modifier = Modifier,
) {
    val geoJson = remember(marker) {
        marker?.let { listOf(it).toMarkerGeoJson() } ?: EMPTY_GEOJSON
    }
    val imageName = remember(marker) { marker?.markerImageName() }

    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val factory = remember(textMeasurer, iconFont, density, palette) {
        MarkerBitmapFactory(
            textMeasurer = textMeasurer,
            iconFont = iconFont,
            density = density,
            palette = palette,
        )
    }

    // The marker layer may only be declared once its image exists in the style.
    var imagesReady by remember { mutableStateOf(false) }

    val state = rememberMapState(
        baseStyle = if (styleJson != null) BaseStyle.Json(styleJson) else BaseStyle.Uri(styleUrl),
        initialCameraPosition = CameraPosition(
            center = Position(lon, lat),
            zoom = PREVIEW_ZOOM,
        ),
    ) {
        MerchantLayers(
            geoJson = geoJson,
            clusterBackgroundColor = palette.markerBackground,
            clusterTextColor = palette.markerIcon,
            usingOpenFreeMap = usingOpenFreeMap,
            showMarkers = imagesReady,
            onMarkerClick = { ClickResult.Pass },
        )
    }

    val loadState = state.style.loadState
    LaunchedEffect(state, factory, imageName, loadState) {
        if (loadState !is StyleLoadState.Ready) return@LaunchedEffect
        if (imageName == null || marker == null) {
            imagesReady = true
            return@LaunchedEffect
        }
        imagesReady = false
        withFrameNanos { }
        state.style.images.setBitmap(imageName, factory.merchantMarker(marker))
        imagesReady = true
    }

    Box(modifier = modifier) {
        MaplibreMap(
            modifier = Modifier.fillMaxSize(),
            state = state,
            interactions = MapInteractions.None,
            uiOptions = MapUiOptions.Standard,
            // The place preview is a detail view, not the main map: drop the
            // MapLibre logo and expanding attribution pill. `overlay` is what
            // removes them, not `MapUiOptions`.
            overlay = {},
        )
        // MaplibreMap still installs pointer input even with interactions off.
        // A transparent overlay above it keeps the map from receiving those
        // events without consuming them, so the enclosing sheet and scroll
        // container still receive their drags.
        Box(
            modifier = Modifier
                .matchParentSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent(PointerEventPass.Final)
                        }
                    }
                },
        )
    }
}

private const val PREVIEW_ZOOM = 15.0
