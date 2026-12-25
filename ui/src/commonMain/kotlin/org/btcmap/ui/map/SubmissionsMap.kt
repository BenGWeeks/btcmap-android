package org.btcmap.ui.map

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.btcmap.map.MAP_OBJECT_KIND_MERCHANT
import org.btcmap.ui.LocalIconFont
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.CameraUpdate
import org.maplibre.compose.expression.dsl.all
import org.maplibre.compose.expression.dsl.const
import org.maplibre.compose.expression.dsl.convertToString
import org.maplibre.compose.expression.dsl.eq
import org.maplibre.compose.expression.dsl.feature
import org.maplibre.compose.interaction.ClickResult
import org.maplibre.compose.interaction.MapInteractions
import org.maplibre.compose.layer.CircleLayer
import org.maplibre.compose.map.MapEvent
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.source.GeoJsonData
import org.maplibre.compose.source.rememberGeoJsonSource
import org.maplibre.compose.style.BaseStyle
import org.maplibre.spatialk.geojson.Position

/** One submitted place plotted on [SubmissionsMap]: the id a selection reports and where its pin goes. */
data class SubmissionMapPoint(
    val id: Long,
    val lat: Double,
    val lon: Double,
)

/** The halo that marks the selected submission. */
private const val SUBMISSIONS_SELECTION_HALO_LAYER_ID = "my_submissions_selection_halo"

/** The selected pin's halo radius: a soft disc around the pin's tip. */
private val SUBMISSIONS_SELECTION_HALO_RADIUS = 18.dp

/** How far the map zooms in on a selected submission. */
private const val SELECTED_SUBMISSION_ZOOM = 14.0

/** The glyph a submitted place's pin carries, matching the add-place preview. */
private const val SUBMISSION_PIN_ICON = "storefront"

/**
 * The wide my-submissions layout's map pane: the user's submitted places as
 * merchant pins on one interactive map, with the card-side selection
 * highlighted and reported through [onSelect].
 *
 * The pane opens already fitted to [fitPoints] rather than at a world view that
 * animates to them, and fits the pins with room for their bodies. [points] are
 * the pins to plot — every submission, or only the card the user picked — while
 * [fitPoints] defaults to them. Selection flies the camera to the chosen
 * submission, and a click on the map itself reports [onDeselect] and lets the
 * host restore the opening view. The fit follows the pane through resizes until
 * the user pans, zooms or selects a card.
 *
 * MapLibre's logo and expanding attribution pill are dropped, like the app's
 * other in-app maps, so the pane reads as part of the screen. The host supplies
 * the points, style and palette, so a test can render the list without a GPU.
 */
