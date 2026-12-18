package org.btcmap.api

import kotlinx.coroutines.test.runTest
import org.junit.Assert
import org.junit.Test

class ActivityApiTest : ApiTestBase() {
    @Test
    fun getActivity_sendsScopesAndParsesAllFields() = runTest {
        enqueueJson(ACTIVITY)

        val items = api().getActivity(areaIds = listOf("germany", "berlin"), days = 30)

        val request = takeRequest()
        Assert.assertEquals("GET", request.method)
        Assert.assertEquals("/v4/activity", request.url.encodedPath)
        Assert.assertEquals("germany,berlin", request.url.queryParameter("areas"))
        Assert.assertEquals("30", request.url.queryParameter("days"))

        Assert.assertEquals(2, items.size)
        val item = items[0]
        Assert.assertEquals("place_boosted", item.type)
        Assert.assertEquals(38625L, item.placeId)
        Assert.assertEquals("Example Cafe", item.placeName)
        Assert.assertEquals(12345L, item.osmUserId)
        Assert.assertEquals("alice", item.osmUserName)
        Assert.assertEquals("lightning:alice@example", item.osmUserTip)
        Assert.assertEquals("https://api.btcmap.org/og/element/38625", item.image)
        Assert.assertEquals("2026-04-20T12:00:00Z", item.date)
        Assert.assertEquals(30L, item.durationDays)
        Assert.assertEquals("great spot", item.comment)
    }

    @Test
    fun getActivity_parsesNullAndBlankOptionalFields() = runTest {
        enqueueJson(
            """
            [
                {
                    "type": "place_added",
                    "place_id": 1,
                    "osm_user_id": null,
                    "osm_user_name": "  ",
                    "osm_user_tip": null,
                    "image": null,
                    "date": "2026-04-20T12:00:00Z",
                    "duration_days": null,
                    "comment": null
                }
            ]
            """.trimIndent()
        )

        val item = api().getActivity(areaIds = listOf("1"), days = 7).single()

        Assert.assertNull(item.placeName)
        Assert.assertNull(item.osmUserId)
        Assert.assertNull(item.osmUserName)
        Assert.assertNull(item.osmUserTip)
        Assert.assertNull(item.image)
        Assert.assertNull(item.durationDays)
        Assert.assertNull(item.comment)
    }

    @Test
    fun getActivity_sendsAreasAndPlaces() = runTest {
        enqueueJson("[]")

        api().getActivity(areaIds = listOf("germany"), placeIds = listOf("1", "2"), days = 30)

        val request = takeRequest()
        Assert.assertEquals("germany", request.url.queryParameter("areas"))
        Assert.assertEquals("1,2", request.url.queryParameter("places"))
        Assert.assertEquals("30", request.url.queryParameter("days"))
    }

    @Test
    fun getActivity_sendsOnlyPlacesWhenNoAreas() = runTest {
        enqueueJson("[]")

        api().getActivity(areaIds = emptyList(), placeIds = listOf("7"))

        val request = takeRequest()
        Assert.assertNull(request.url.queryParameter("areas"))
        Assert.assertEquals("7", request.url.queryParameter("places"))
        Assert.assertEquals("7", request.url.queryParameter("days"))
    }

    @Test
    fun getActivity_returnsEmptyWithoutRequestWhenNoScope() = runTest {
        val items = api().getActivity(areaIds = emptyList(), placeIds = emptyList(), days = 7)

        Assert.assertTrue(items.isEmpty())
        Assert.assertEquals(0, server.requestCount)
    }

