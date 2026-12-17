package org.btcmap.api

import kotlinx.coroutines.test.runTest
import org.junit.Assert
import org.junit.Test

class UserAvatarApiTest : ApiTestBase() {
    private val avatarJson = """
        {
            "user_id": 124,
            "width": 512,
            "height": 256,
            "size_bytes": 48213,
            "created_at": "2026-12-17T10:00:00.000Z"
        }
    """.trimIndent()

    @Test
    fun userAvatarUrl_buildsPublicUrlWithOptionalDimensions() {
        val api = api()

        Assert.assertEquals(
            "http://localhost:${server.port}/v4/users/124/avatar",
            api.userAvatarUrl(userId = 124),
        )
        Assert.assertEquals(
            "http://localhost:${server.port}/v4/users/124/avatar?w=120&h=80",
            api.userAvatarUrl(userId = 124, width = 120, height = 80),
        )
    }

    @Test
    fun setMyAvatar_putsBase64AndParsesMetadata() = runTest {
        enqueueJson(avatarJson)

        val avatar = api().setMyAvatar(photo = byteArrayOf(1, 2, 3))

        val request = takeRequest()
        Assert.assertEquals("PUT", request.method)
        Assert.assertEquals("/v4/users/me/avatar", request.url.encodedPath)
        Assert.assertEquals("""{"data_base64":"AQID"}""", request.jsonBody())
        Assert.assertEquals(124L, avatar.userId)
        Assert.assertEquals(512, avatar.width)
        Assert.assertEquals(256, avatar.height)
        Assert.assertEquals(48213L, avatar.sizeBytes)
        Assert.assertEquals("2026-12-17T10:00:00.000Z", avatar.createdAt)
    }

    @Test
    fun deleteMyAvatar_deletesAndParsesMetadata() = runTest {
        enqueueJson(avatarJson)

        val avatar = api().deleteMyAvatar()

        val request = takeRequest()
        Assert.assertEquals("DELETE", request.method)
        Assert.assertEquals("/v4/users/me/avatar", request.url.encodedPath)
        Assert.assertEquals(124L, avatar.userId)
        Assert.assertEquals(512, avatar.width)
    }
}
