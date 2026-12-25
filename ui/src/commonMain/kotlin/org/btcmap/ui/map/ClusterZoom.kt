package org.btcmap.ui.map

import androidx.compose.ui.unit.dp
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import org.maplibre.compose.camera.CameraAnimation
import org.maplibre.compose.camera.CameraFit
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.CameraUpdate
import org.maplibre.compose.camera.CubicBezier
import org.maplibre.compose.camera.DpPadding
import org.maplibre.compose.map.MapState
import org.maplibre.compose.source.GeoJsonSource
import org.btcmap.util.rethrowIfCancellation
import org.maplibre.spatialk.geojson.Feature
import org.maplibre.spatialk.geojson.Geometry
import org.maplibre.spatialk.geojson.Point
import org.maplibre.spatialk.geojson.Position

// Bound the work per tap. Large clusters can contain thousands of places.
private const val MAX_FIT_POINTS = 10
private const val MAX_FIT_ZOOM = 17.0

internal suspend fun MapState.zoomToCluster(
    source: GeoJsonSource,
    cluster: Feature<Geometry, JsonObject?>,
    isCurrent: () -> Boolean,
) {
    val handle = try { style.sources[source] } catch (e: Exception) {
        e.rethrowIfCancellation()
        null
    } ?: return
    val camera = cameraPosition
    val update = clusterCameraUpdate(
        cluster = cluster,
        currentZoom = camera.zoom,
        expansionZoom = { handle.getClusterExpansionZoom(cluster) },
        leaves = { limit ->
            handle.getClusterLeaves(cluster, limit = limit, offset = 0)
                ?.features?.mapNotNull { (it.geometry as? Point)?.coordinates }
        },
        fit = { points -> fitCluster(points, camera) },
        isCurrent = isCurrent,
    )
    val targetZoom = update?.zoom ?: return
    try {
        animateCamera(update, clusterAnimation(targetZoom - camera.zoom))
    } catch (e: Exception) {
        // A style replacement can also invalidate the camera between query and animation.
        e.rethrowIfCancellation()
    }
}

// Give larger jumps more time to reveal the pins, while keeping repeated taps responsive.
internal fun clusterAnimation(zoomDelta: Double) = CameraAnimation.Ease {
    duration = (zoomDelta * 200).coerceIn(300.0, 900.0).milliseconds
    easing = CubicBezier.EaseInOut
}

private suspend fun MapState.fitCluster(points: List<Position>, camera: CameraPosition): CameraPosition? {
    val size = viewport?.size ?: return null
    // Keep pins clear of the search bar and side controls, even in landscape.
    val side = minOf(96.dp, size.width / 4)
    val vertical = minOf(160.dp, size.height / 4)
    return cameraForCoordinates(
        points,
        CameraFit(
            bearing = camera.bearing,
            pitch = camera.pitch,
            margin = DpPadding(side, vertical, side, vertical),
        ),
    )
}

internal suspend fun clusterCameraUpdate(
    cluster: Feature<Geometry, JsonObject?>,
    currentZoom: Double,
    expansionZoom: suspend () -> Double?,
    leaves: suspend (Int) -> List<Position>?,
    fit: suspend (List<Position>) -> CameraPosition?,
    isCurrent: () -> Boolean,
): CameraUpdate? {
    val point = cluster.geometry as? Point ?: return null
    val count = (cluster.properties?.get("point_count") as? JsonPrimitive)?.intOrNull ?: return null
    if (count < 2 || currentZoom >= MAX_FIT_ZOOM) return null

    // A fit alone can stop just short of the zoom that actually splits the bubble.
    val split: Double
    val camera: CameraPosition?
    try {
        split = expansionZoom() ?: return null
        if (!split.isFinite() || split <= currentZoom) return null
        camera = if (count <= MAX_FIT_POINTS) {
            // Asking for one extra leaf also catches an ID reused for a larger group.
            val points = leaves(count + 1) ?: return null
            if (points.size != count) return null
            fit(points)
        } else null
    } catch (e: Exception) {
        e.rethrowIfCancellation()
        return null
    }

    // A viewport refresh can replace the source data while the queries are suspended.
    if (!isCurrent()) return null
    val fitted = camera?.takeIf { it.zoom > currentZoom }
    val zoom = maxOf(split, fitted?.zoom ?: currentZoom).coerceAtMost(MAX_FIT_ZOOM)
    return CameraUpdate(center = fitted?.center ?: point.coordinates, zoom = zoom)
}
