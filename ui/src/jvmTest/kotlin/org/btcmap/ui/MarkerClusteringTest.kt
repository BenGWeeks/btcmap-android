package org.btcmap.ui

import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MarkerClusteringTest {

    @Test
    fun markerCellDegrees_lowZoomKeepsCellsNearEightyScreenPixels() {
        val cell = markerCellDegrees(2.0)
        val cellPixels = cell * 512.0 * 2.0.pow(2.0) / 360.0

        assertEquals(80.0, cellPixels, 1e-6)
    }

    @Test
    fun markerCellDegrees_fractionalZoomTracksTheZoom() {
        // Near zoom 2 the cell must not still use the zoom-1 size, which would
        // make clusters twice as wide as intended.
        val cell = markerCellDegrees(1.9)
        val cellPixels = cell * 512.0 * 2.0.pow(1.9) / 360.0

        assertTrue(cellPixels in 60.0..100.0)
    }

    @Test
    fun markerCellDegrees_atClusterMaxZoomDropsClustering() {
        assertEquals(0.0, markerCellDegrees(14.0))
    }
}
