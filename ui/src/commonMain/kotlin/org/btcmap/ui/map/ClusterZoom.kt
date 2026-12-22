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
import org.maplibre.compose.style.StyleHandleException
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
) {
    val handle = style.sources[source] ?: return
    val point = cluster.geometry as? Point ?: return
    val count = (cluster.properties?.get("point_count") as? JsonPrimitive)?.intOrNull ?: return
    val camera = cameraPosition
    val update = try {
        clusterCameraUpdate(
            currentZoom = camera.zoom,
            center = point.coordinates,
            count = count,
            fit = {
                val points = handle.getClusterLeaves(cluster, limit = count, offset = 0)
                    ?.features?.mapNotNull { (it.geometry as? Point)?.coordinates }
                if (points?.size == count) fitCluster(points, camera) else null
            },
            expansionZoom = { handle.getClusterExpansionZoom(cluster) },
        )
    } catch (_: StyleHandleException) {
        // The source may have changed while querying the tapped cluster.
        return
    }
    val targetZoom = update?.zoom ?: return
    animateCamera(update, clusterAnimation(targetZoom - camera.zoom))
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
    currentZoom: Double,
    center: Position,
    count: Int,
    fit: suspend () -> CameraPosition?,
    expansionZoom: suspend () -> Double?,
): CameraUpdate? {
    if (count in 2..MAX_FIT_POINTS) {
        val camera = fit()
        if (camera != null && camera.zoom > currentZoom) {
            return CameraUpdate(center = camera.center, zoom = camera.zoom.coerceAtMost(MAX_FIT_ZOOM))
        }
    }
    val zoom = expansionZoom() ?: return null
    if (zoom <= currentZoom) return null
    return CameraUpdate(center = center, zoom = zoom)
}
