package org.btcmap.api

import kotlinx.coroutines.test.runTest
import org.junit.Assert
import org.junit.Test

class OsmUserApiTest : ApiTestBase() {

    private fun osmApi(): Api = api(osmApiBaseUrl = baseUrl().toString().trimEnd('/'))

    @Test
    fun getOsmUserAvatarUrl_parsesAndCachesTheAvatarUrl() = runTest {
        enqueueJson(
            """
            {
                "version": "0.6",
                "user": {
                    "id": 42,
                    "display_name": "alice",
                    "img": { "href": "https://example.invalid/alice.png" }
                }
            }
            """.trimIndent(),
        )
        val api = osmApi()

        Assert.assertEquals("https://example.invalid/alice.png", api.getOsmUserAvatarUrl(42))
        Assert.assertEquals("https://example.invalid/alice.png", api.getOsmUserAvatarUrl(42))

        val request = takeRequest()
        Assert.assertEquals("/api/0.6/user/42.json", request.url.encodedPath)
        Assert.assertEquals(1, server.requestCount)
    }

    @Test
    fun getOsmUserAvatarUrl_cachesAUserWithoutAnAvatar() = runTest {
        enqueueJson("""{"version":"0.6","user":{"id":42,"display_name":"alice"}}""")
        val api = osmApi()

        Assert.assertNull(api.getOsmUserAvatarUrl(42))
        Assert.assertNull(api.getOsmUserAvatarUrl(42))
        Assert.assertEquals(1, server.requestCount)
    }

    @Test
    fun getOsmUserAvatarUrl_cachesNotFound() = runTest {
        enqueueJson("""{"error":"not found"}""", code = 404)
        val api = osmApi()

        Assert.assertNull(api.getOsmUserAvatarUrl(42))
        Assert.assertNull(api.getOsmUserAvatarUrl(42))
        Assert.assertEquals(1, server.requestCount)
    }
}
