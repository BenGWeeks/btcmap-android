package org.btcmap.db.table.event

import org.btcmap.db.table.area.AreaGeometry
import org.junit.Assert
import org.junit.Test
import kotlin.time.Instant

class EventExtTest {

    @Test
    fun isWithin_pointInsidePolygon_isTrue() {
        val geometry = AreaGeometry.parse(POLYGON)

        Assert.assertTrue(event(lat = 48.86, lon = 2.35).isWithin(geometry))
    }

    @Test
    fun isWithin_pointOutsidePolygon_isFalse() {
        val geometry = AreaGeometry.parse(POLYGON)

        Assert.assertFalse(event(lat = 48.0, lon = 2.35).isWithin(geometry))
        Assert.assertFalse(event(lat = 48.86, lon = 10.0).isWithin(geometry))
    }

    @Test
    fun isWithin_nullGeoJson_isFalse() {
        Assert.assertFalse(event(lat = 0.0, lon = 0.0).isWithin(AreaGeometry.parse(null)))
    }

    @Test
    fun soonestPerLocation_keepsOnlyTheSoonestEventAtEachCoordinate() {
        val later = event(id = 1L, lat = 50.85, lon = 4.35, startsAt = "2027-02-10T18:30:00Z")
        val sooner = event(id = 2L, lat = 50.85, lon = 4.35, startsAt = "2027-01-13T18:30:00Z")
        val elsewhere = event(id = 3L, lat = 51.32, lon = 4.95, startsAt = "2027-03-05T18:00:00Z")

        val kept = listOf(later, elsewhere, sooner).soonestPerLocation()

        Assert.assertEquals(setOf(2L, 3L), kept.map { it.id }.toSet())
    }

    @Test
    fun soonestPerLocation_tieBreaksByEventId() {
        val first = event(id = 5L, lat = 50.85, lon = 4.35, startsAt = "2027-01-13T18:30:00Z")
        val second = event(id = 5L + 1L, lat = 50.85, lon = 4.35, startsAt = "2027-01-13T18:30:00Z")

        val kept = listOf(second, first).soonestPerLocation()

        Assert.assertEquals(listOf(5L), kept.map { it.id })
    }

    private fun event(
        id: Long = 1L,
        lat: Double,
        lon: Double,
        startsAt: String = "2026-01-01T00:00:00Z",
    ): Event {
        return Event(
            id = id,
            lat = lat,
            lon = lon,
            name = "Event",
            website = null,
            startsAt = Instant.parse(startsAt),
            endsAt = null,
        )
    }

    private companion object {
        const val POLYGON =
            """{"type":"Polygon","coordinates":[[[2.22,48.81],[2.47,48.81],[2.47,48.91],[2.22,48.91],[2.22,48.81]]]}"""
    }
}
