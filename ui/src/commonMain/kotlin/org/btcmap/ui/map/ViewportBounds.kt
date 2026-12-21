package org.btcmap.ui.map

import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.pow
import org.maplibre.compose.camera.VisibleBounds
import org.maplibre.compose.camera.Viewport
import org.maplibre.spatialk.geojson.Position

/**
 * The viewport expanded so markers just off screen are preloaded, ported from
 * `org.btcmap.map.expand`.
 *
 * Longitude may fall just outside [-180, 180] for a viewport that crosses the
 * antimeridian; use [longitudeRanges] before querying the database, which only
 * holds longitudes in [-180, 180].
 */
data class ViewportBounds(
    val south: Double,
    val north: Double,
    val west: Double,
    val east: Double,
) {

    /**
     * The bounds of a rendered map viewport. MapLibre repeats the world
     * horizontally, so [VisibleBounds] carries continuous longitudes that may
     * fall outside [-180, 180]; [expand] and [longitudeRanges] handle them.
     */
    constructor(visible: VisibleBounds) : this(
        south = visible.south,
        north = visible.north,
        west = visible.west,
        east = visible.east,
    )

    companion object {

        fun expand(bounds: ViewportBounds, scaleFactor: Double = 2.0): ViewportBounds {
            val latitudeCenter = (bounds.south + bounds.north) / 2
            val latitudeSpan = (bounds.north - bounds.south) * scaleFactor

            val spansAntimeridian = bounds.east < bounds.west
            val wrapSpan = bounds.east + 360.0 - bounds.west
            val longitudeSpan =
                (if (spansAntimeridian) wrapSpan else bounds.east - bounds.west) * scaleFactor
            val longitudeCenter = if (spansAntimeridian) {
                normalizeLongitude(bounds.west + wrapSpan / 2)
            } else {
                (bounds.west + bounds.east) / 2
            }

            val south = (latitudeCenter - latitudeSpan / 2).coerceAtLeast(-90.0)
            val north = (latitudeCenter + latitudeSpan / 2).coerceAtMost(90.0)

            if (longitudeSpan >= 360.0) {
                return ViewportBounds(south, north, -180.0, 180.0)
            }

            return ViewportBounds(
                south = south,
                north = north,
                west = longitudeCenter - longitudeSpan / 2,
                east = longitudeCenter + longitudeSpan / 2,
            )
        }
    }

    /** Whether a point at [latitude]/[longitude] falls inside this bounds. */
    fun contains(latitude: Double, longitude: Double): Boolean {
        if (latitude < south || latitude > north) return false
        val lon = normalizeLongitude(longitude)
        return longitudeRanges().any { (west, east) -> lon in west..east }
    }

    /**
     * Whether every point in [other] is also in this bounds, so a viewport whose
     * features were already fetched can be served from the store without another
     * query.
     */
    fun covers(other: ViewportBounds): Boolean {
        if (other.south < south || other.north > north) return false
        val mine = longitudeRanges()
        return other.longitudeRanges().all { (west, east) ->
            mine.any { (mineWest, mineEast) -> west >= mineWest && east <= mineEast }
        }
    }

    /**
     * The longitude range(s) that together cover this bounds, split in two when
     * it crosses the antimeridian.
     */
    fun longitudeRanges(): List<Pair<Double, Double>> {
        if (east - west >= 360.0) {
            return listOf(-180.0 to 180.0)
        }
        val west = normalizeLongitude(west)
        val east = normalizeLongitude(east)
        return if (west <= east) {
            listOf(west to east)
        } else {
            listOf(-180.0 to east, west to 180.0)
        }
    }
}

private fun normalizeLongitude(longitude: Double): Double {
    var normalized = longitude
    while (normalized > 180.0) normalized -= 360.0
    while (normalized < -180.0) normalized += 360.0
    return normalized
}

/**
 * The bounds to query for [viewport].
 *
 * On a globe, sampling only the four corners is not enough: the viewport's
 * straight edges map to curved arcs, and the highest or lowest latitude can
 * lie along an edge midpoint that the corners miss (northern Europe was left
 * out of the query while its centre was on screen). When the sphere is small
 * enough that the corners fall outside it, unprojecting them gives points on
 * the horizon rather than the visible disc and the global box is too small.
 * In that case query the whole world; at those low zooms the whole world is
 * cheaper than losing visible features.
 */
