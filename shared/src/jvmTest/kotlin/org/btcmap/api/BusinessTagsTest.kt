package org.btcmap.api

import kotlinx.coroutines.test.runTest
import org.junit.Assert
import org.junit.Test

class BusinessTagsTest : ApiTestBase() {
    @Test
    fun loadsOnlyPublicTagFieldsAndNormalizesMultipleValues() = runTest {
        enqueueJson(
            """[
                {"id": 7, "osm:amenity": "Restaurant; cafe", "osm:cuisine": "Italian; pizza; "},
                {"id": 8, "osm:shop": "bakery"},
                {"id": 9}
            ]""",
        )
        val api = Api(httpClient(), { baseUrl() }, token = { "test-token" })
        val result = api.getBusinessTags()
        val request = takeRequest()
        Assert.assertEquals("/v4/places", request.url.encodedPath)
        Assert.assertNull(request.headers["Authorization"])
        Assert.assertEquals(setOf("fields"), request.url.queryParameterNames)
        Assert.assertTrue(request.url.queryParameter("fields")!!.split(',').all { it.startsWith("osm:") })
        Assert.assertEquals(setOf(7L, 8L), result.keys)
        Assert.assertEquals(listOf("amenity=restaurant", "amenity=cafe"), result[7L]?.types)
        Assert.assertEquals(listOf("italian", "pizza"), result[7L]?.cuisines)
        Assert.assertEquals(listOf("shop=bakery"), result[8L]?.types)
    }
}
