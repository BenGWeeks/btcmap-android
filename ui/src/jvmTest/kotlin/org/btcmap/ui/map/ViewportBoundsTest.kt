package org.btcmap.ui.map

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The viewport arithmetic the map queries its features with, moved here from the
 * Views `LatLngBounds` extensions the map used before the shared map took over.
 */
class ViewportBoundsTest {

    @Test
    fun expand_doublesTheSpans() {
        val expanded = ViewportBounds.expand(bounds(south = 0.0, north = 10.0, west = 0.0, east = 20.0))

        assertEquals(15.0, expanded.north, EPSILON)
        assertEquals(-5.0, expanded.south, EPSILON)
        assertEquals(30.0, expanded.east, EPSILON)
        assertEquals(-10.0, expanded.west, EPSILON)
    }

    @Test
    fun expand_clampsLatitudeToThePoles() {
        val expanded = ViewportBounds.expand(bounds(south = 89.0, north = 90.0, west = 0.0, east = 10.0))

        assertEquals(90.0, expanded.north, EPSILON)
        assertTrue(expanded.south >= -90.0)
    }

    @Test
    fun expand_worldView_staysWithinTheWorld() {
        val expanded = ViewportBounds.expand(
            bounds(south = -90.0, north = 90.0, west = -180.0, east = 180.0),
        )

        assertEquals(-180.0, expanded.west, EPSILON)
        assertEquals(180.0, expanded.east, EPSILON)
    }

    @Test
    fun longitudeRanges_whenNotCrossing_returnsOneRange() {
        val ranges = ViewportBounds.expand(
            bounds(south = 0.0, north = 10.0, west = 0.0, east = 20.0),
        ).longitudeRanges()

        assertEquals(listOf(-10.0 to 30.0), ranges)
    }

    @Test
    fun longitudeRanges_whenEastAbove180_wrapsBothHalves() {
        val ranges = ViewportBounds(south = 0.0, north = 10.0, west = 175.0, east = 185.0)
            .longitudeRanges()

        assertEquals(listOf(-180.0 to -175.0, 175.0 to 180.0), ranges)
    }

    @Test
    fun longitudeRanges_whenWestBelowMinus180_wrapsBothHalves() {
        // Reachable after expand(): the west edge can fall past -180 while the
        // east edge stays inside the usual range. The old code left the west
        // edge below -180 and queried a range the database can never hold.
        val ranges = ViewportBounds(south = 0.0, north = 10.0, west = -183.5, east = -165.5)
            .longitudeRanges()

        assertEquals(listOf(-180.0 to -165.5, 176.5 to 180.0), ranges)
    }

    @Test
    fun longitudeRanges_coversAWrappedExpandedBounds() {
        // What expand() produces where a viewport crosses the antimeridian: a
        // west edge below 180 and an east edge above it. VisibleBounds itself
        // refuses east < west, so the case is built here directly.
        val ranges = ViewportBounds(south = 0.0, north = 10.0, west = 160.0, east = 200.0)
            .longitudeRanges()

        assertEquals(listOf(-180.0 to -160.0, 160.0 to 180.0), ranges)
    }

    @Test
    fun longitudeRanges_whenViewportWiderThanWorld_returnsWholeWorld() {
        val ranges = ViewportBounds(south = -10.0, north = 10.0, west = -200.0, east = 200.0)
            .longitudeRanges()

        assertEquals(listOf(-180.0 to 180.0), ranges)
    }

    @Test
    fun viewportCornersOutsideGlobe_whenGlobeSmallerThanViewportDiagonal() {
        // At zoom 0.6 the globe is ~247 dp across, well inside a 459x343 dp
        // viewport; its corners are off the globe.
        assertTrue(viewportCornersOutsideGlobe(widthDp = 459.0, heightDp = 343.0, zoom = 0.6))
    }

