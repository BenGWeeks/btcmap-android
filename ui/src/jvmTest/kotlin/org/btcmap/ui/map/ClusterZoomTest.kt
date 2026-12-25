package org.btcmap.ui.map

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.CameraUpdate
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import org.maplibre.spatialk.geojson.Feature
import org.maplibre.spatialk.geojson.Geometry
import org.maplibre.spatialk.geojson.Point
import org.maplibre.spatialk.geojson.Position

class ClusterZoomTest {
    private val cluster = Position(0.12, 52.21)
    private val fittedCenter = Position(0.13, 52.20)

    private fun tap(
        count: Int? = 3,
        currentZoom: Double = 9.5,
        expansionZoom: () -> Double? = { 10.0 },
        leaves: (Int) -> List<Position>? = { List(checkNotNull(count)) { cluster } },
        fit: (List<Position>) -> CameraPosition? = { null },
        isCurrent: () -> Boolean = { true },
    ): CameraUpdate? = runBlocking {
        val properties = buildJsonObject { if (count != null) put("point_count", count) }
        clusterCameraUpdate(
            cluster = Feature<Geometry, JsonObject?>(Point(cluster), properties),
            currentZoom = currentZoom,
            expansionZoom = expansionZoom,
            leaves = leaves,
            fit = fit,
            isCurrent = isCurrent,
        )
    }

    @Test
    fun largerZoomsTakeLongerWithinTheAnimationLimits() {
        assertEquals(300.milliseconds, clusterAnimation(0.25).duration)
        assertEquals(300.milliseconds, clusterAnimation(1.5).duration)
        assertEquals(600.milliseconds, clusterAnimation(3.0).duration)
        assertEquals(900.milliseconds, clusterAnimation(4.5).duration)
        assertEquals(900.milliseconds, clusterAnimation(8.0).duration)
    }

    @Test
    fun usesTheFittedCenterAndZoomWithoutResettingOrientation() {
        val fit = CameraPosition(fittedCenter, zoom = 12.5, bearing = 45.0, pitch = 30.0)
        assertEquals(CameraUpdate(center = fittedCenter, zoom = 12.5), tap(fit = { fit }))
    }

    @Test
    fun reachesTheSplitEvenWhenTheFitBarelyZoomsIn() {
        for (zoom in listOf(9.86, 9.5 + 1e-9)) {
            val update = tap(fit = { CameraPosition(fittedCenter, zoom = zoom) })
            assertEquals(CameraUpdate(center = fittedCenter, zoom = 10.0), update)
        }
    }

    @Test
    fun limitsTheZoomForCoincidentPins() {
        val update = tap(
            count = 2,
            currentZoom = 14.0,
            expansionZoom = { 15.0 },
            fit = { CameraPosition(cluster, zoom = 22.0) },
        )
        assertEquals(17.0, update?.zoom)
    }

    @Test
    fun expandsLargeGroupsWithoutLoadingAllTheirPoints() {
        val fit = CameraPosition(fittedCenter, zoom = 11.5)
        assertEquals(11.5, tap(count = 10, fit = { fit })?.zoom)
        val update = tap(count = 11, leaves = { error("Unexpected leaf query") })
        assertEquals(CameraUpdate(center = cluster, zoom = 10.0), update)
    }

    @Test
    fun usesTheNextSplitWhenTheGroupCannotBeFitted() {
        val expected = CameraUpdate(center = cluster, zoom = 10.0)
        assertEquals(expected, tap())
        assertEquals(expected, tap(fit = { CameraPosition(fittedCenter, zoom = 8.0) }))
    }

    @Test
    fun ignoresExpiredClustersAndNeverZoomsOut() {
        assertNull(tap(expansionZoom = { null }))
        assertNull(tap(expansionZoom = { 8.0 }))
        assertNull(tap(expansionZoom = { Double.NaN }))
    }

    @Test
    fun skipsFeaturesWithoutAPointCount() {
        assertNull(tap(count = null, expansionZoom = { error("Unexpected cluster query") }))
    }

    @Test
    fun ignoresMissingLeavesAndReusedIdsWithDifferentCounts() {
        assertNull(tap(leaves = { null }))
        assertNull(tap(leaves = { listOf(cluster, cluster) }))
        assertNull(tap(leaves = { limit -> List(limit) { cluster } }))
    }

    @Test
    fun discardsResultsAfterTheSourceChanges() {
        var current = true
        val update = tap(
            fit = {
                current = false
                CameraPosition(fittedCenter, zoom = 12.0)
            },
            isCurrent = { current },
        )
        assertNull(update)
        assertNull(tap(count = 1000, isCurrent = { false }))
    }

    @Test
    fun maxClusterZoomStillFitsBelowCameraCap() {
        val split = MAP_CLUSTER_MAX_ZOOM + 1.0
        assertTrue(requireNotNull(tap(expansionZoom = { split })).zoom!! >= split)
    }

    @Test
    fun ignoresStyleQueryFailures() {
        val failure = IllegalStateException("Source expired")
        assertFailsWith<CancellationException> { tap(expansionZoom = { throw CancellationException() }) }
        assertNull(tap(fit = { throw failure }))
        assertNull(tap(expansionZoom = { throw failure }))
        assertNull(tap(leaves = { throw failure }))
    }
}
