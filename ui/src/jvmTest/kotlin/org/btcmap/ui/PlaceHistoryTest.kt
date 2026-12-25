package org.btcmap.ui

import androidx.compose.material3.Text
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import org.btcmap.api.PlaceHistoryItem

class PlaceHistoryTest {
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun resolvesAuthorNamesAndOsmAvatars() {
        val registered = PlaceHistoryItem(
            type = PlaceHistoryItem.TYPE_COMMENT,
            placeId = 1L,
            placeName = "Bistro",
            osmType = null,
            osmId = null,
            version = null,
            changesetId = null,
            userId = 7L,
            osmUserId = 99L,
            osmUserName = "alice_osm",
            osmUrl = null,
            summary = null,
            changes = emptyList(),
            commentId = 1L,
            comment = "hello",
            anonymous = false,
            durationDays = null,
            date = "2026-06-23T09:27:57Z",
        )
        val osmEdit = PlaceHistoryItem(
            type = PlaceHistoryItem.TYPE_OSM,
            placeId = 1L,
            placeName = "Bistro",
            osmType = "node",
            osmId = 1L,
            version = 1L,
            changesetId = null,
            userId = null,
            osmUserId = 42L,
            osmUserName = "Comino",
            osmUrl = "https://www.openstreetmap.org/node/1",
            summary = "Comino added Bistro",
            changes = emptyList(),
            commentId = null,
            comment = null,
            anonymous = null,
            durationDays = null,
            date = "2026-06-23T09:27:57Z",
        )

        runComposeUiTest {
            setContent {
                val state = rememberPlaceHistory(
                    placeId = 1L,
                    loadHistory = { listOf(registered, osmEdit) },
                    loadAuthorName = { id -> if (id == 7L) "alice" else null },
                    loadOsmAvatar = { id -> "https://example.invalid/$id.png" },
                )
                Text(
                    listOf(
                        state.userNames[7L].orEmpty(),
                        state.osmAvatarUrls[42L].orEmpty(),
                        state.osmAvatarUrls[99L].orEmpty(),
                    ).joinToString("|"),
                )
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText(
                    "alice|https://example.invalid/42.png|https://example.invalid/99.png",
                ).fetchSemanticsNodes().isNotEmpty()
            }
        }
    }
}