@Composable
fun SubmissionsMap(
    points: List<SubmissionMapPoint>,
    selectedId: Long?,
    styleUrl: String,
    styleJson: String?,
    palette: MarkerPalette,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier,
    /** Runs when the map itself is clicked, so the host can drop the selection. */
    onDeselect: () -> Unit = {},
    /** The points the camera frames; defaults to the plotted [points]. */
    fitPoints: List<SubmissionMapPoint> = points,
    /** Where the pane opens when there is nothing to fit. */
    fallbackCamera: CameraPosition = CameraPosition(
        center = Position(0.0, 0.0),
        zoom = SELECTED_SUBMISSION_ZOOM,
    ),
) {
    val geoJson = remember(points) { submissionsGeoJson(points) }

    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val iconFont = LocalIconFont.current
    val factory = remember(textMeasurer, iconFont, density, palette) {
        MarkerBitmapFactory(
            textMeasurer = textMeasurer,
            iconFont = iconFont,
            density = density,
            palette = palette,
        )
    }

    BoxWithConstraints(modifier = modifier) {
        val initialCamera = remember(points, fitPoints, maxWidth, maxHeight, fallbackCamera) {
            eventsPaneCamera(
                fitEvents = fitPoints.map { EventsMapPoint(it.id, it.lat, it.lon) },
                width = maxWidth,
                height = maxHeight,
                fallback = fallbackCamera,
            )
        }

        val state = rememberMapState(
            baseStyle = if (styleJson != null) BaseStyle.Json(styleJson) else BaseStyle.Uri(styleUrl),
            initialCameraPosition = initialCamera,
        ) {
            val source = rememberGeoJsonSource(data = GeoJsonData.JsonString(geoJson))

            CircleLayer(
                id = SUBMISSIONS_SELECTION_HALO_LAYER_ID,
                source = source,
            ) {
                filter = all(
                    feature["kind"].convertToString().eq(const(MAP_OBJECT_KIND_MERCHANT)),
                    feature["id"].convertToString().eq(const(selectedId?.toString().orEmpty())),
                )
                visible = selectedId != null
                color = const(palette.markerBackground)
                opacity = const(0.3f)
                radius = const(SUBMISSIONS_SELECTION_HALO_RADIUS)
            }

            MerchantMarkerLayers(
                source = source,
                onMarkerClick = { features ->
                    val id = features.firstOrNull()?.properties?.get("id")?.jsonPrimitive?.longOrNull
                    if (id == null) {
                        ClickResult.Pass
                    } else {
                        onSelect(id)
                        ClickResult.Consume
                    }
                },
            )
        }

        rememberMarkerImages(state, factory)

        var cameraTakenOver by remember { mutableStateOf(false) }
        var hadSelection by remember { mutableStateOf(false) }

        val currentOnDeselect by rememberUpdatedState(onDeselect)
        val interactions = remember {
            MapInteractions {
                onUnhandledClick {
                    currentOnDeselect()
                    ClickResult.Consume
                }
            }
        }

        LaunchedEffect(state) {
            state.events.collect { event ->
                if (event is MapEvent.GestureStarted) {
                    cameraTakenOver = true
                }
            }
        }

        LaunchedEffect(state, geoJson, fitPoints, cameraTakenOver) {
            if (cameraTakenOver) return@LaunchedEffect
            snapshotFlow { state.viewport?.size }
                .filterNotNull()
                .distinctUntilChanged()
                .collect { size ->
                    eventsCamera(
                        events = fitPoints.map { EventsMapPoint(it.id, it.lat, it.lon) },
                        width = size.width,
                        height = size.height,
                    )?.let { state.moveCamera(it.toCameraUpdate()) }
                }
        }

        LaunchedEffect(state, selectedId, points) {
            if (selectedId != null) {
                val selected = points.firstOrNull { it.id == selectedId }
                    ?: return@LaunchedEffect
                hadSelection = true
                cameraTakenOver = true
                state.animateCamera(
                    CameraUpdate(
                        center = Position(selected.lon, selected.lat),
                        zoom = state.cameraPosition.zoom.coerceAtLeast(SELECTED_SUBMISSION_ZOOM),
                    ),
                )
            } else if (hadSelection) {
                hadSelection = false
                cameraTakenOver = false
            }
        }

        MaplibreMap(
            modifier = Modifier.fillMaxSize(),
            state = state,
            interactions = interactions,
            uiOptions = platformMapUiOptions(),
            overlay = {},
        )
    }
}

/** A quiet, non-interactive map thumbnail centred on a submitted place. */
@Composable
fun SubmissionMiniMap(
    lat: Double,
    lon: Double,
    styleUrl: String,
    styleJson: String?,
    palette: MarkerPalette,
    modifier: Modifier = Modifier,
) {
    MiniMap(
        lat = lat,
        lon = lon,
        styleUrl = styleUrl,
        styleJson = styleJson,
        palette = palette,
        pin = { it.merchantPin() },
        modifier = modifier,
    )
}

/**
 * The submissions as a GeoJSON collection: one unclustered merchant feature per
 * place, with the fixed storefront icon every submitted place previews with.
 */
private fun submissionsGeoJson(points: List<SubmissionMapPoint>): String {
    val sb = StringBuilder(points.size * 128 + 64)
    sb.append("{\"type\":\"FeatureCollection\",\"features\":[")
    points.forEachIndexed { index, point ->
        if (index > 0) sb.append(',')
        sb.append("{\"type\":\"Feature\",\"geometry\":{\"type\":\"Point\",\"coordinates\":[")
        sb.append(point.lon)
        sb.append(',')
        sb.append(point.lat)
        sb.append("]},\"properties\":{\"id\":")
        sb.append(point.id)
        sb.append(",\"kind\":\"")
        sb.append(MAP_OBJECT_KIND_MERCHANT)
        sb.append("\",\"count\":1,\"iconId\":\"")
        sb.append(SUBMISSION_PIN_ICON)
        sb.append("\",\"comments\":0,\"boosted\":false,\"outdated\":false,\"sortKey\":")
        sb.append(-point.lat)
        sb.append("}}")
    }
    sb.append("]}")
    return sb.toString()
}
