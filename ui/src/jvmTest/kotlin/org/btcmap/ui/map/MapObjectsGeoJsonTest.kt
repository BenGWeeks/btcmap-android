package org.btcmap.ui.map

import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.btcmap.db.table.event.Event
import org.btcmap.db.table.note.Note
import org.btcmap.db.table.place.Marker
import org.btcmap.json.parseJson
import org.junit.Assert
import org.junit.Test
import kotlin.time.Instant

class MapObjectsGeoJsonTest {
    private val now = Instant.parse("2026-06-01T00:00:00Z")

    @Test
    fun mapObjectsGeoJson_writesEveryKindAsItsOwnPointForMapLibreToCluster() {
        val features = features(
            merchants = listOf(marker(1L, lat = 10.0, lon = 20.0)),
            exchanges = listOf(marker(2L, lat = 10.001, lon = 20.001, icon = "local_atm")),
            events = listOf(event(3L, lat = 10.002, lon = 20.002)),
            notes = listOf(note(4L, lat = 10.003, lon = 20.003)),
        )

        Assert.assertEquals(4, features.size)
        Assert.assertEquals(
            listOf("merchant", "exchange", "event", "note"),
            features.map { it.jsonObject["properties"]!!.jsonObject["kind"]!!.jsonPrimitive.content },
        )
        Assert.assertTrue(
            features.none { it.jsonObject["properties"]!!.jsonObject["point_count"] != null },
        )
    }

    @Test
    fun mapObjectsGeoJson_keepsEachMarkerAtItsRealPosition() {
        val features = features(
            merchants = listOf(marker(7L, lat = 10.0, lon = 20.0)),
            notes = listOf(note(2L, lat = 12.0, lon = 22.0)),
        )

        Assert.assertEquals(2, features.size)
        val merchant = features[0].jsonObject["properties"]!!.jsonObject
        Assert.assertEquals("7", merchant["id"]!!.jsonPrimitive.content)
        Assert.assertNull(merchant["cluster"])
        val merchantCoordinates =
            features[0].jsonObject["geometry"]!!.jsonObject["coordinates"]!!.jsonArray
        Assert.assertEquals(20.0, merchantCoordinates[0].jsonPrimitive.content.toDouble(), 1e-9)
        Assert.assertEquals(10.0, merchantCoordinates[1].jsonPrimitive.content.toDouble(), 1e-9)
        val note = features[1].jsonObject["properties"]!!.jsonObject
        Assert.assertEquals("note", note["kind"]!!.jsonPrimitive.content)
    }

    @Test
    fun mapObjectsGeoJson_leavesOutHiddenKinds() {
        val features = features(
            visibleKinds = setOf(MarkerKind.Merchants),
            merchants = listOf(marker(1L, lat = 10.0, lon = 20.0)),
            notes = listOf(note(2L, lat = 10.0, lon = 20.0)),
        )

        Assert.assertEquals(1, features.size)
        val properties = features[0].jsonObject["properties"]!!.jsonObject
        Assert.assertEquals("merchant", properties["kind"]!!.jsonPrimitive.content)
    }

    private fun features(
        visibleKinds: Set<MarkerKind> = MarkerKind.entries.toSet(),
        merchants: List<Marker> = emptyList(),
        exchanges: List<Marker> = emptyList(),
        events: List<Event> = emptyList(),
        notes: List<Note> = emptyList(),
    ) = parseJson(
        mapObjectsGeoJson(
            visibleKinds = visibleKinds,
            merchants = merchants,
            exchanges = exchanges,
            events = events,
            notes = notes,
            now = now,
        ),
    ).jsonObject["features"]!!.jsonArray

    private fun marker(
        id: Long,
        lat: Double,
        lon: Double,
        icon: String = "local_cafe",
    ) = Marker(
        id = id,
        lat = lat,
        lon = lon,
        icon = icon,
        boostedUntil = null,
        requiredAppUrl = null,
        comments = 0,
        verifiedAt = null,
    )

    private fun event(id: Long, lat: Double, lon: Double) = Event(
        id = id,
        lat = lat,
        lon = lon,
        name = "Event",
        website = null,
        startsAt = now,
        endsAt = null,
        type = "meetup",
    )

    private fun note(id: Long, lat: Double, lon: Double) = Note(
        id = id,
        lat = lat,
        lon = lon,
        text = "note",
        icon = "notes",
        public = false,
        createdAt = now,
        updatedAt = now,
    )
}