    @Test
    fun getAreaActivity_sendsPathAndWindowAndParsesAllFields() = runTest {
        enqueueJson(AREA_ACTIVITY)

        val items = api().getAreaActivity(areaId = "grand-paris", days = 30, limit = 5)

        val request = takeRequest()
        Assert.assertEquals("GET", request.method)
        Assert.assertEquals("/v4/areas/grand-paris/activity", request.url.encodedPath)
        Assert.assertEquals("30", request.url.queryParameter("days"))
        Assert.assertEquals("5", request.url.queryParameter("limit"))

        Assert.assertEquals(1, items.size)
        val item = items.single()
        Assert.assertEquals(38625L, item.placeId)
        Assert.assertEquals("Example Cafe", item.placeName)
        Assert.assertEquals("node", item.osmType)
        Assert.assertEquals(123456789L, item.osmId)
        Assert.assertEquals(3L, item.version)
        Assert.assertEquals(987654L, item.changesetId)
        Assert.assertEquals(12345L, item.osmUserId)
        Assert.assertEquals("alice", item.osmUserName)
        Assert.assertEquals("https://www.openstreetmap.org/node/123456789", item.osmUrl)
        Assert.assertEquals(
            "alice changed website from https://old.example to https://new.example for Example Cafe",
            item.summary,
        )
        Assert.assertEquals("2026-04-20T12:00:00Z", item.date)
        val change = item.changes.single()
        Assert.assertEquals("tag_changed", change.type)
        Assert.assertEquals("website", change.key)
        Assert.assertEquals("https://old.example", change.oldValue)
        Assert.assertEquals("https://new.example", change.newValue)
        Assert.assertEquals(
            "Changed website from https://old.example to https://new.example",
            change.description,
        )
    }

    @Test
    fun getAreaActivity_parsesNullAndBlankOptionalFields() = runTest {
        enqueueJson(
            """
            [
                {
                    "place_id": 1,
                    "place_name": "  ",
                    "osm_type": "way",
                    "osm_id": 2,
                    "version": 1,
                    "changeset_id": null,
                    "osm_user_id": null,
                    "osm_user_name": null,
                    "osm_url": "https://www.openstreetmap.org/way/2",
                    "summary": "Someone added 1",
                    "changes": [
                        {
                            "type": "deleted",
                            "key": null,
                            "old_value": null,
                            "new_value": null,
                            "description": "Deleted place from OpenStreetMap"
                        }
                    ],
                    "date": "2026-04-20T12:00:00Z"
                }
            ]
            """.trimIndent(),
        )

        val item = api().getAreaActivity("7").single()

        Assert.assertNull(item.placeName)
        Assert.assertNull(item.changesetId)
        Assert.assertNull(item.osmUserId)
        Assert.assertNull(item.osmUserName)
        val change = item.changes.single()
        Assert.assertNull(change.key)
        Assert.assertNull(change.oldValue)
        Assert.assertNull(change.newValue)
    }

    private companion object {
        const val ACTIVITY = """
            [
                {
                    "type": "place_boosted",
                    "place_id": 38625,
                    "place_name": "Example Cafe",
                    "osm_user_id": 12345,
                    "osm_user_name": "alice",
                    "osm_user_tip": "lightning:alice@example",
                    "image": "https://api.btcmap.org/og/element/38625",
                    "date": "2026-04-20T12:00:00Z",
                    "duration_days": 30,
                    "comment": "great spot"
                },
                {
                    "type": "place_added",
                    "place_id": 1,
                    "place_name": "New",
                    "date": "2026-04-20T12:00:00Z"
                }
            ]
        """

        const val AREA_ACTIVITY = """
            [
                {
                    "place_id": 38625,
                    "place_name": "Example Cafe",
                    "osm_type": "node",
                    "osm_id": 123456789,
                    "version": 3,
                    "changeset_id": 987654,
                    "osm_user_id": 12345,
                    "osm_user_name": "alice",
                    "osm_url": "https://www.openstreetmap.org/node/123456789",
                    "summary": "alice changed website from https://old.example to https://new.example for Example Cafe",
                    "changes": [
                        {
                            "type": "tag_changed",
                            "key": "website",
                            "old_value": "https://old.example",
                            "new_value": "https://new.example",
                            "description": "Changed website from https://old.example to https://new.example"
                        }
                    ],
                    "date": "2026-04-20T12:00:00Z"
                }
            ]
        """
    }
}
