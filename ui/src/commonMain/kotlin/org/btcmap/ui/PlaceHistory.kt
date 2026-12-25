package org.btcmap.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.btcmap.api.PlaceHistoryItem
import org.btcmap.comment.resolveAuthorNames
import org.btcmap.util.rethrowIfCancellation

/**
 * A place's merged activity history plus the public names and OSM avatar URLs
 * resolved for its participants, as shown by [PlaceTabsPanel].
 */
data class PlaceHistoryUiState(
    val history: List<PlaceHistoryItem>? = null,
    val userNames: Map<Long, String> = emptyMap(),
    val osmAvatarUrls: Map<Long, String> = emptyMap(),
    val failed: Boolean = false,
)

/**
 * Loads the place's activity history and resolves its participants' details,
 * filling names and OSM avatars in as they arrive. The same state feeds the
 * map sheet, the shared place screen and the desktop place screen so their
 * activity tabs stay consistent.
 *
 * [loadHistory], [loadAuthorName] and [loadOsmAvatar] are read when the load
 * starts; bumping [retryKey] retries it. A null [loadHistory] renders an empty
 * history.
 */
@Composable
fun rememberPlaceHistory(
    placeId: Long?,
    loadHistory: (suspend (Long) -> List<PlaceHistoryItem>)?,
    loadAuthorName: (suspend (Long) -> String?)?,
    loadOsmAvatar: (suspend (Long) -> String?)?,
    retryKey: Int = 0,
): PlaceHistoryUiState {
    var state by remember(placeId) { mutableStateOf(PlaceHistoryUiState()) }

    LaunchedEffect(placeId, retryKey) {
        state = PlaceHistoryUiState()
        if (placeId == null) return@LaunchedEffect
        if (loadHistory == null) {
            state = PlaceHistoryUiState(history = emptyList())
            return@LaunchedEffect
        }
        try {
            val loaded = loadHistory(placeId)
            state = state.copy(history = loaded)
            launch {
                resolveActivityParticipants(
                    userIds = loaded.mapNotNull { it.userId },
                    osmUserIds = loaded.mapNotNull { it.osmUserId },
                    loadAuthorName = loadAuthorName,
                    loadOsmAvatar = loadOsmAvatar,
                    onUserName = { id, name ->
                        state = state.copy(userNames = state.userNames + (id to name))
                    },
                    onOsmAvatarUrl = { id, url ->
                        state = state.copy(osmAvatarUrls = state.osmAvatarUrls + (id to url))
                    },
                )
            }
        } catch (t: Throwable) {
            t.rethrowIfCancellation()
            state = state.copy(failed = true)
        }
    }

    return state
}

/**
 * Resolves public names for linked BTC Map accounts and OpenStreetMap avatar
 * URLs for editors in an activity list, reporting each result as it arrives.
 * OSM avatars are resolved for every editor, including linked accounts, so
 * they can serve as a fallback when the BTC Map avatar is missing. Lookups run
 * concurrently; failures are ignored and cancellation propagates.
 */
suspend fun resolveActivityParticipants(
    userIds: Collection<Long>,
    osmUserIds: Collection<Long>,
    loadAuthorName: (suspend (Long) -> String?)?,
    loadOsmAvatar: (suspend (Long) -> String?)?,
    onUserName: suspend (id: Long, name: String) -> Unit,
    onOsmAvatarUrl: suspend (id: Long, url: String) -> Unit,
): Unit = coroutineScope {
    if (loadAuthorName != null) {
        launch {
            userIds.resolveAuthorNames(loadAuthorName, onUserName)
        }
    }
    if (loadOsmAvatar != null) {
        launch {
            osmUserIds.distinct().forEach { id ->
                val avatarUrl = try {
                    loadOsmAvatar(id)
                } catch (t: Throwable) {
                    t.rethrowIfCancellation()
                    null
                }
                if (avatarUrl != null) {
                    onOsmAvatarUrl(id, avatarUrl)
                }
            }
        }
    }
}
