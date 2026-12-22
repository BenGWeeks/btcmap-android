package org.btcmap.ui.map

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.runBlocking
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.CameraUpdate
import org.maplibre.spatialk.geojson.Position

class ClusterZoomTest {
    private val cluster = Position(0.12, 52.21)

    @Test
    fun largerZoomsTakeLongerWithinTheAnimationLimits() {
        assertEquals(300.milliseconds, clusterAnimation(0.25).duration)
        assertEquals(600.milliseconds, clusterAnimation(3.0).duration)
        assertEquals(900.milliseconds, clusterAnimation(8.0).duration)
    }

    @Test
    fun usesTheFittedCenterAndZoomWithoutResettingOrientation() = runBlocking {
        val fit = CameraPosition(Position(0.13, 52.20), zoom = 12.5, bearing = 45.0, pitch = 30.0)
        val update = clusterCameraUpdate(9.0, cluster, 3, { fit }) { error("Unnecessary expansion query") }
        assertEquals(CameraUpdate(center = fit.center, zoom = 12.5), update)
    }

    @Test
    fun limitsTheZoomForCoincidentPins() = runBlocking {
        val fit = CameraPosition(cluster, zoom = 22.0)
        val update = clusterCameraUpdate(14.0, cluster, 2, { fit }) { null }
        assertEquals(17.0, update?.zoom)
    }

    @Test
    fun expandsLargeGroupsWithoutLoadingAllTheirPoints() = runBlocking {
        val update = clusterCameraUpdate(4.0, cluster, 1000, { error("Unexpected leaf query") }) { 6.0 }
        assertEquals(CameraUpdate(center = cluster, zoom = 6.0), update)
    }

    @Test
    fun usesTheNextSplitWhenTheGroupCannotBeFitted() = runBlocking {
        val expected = CameraUpdate(center = cluster, zoom = 11.0)
        assertEquals(expected, clusterCameraUpdate(9.0, cluster, 2, { null }) { 11.0 })
        val tooWide = CameraPosition(cluster, zoom = 8.0)
        assertEquals(expected, clusterCameraUpdate(9.0, cluster, 3, { tooWide }) { 11.0 })
    }

    @Test
    fun ignoresExpiredClustersAndNeverZoomsOut() = runBlocking {
        assertNull(clusterCameraUpdate(9.0, cluster, 2, { null }) { null })
        assertNull(clusterCameraUpdate(9.0, cluster, 2, { null }) { 8.0 })
    }
}
