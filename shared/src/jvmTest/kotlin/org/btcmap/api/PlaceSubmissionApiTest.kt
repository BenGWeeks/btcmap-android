package org.btcmap.api

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert
import org.junit.Test

class PlaceSubmissionApiTest : ApiTestBase() {
    @Test
    fun submitPlace_postsCoordinatesAndExtraFields() = runTest {
        enqueueJson("""{"id":18108,"origin":"user"}""")

        val response = api().submitPlace(
            lat = 18.2649,
            lon = 98.5013,
            category = "cafe",
            name = "Satoshi Cafe",
            address = "1 Main St",
            website = "https://example.com",
            description = "Great coffee",
        )

        val request = takeRequest()
        Assert.assertEquals("POST", request.method)
        Assert.assertEquals("/v4/place-submissions", request.url.encodedPath)
        Assert.assertEquals(
            """{"lat":18.2649,"lon":98.5013,"category":"cafe","name":"Satoshi Cafe","extra_fields":{"origin":"$userAgent","address":"1 Main St","website":"https://example.com","description":"Great coffee"}}""",
            request.jsonBody(),
        )
        Assert.assertEquals(18108L, response.id)
    }

    @Test
    fun submitPlace_sendsOriginWhenExtraFieldsBlank() = runTest {
        enqueueJson("""{"id":18109,"origin":"user"}""")

        api().submitPlace(
            lat = 1.0,
            lon = 2.0,
            category = "cafe",
            name = "Satoshi Cafe",
            address = "  ",
            website = null,
            description = null,
        )

        val request = takeRequest()
        Assert.assertEquals(
            """{"lat":1.0,"lon":2.0,"category":"cafe","name":"Satoshi Cafe","extra_fields":{"origin":"$userAgent"}}""",
            request.jsonBody(),
        )
    }

    @Test
    fun getOpenPlaceSubmissions_parsesTheOpenListAndOptionalSource() = runTest {
        enqueueJson(
            """
            [
                {
                    "id": 18108,
                    "origin": "square",
                    "external_id": "LV1",
                    "lat": 40.0429202,
                    "lon": -76.3631632,
                    "category": "beauty_and_barber_shops",
                    "name": "Vibrissae LLC",
                    "extra_fields": {},
                    "ticket_url": "https://gitea.btcmap.org/teambtcmap/btcmap-data/issues/24272",
                    "revoked": false,
                    "submitted_by": 7,
                    "created_at": "2026-08-25T02:25:35.917Z",
                    "updated_at": "2026-08-25T02:35:01.334Z"
                }
            ]
            """.trimIndent()
        )

        val submissions = api().getOpenPlaceSubmissions(source = "square")

        val request = takeRequest()
        Assert.assertEquals("GET", request.method)
        Assert.assertEquals("/v4/place-submissions", request.url.encodedPath)
        Assert.assertEquals("square", request.url.queryParameter("source"))
        Assert.assertEquals(1, submissions.size)
        Assert.assertEquals("Vibrissae LLC", submissions[0].name)
        Assert.assertEquals("square", submissions[0].origin)
        Assert.assertEquals("LV1", submissions[0].externalId)
        Assert.assertEquals(
            "https://gitea.btcmap.org/teambtcmap/btcmap-data/issues/24272",
            submissions[0].ticketUrl,
        )
    }

    @Test
    fun getMyPlaceSubmissions_parsesAllStatesAndOptionalFields() = runTest {
        enqueueJson(
            """
            [
                {
                    "id": 18108,
                    "origin": "user",
                    "external_id": "abc",
                    "lat": 18.2649,
                    "lon": 98.5013,
                    "category": "cafe",
                    "name": "Satoshi Cafe",
                    "extra_fields": {"address": "1 Main St"},
                    "ticket_url": "https://gitea.btcmap.org/teambtcmap/btcmap-data/issues/24272",
                    "revoked": false,
                    "submitted_by": 7,
                    "created_at": "2026-08-25T02:25:35.917Z",
                    "updated_at": "2026-08-25T02:35:01.334Z"
                },
                {
                    "id": 18107,
                    "origin": "user",
                    "external_id": "def",
                    "lat": 1.0,
                    "lon": 2.0,
                    "category": "restaurant",
                    "name": "Closed Place",
                    "extra_fields": {},
                    "revoked": true,
                    "created_at": "2026-08-20T02:25:35.917Z",
                    "updated_at": "2026-08-21T02:25:35.917Z",
                    "closed_at": "2026-08-21T02:25:35.917Z",
                    "deleted_at": "2026-08-22T02:25:35.917Z"
                }
            ]
            """.trimIndent()
        )

        val submissions = api().getMyPlaceSubmissions()

        val request = takeRequest()
        Assert.assertEquals("GET", request.method)
        Assert.assertEquals("/v4/users/me/place-submissions", request.url.encodedPath)
        Assert.assertEquals(2, submissions.size)

        val open = submissions[0]
        Assert.assertEquals(18108L, open.id)
        Assert.assertEquals("user", open.origin)
        Assert.assertEquals("abc", open.externalId)
        Assert.assertEquals(18.2649, open.lat, 0.0)
        Assert.assertEquals(98.5013, open.lon, 0.0)
        Assert.assertEquals("cafe", open.category)
        Assert.assertEquals("Satoshi Cafe", open.name)
        Assert.assertEquals("1 Main St", open.extraFields["address"]?.jsonPrimitive?.content)
        Assert.assertEquals(
            "https://gitea.btcmap.org/teambtcmap/btcmap-data/issues/24272",
            open.ticketUrl,
        )
        Assert.assertFalse(open.revoked)
        Assert.assertEquals(7L, open.submittedBy)
        Assert.assertNull(open.closedAt)
        Assert.assertNull(open.deletedAt)

        val revoked = submissions[1]
        Assert.assertTrue(revoked.revoked)
        Assert.assertEquals("2026-08-21T02:25:35.917Z", revoked.closedAt)
        Assert.assertEquals("2026-08-22T02:25:35.917Z", revoked.deletedAt)
        Assert.assertNull(revoked.submittedBy)
        Assert.assertNull(revoked.ticketUrl)
    }
}