    @Test
    fun viewportCornersOutsideGlobe_whenGlobeCoversViewport() {
        // At zoom 6 the globe is far larger than the viewport, so every corner
        // lands on the map.
        assertFalse(viewportCornersOutsideGlobe(widthDp = 2195.0, heightDp = 1155.0, zoom = 6.0))
    }

    @Test
    fun viewportBoundsFromPositions_includesEdgeExtremesBetweenCorners() {
        // The corners of a globe viewport can sit south of a point on the
        // curved top edge; the bounds must include that edge midpoint.
        val bounds = viewportBoundsFromPositions(
            positions = listOf(
                position(longitude = -74.0, latitude = 43.0),
                position(longitude = 92.0, latitude = 43.0),
                position(longitude = 9.0, latitude = 65.0),
                position(longitude = -38.0, latitude = 10.0),
                position(longitude = 56.0, latitude = 10.0),
            ),
            referenceLongitude = 9.0,
        )

        assertTrue(bounds != null)
        val viewport = bounds
        assertEquals(-74.0, viewport.west, EPSILON)
        assertEquals(92.0, viewport.east, EPSILON)
        assertEquals(10.0, viewport.south, EPSILON)
        assertEquals(65.0, viewport.north, EPSILON)
    }

    @Test
    fun viewportBoundsFromPositions_unwrapsAcrossTheAntimeridian() {
        val bounds = viewportBoundsFromPositions(
            positions = listOf(
                position(longitude = 170.0, latitude = 10.0),
                position(longitude = -170.0, latitude = 10.0),
                position(longitude = 180.0, latitude = 20.0),
            ),
            referenceLongitude = 179.0,
        )

        val viewport = bounds!!
        assertEquals(170.0, viewport.west, EPSILON)
        assertEquals(190.0, viewport.east, EPSILON)
        assertEquals(10.0, viewport.south, EPSILON)
        assertEquals(20.0, viewport.north, EPSILON)
    }

    @Test
    fun covers_worldCoversAnyViewport() {
        val world = bounds(south = -90.0, north = 90.0, west = -180.0, east = 180.0)

        assertTrue(world.covers(bounds(south = 0.0, north = 10.0, west = 170.0, east = -170.0)))
        assertTrue(world.covers(bounds(south = -45.0, north = 45.0, west = -10.0, east = 10.0)))
    }

    @Test
    fun covers_aContainedViewport() {
        val outer = bounds(south = 0.0, north = 20.0, west = 0.0, east = 40.0)

        assertTrue(outer.covers(bounds(south = 5.0, north = 15.0, west = 10.0, east = 30.0)))
    }

    @Test
    fun covers_rejectsAViewportOutsideAnyEdge() {
        val outer = bounds(south = 0.0, north = 20.0, west = 0.0, east = 40.0)

        assertFalse(outer.covers(bounds(south = -1.0, north = 15.0, west = 10.0, east = 30.0)))
        assertFalse(outer.covers(bounds(south = 5.0, north = 21.0, west = 10.0, east = 30.0)))
        assertFalse(outer.covers(bounds(south = 5.0, north = 15.0, west = -1.0, east = 30.0)))
        assertFalse(outer.covers(bounds(south = 5.0, north = 15.0, west = 10.0, east = 41.0)))
    }

    @Test
    fun covers_aViewportAroundTheAntimeridian() {
        val outer = bounds(south = 0.0, north = 10.0, west = 170.0, east = -170.0)

        assertTrue(outer.covers(bounds(south = 2.0, north = 8.0, west = 175.0, east = -175.0)))
        assertFalse(outer.covers(bounds(south = 2.0, north = 8.0, west = 160.0, east = -175.0)))
    }

    private fun bounds(
        south: Double,
        north: Double,
        west: Double,
        east: Double,
    ): ViewportBounds = ViewportBounds(south = south, north = north, west = west, east = east)

    private fun position(longitude: Double, latitude: Double) =
        org.maplibre.spatialk.geojson.Position(longitude = longitude, latitude = latitude)

    private companion object {
        const val EPSILON = 1e-6
    }
}
