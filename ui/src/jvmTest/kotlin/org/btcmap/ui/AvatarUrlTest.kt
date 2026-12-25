package org.btcmap.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AvatarUrlTest {
    private val api = testApi()

    @Test
    fun avatarThumbnailUrl_isStableAcrossCalls() {
        val first = api.avatarThumbnailUrl(42)

        assertEquals(first, api.avatarThumbnailUrl(42))
        assertFalse(first.contains("&v="))
        assertTrue(first.endsWith("/v4/users/42/avatar?w=120&h=120"))
    }

    @Test
    fun avatarCacheUrls_coverBothDisplaySizes() {
        assertEquals(
            listOf(
                "https://api.example/v4/users/42/avatar?w=320&h=320",
                "https://api.example/v4/users/42/avatar?w=120&h=120",
            ),
            api.avatarCacheUrls(42),
        )
    }
}