internal fun viewportQueryBounds(viewport: Viewport, globeProjection: Boolean): ViewportBounds? {
    val visible = viewport.visibleBounds() ?: return null
    if (!globeProjection) return ViewportBounds(visible)

    val width = viewport.size.width.value.toDouble()
    val height = viewport.size.height.value.toDouble()
    if (viewportCornersOutsideGlobe(width, height, viewport.cameraPosition.zoom)) {
        return ViewportBounds(
            south = -90.0,
            north = 90.0,
            west = -180.0,
            east = 180.0,
        )
    }

    val positions = viewport.sampleGlobeEdges(width, height)
    val sampled = viewportBoundsFromPositions(
        positions = positions,
        referenceLongitude = viewport.cameraPosition.center.longitude,
    ) ?: return ViewportBounds(visible)
    return ViewportBounds(
        south = (sampled.south - GLOBE_QUERY_MARGIN_DEGREES).coerceAtLeast(-90.0),
        north = (sampled.north + GLOBE_QUERY_MARGIN_DEGREES).coerceAtMost(90.0),
        west = sampled.west - GLOBE_QUERY_MARGIN_DEGREES,
        east = sampled.east + GLOBE_QUERY_MARGIN_DEGREES,
    )
}

/**
 * Positions along the viewport's four edges. On the globe each edge curves
 * across the sphere, so sampling the edge rather than its endpoints captures
 * the latitude and longitude extremes of the visible area.
 */
private fun Viewport.sampleGlobeEdges(width: Double, height: Double): List<Position> {
    val positions = mutableListOf<Position>()
    for (step in 0..GLOBE_EDGE_SAMPLES) {
        val fraction = step.toDouble() / GLOBE_EDGE_SAMPLES
        val x = (width * fraction).toFloat().dp
        val y = (height * fraction).toFloat().dp
        listOf(
            DpOffset(x, 0.dp),
            DpOffset(x, height.dp),
            DpOffset(0.dp, y),
            DpOffset(width.dp, y),
        ).forEach { offset ->
            positionFromScreenLocation(offset)?.let(positions::add)
        }
    }
    return positions
}

/**
 * The north-aligned bounds of [positions], with longitudes unwrapped around
 * [referenceLongitude] so a viewport crossing the antimeridian stays one
 * continuous range.
 */
internal fun viewportBoundsFromPositions(
    positions: List<Position>,
    referenceLongitude: Double,
): ViewportBounds? {
    if (positions.isEmpty()) return null
    var south = Double.POSITIVE_INFINITY
    var north = Double.NEGATIVE_INFINITY
    var west = Double.POSITIVE_INFINITY
    var east = Double.NEGATIVE_INFINITY
    for (position in positions) {
        var lon = position.longitude - referenceLongitude
        while (lon > 180.0) lon -= 360.0
        while (lon <= -180.0) lon += 360.0
        val longitude = referenceLongitude + lon
        south = minOf(south, position.latitude)
        north = maxOf(north, position.latitude)
        west = minOf(west, longitude)
        east = maxOf(east, longitude)
    }
    return ViewportBounds(
        south = south,
        north = north,
        west = west,
        east = east,
    )
}

/**
 * Whether the viewport's corners can fall outside the rendered globe. The globe
 * renders with a circumference equal to MapLibre's world width at the current
 * zoom, so its diameter is `worldWidth / PI`. Keep a margin so a globe whose
 * corners are just inside the sphere still uses the regular visible bounds.
 */
internal fun viewportCornersOutsideGlobe(widthDp: Double, heightDp: Double, zoom: Double): Boolean {
    val globeDiameter = WORLD_WIDTH_DP_AT_ZOOM_0 * 2.0.pow(zoom) / PI
    val viewportDiagonal = hypot(widthDp, heightDp)
    return globeDiameter <= viewportDiagonal * GLOBE_CORNER_MARGIN
}

private const val WORLD_WIDTH_DP_AT_ZOOM_0 = 512.0
private const val GLOBE_CORNER_MARGIN = 1.15

/** How many segments each viewport edge is split into when sampling the globe. */
private const val GLOBE_EDGE_SAMPLES = 6

/** Extra degrees around the sampled globe bounds so edge markers are not cut off. */
private const val GLOBE_QUERY_MARGIN_DEGREES = 1.5
