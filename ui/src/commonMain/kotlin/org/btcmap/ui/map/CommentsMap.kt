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
import org.btcmap.db.table.place.Marker
import org.btcmap.map.MAP_OBJECT_KIND_MERCHANT
import org.btcmap.map.toMarkerGeoJson
import org.btcmap.ui.LocalIconFont
import org.maplibre.compose.camera.CameraMoveReason
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.CameraUpdate
import org.maplibre.compose.expressions.dsl.Feature
import org.maplibre.compose.expressions.dsl.all
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.dsl.convertToString
import org.maplibre.compose.expressions.dsl.eq
import org.maplibre.compose.interaction.ClickResult
import org.maplibre.compose.interaction.MapInteractions
import org.maplibre.compose.layers.CircleLayer
import org.maplibre.compose.map.MapEvent
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource
import org.maplibre.compose.style.BaseStyle
import org.maplibre.spatialk.geojson.Position

/** One comment's place plotted on [CommentsMap]: the comment id a selection reports and its place marker. */
data class CommentMapPoint(
    val id: Long,
    val marker: Marker,
)

/** The halo that marks the selected comment's place. */
private const val COMMENTS_SELECTION_HALO_LAYER_ID = "manage_comments_selection_halo"

/** The selected pin's halo radius: a soft disc around the pin's tip. */
private val COMMENTS_SELECTION_HALO_RADIUS = 18.dp

/** How far the map zooms in on a selected comment's place. */
private const val SELECTED_COMMENT_ZOOM = 14.0

/**
 * The wide manage-comments layout's map pane: the places the listed comments
 * belong to as the app's own place pins on one interactive map, with the
 * row-side selection highlighted and reported through [onSelect].
 *
 * The pane opens already fitted to [fitPoints] rather than at a world view that
 * animates to them, and fits the pins with room for their bodies. [points] are
 * the pins to plot — all listed comments, or only the comment the user picked
 * — while [fitPoints] defaults to them. Selection flies the camera to the
 * chosen comment's place, and a click on the map itself reports [onDeselect] and
 * lets the host restore the opening view. The fit follows the pane through
 * resizes until the user pans, zooms or selects a comment.
 *
 * MapLibre's logo and the expanded attribution pill are dropped, like the app's
 * other in-app maps. The host supplies the points, style and palette, so a test
 * can render the list without a GPU.
 */
@Composable
fun CommentsMap(
    points: List<CommentMapPoint>,
    selectedId: Long?,
    styleUrl: String,
    styleJson: String?,
    palette: MarkerPalette,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier,
    /** Runs when the map itself is clicked, so the host can drop the selection. */
    onDeselect: () -> Unit = {},
    /** The points the camera frames; defaults to the plotted [points]. */
    fitPoints: List<CommentMapPoint> = points,
    /** Where the pane opens when there is nothing to fit. */
    fallbackCamera: CameraPosition = CameraPosition(
        center = Position(0.0, 0.0),
        zoom = SELECTED_COMMENT_ZOOM,
    ),
) {
    val geoJson = remember(points) {
        points.map { it.marker.copy(id = it.id) }.toMarkerGeoJson()
    }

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
                fitEvents = fitPoints.map { EventsMapPoint(it.id, it.marker.lat, it.marker.lon) },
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
                id = COMMENTS_SELECTION_HALO_LAYER_ID,
                source = source,
                filter = all(
                    Feature.get("kind").convertToString().eq(const(MAP_OBJECT_KIND_MERCHANT)),
                    Feature.get("id").convertToString().eq(const(selectedId?.toString().orEmpty())),
                ),
                visible = selectedId != null,
                color = const(palette.markerBackground),
                opacity = const(0.3f),
                radius = const(COMMENTS_SELECTION_HALO_RADIUS),
            )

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
                callbacks {
                    click {
                        onUnhandled {
                            currentOnDeselect()
                            ClickResult.Consume
                        }
                    }
                }
            }
        }

        LaunchedEffect(state) {
            state.events.collect { event ->
                if (event is MapEvent.CameraMoveEnded &&
                    state.cameraMoveReason == CameraMoveReason.Gesture
                ) {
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
                        events = fitPoints.map { EventsMapPoint(it.id, it.marker.lat, it.marker.lon) },
                        width = size.width,
                        height = size.height,
                    )?.let(state::setCameraPosition)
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
                        center = Position(selected.marker.lon, selected.marker.lat),
                        zoom = state.cameraPosition.zoom.coerceAtLeast(SELECTED_COMMENT_ZOOM),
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
