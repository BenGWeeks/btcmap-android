package org.btcmap.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.btcmap.api.AreaActivityItem
import org.btcmap.api.GetEventsItem
import org.btcmap.api.getOsmUserAvatarUrl
import org.btcmap.api.getPublicUser
import org.btcmap.api.preferredName
import org.btcmap.api.PublicUser
import org.btcmap.area.AreaIssues
import org.btcmap.area.AreaSections
import org.btcmap.area.shouldShowWebsite
import org.btcmap.area.websiteDisplayText
import org.btcmap.comment.resolveAuthorNames
import org.btcmap.db.table.area.Area
import org.btcmap.db.table.place.Place
import org.btcmap.i18n.getLocalizedDescription
import org.btcmap.i18n.getLocalizedName
import org.btcmap.offline.OfflineAreaState
import org.btcmap.offline.OfflineBounds
import org.btcmap.platform.ioDispatcher
import org.btcmap.saved.SavedItems
import org.btcmap.util.rethrowIfCancellation
import org.btcmap.settings.authorized
import org.btcmap.settings.mapStyle
import org.btcmap.ui.map.AreaPreviewMap

/**
 * The area route: the shared [AreaScreen] body under the standard top bar, with
 * the save and offline-download actions.
 *
 * The area and its sections are read from the local cache, so the screen works
 * offline; the offline pack state comes from the app-scoped `OfflinePacks`. The
 * header image is drawn by [AreaScreen] itself, so the Android collapsing
 * toolbar is not reproduced.
 */
@Composable
internal fun AreaRoute(
    services: AppServices,
    platform: AppPlatform,
    labels: AppLabels,
    route: AppRoute.Area,
    onBack: () -> Unit,
    onOpenEvent: (GetEventsItem) -> Unit,
    onShowAuth: () -> Unit,
    onEditArea: (Long) -> Unit,
    onClaimArea: () -> Unit,
    onOpenIssues: () -> Unit,
    authReload: Int = 0,
) {
    val scope = rememberCoroutineScope()
    var area by remember { mutableStateOf<Area?>(null) }
    var missing by remember { mutableStateOf(false) }
    var boostedMerchants by remember { mutableStateOf(emptyList<Place>()) }
    var events by remember { mutableStateOf(emptyList<GetEventsItem>()) }
    var issues by remember { mutableStateOf<AreaIssues?>(null) }
    var maintainers by remember { mutableStateOf<List<PublicUser>?>(null) }
    var maintainerAvatarUrls by remember { mutableStateOf(emptyMap<Long, String>()) }
    var activity by remember { mutableStateOf(emptyList<AreaActivityItem>()) }
    var activityUserNames by remember { mutableStateOf(emptyMap<Long, String>()) }
    var activityOsmAvatarUrls by remember { mutableStateOf(emptyMap<Long, String>()) }
    var saved by remember { mutableStateOf(false) }
    var packed by remember { mutableStateOf<OfflineAreaState?>(null) }
    var showOfflineDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val canEdit = rememberCanManageArea(services.db, route.areaId, authReload)

    LaunchedEffect(route.areaId) {
        val loaded = withContext(ioDispatcher) { services.db.area.selectById(route.areaId) }
        if (loaded == null) {
            missing = true
            return@LaunchedEffect
        }
        area = loaded
        saved = SavedItems.isAreaSaved(services.db, loaded.id)
        boostedMerchants = loadSection { AreaSections.boostedMerchants(services.db, loaded) }
            ?: emptyList()
        events = loadSection { AreaSections.events(services.db, loaded) } ?: emptyList()
        issues = loadSection {
            AreaSections.placeIssues(services.api, services.db, loaded.id, limit = 1L)
        }
        val loadedMaintainers = loadSection { AreaSections.maintainers(services.api, loaded.id) }
        maintainers = loadedMaintainers
        maintainerAvatarUrls = loadedMaintainers.orEmpty().associate { maintainer ->
            maintainer.id to services.api.avatarThumbnailUrl(maintainer.id)
        }
        activityUserNames = emptyMap()
        activityOsmAvatarUrls = emptyMap()
        val loadedActivity = loadSection { AreaSections.activity(services.api, loaded.id) }
            ?: emptyList()
        activity = loadedActivity
        launch {
            resolveActivityParticipants(
                userIds = loadedActivity.mapNotNull { it.userId },
                osmUserIds = loadedActivity.mapNotNull { it.osmUserId },
                loadAuthorName = { id -> services.api.getPublicUser(id).preferredName },
                loadOsmAvatar = { id -> services.api.getOsmUserAvatarUrl(id) },
                onUserName = { id, name ->
                    activityUserNames = activityUserNames + (id to name)
                },
                onOsmAvatarUrl = { id, url ->
                    activityOsmAvatarUrls = activityOsmAvatarUrls + (id to url)
                },
            )
        }
    }

    LaunchedEffect(route.areaId) {
        services.offlinePacks.states.collect { states -> packed = states[route.areaId] }
    }

    if (missing) {
        // The screen is only opened from a synced area row, so a miss means the
        // row is gone; report it and leave.
        AlertDialog(
            onDismissRequest = onBack,
            title = { Text(labels.errorTitle) },
            text = { Text(labels.errorMessage) },
            confirmButton = {
                TextButton(onClick = onBack) { Text(labels.ok) }
            },
        )
        return
    }

    val loaded = area ?: return Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxSize(),
    ) {
        CircularProgressIndicator()
    }

    val name = loaded.getLocalizedName()
    val bounds = loaded.offlineBounds()
    // Resolved from the current setting, so a pack downloaded after the user
    // changes the map style uses that style's hosted URL, and a pack from an
    // earlier style is reported as a mismatch.
    val offlineStyleUrl = services.offlineStyleUrlFor(services.settings.mapStyle)
    val showWebsite = shouldShowWebsite(loaded.type, loaded.websiteUrl)
    val mapStyle = services.rememberMapStyle()
    val mapPreview: (@Composable (Modifier) -> Unit)? = if (bounds != null) {
        { mapModifier ->
            AreaPreviewMap(
                area = loaded,
                styleUrl = mapStyle.url,
                styleJson = mapStyle.json,
                borderColor = markerPalette(services.settings).markerBackground,
                modifier = mapModifier,
                showPolygon = false,
            )
        }
    } else {
        null
    }

    ScreenPage(
        title = name,
        onBack = onBack,
        backContentDescription = labels.back,
        actions = {
            AreaEditAction(
                contentDescription = labels.editArea,
                onEdit = if (canEdit) {
                    { onEditArea(loaded.id) }
                } else {
                    null
                },
            )

            IconButton(
                onClick = {
                    if (!services.settings.authorized) {
                        onShowAuth()
                    } else {
                        scope.launch {
                            try {
                                SavedItems.toggleArea(services.api, services.db, loaded.id, name)
                                saved = SavedItems.isAreaSaved(services.db, loaded.id)
                            } catch (t: Throwable) {
                                // A stale session (no cached user) or a failed
                                // request must not escape this coroutine and
                                // crash the app.
                                t.rethrowIfCancellation()
                                platform.showError(t)
                            }
                        }
                    }
                },
            ) {
                MaterialSymbol(
                    glyph = if (saved) "bookmark" else "bookmark_border",
                    contentDescription = labels.save,
                    tint = if (saved) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                )
            }

            if (bounds != null) {
                IconButton(
                    onClick = { showOfflineDialog = true },
                    enabled = packed !is OfflineAreaState.Downloading,
                ) {
                    MaterialSymbol(glyph = "download", contentDescription = labels.area.offlineMap)
                }
            }
        },
    ) {
        AreaScreen(
            areaName = name,
            description = loaded.getLocalizedDescription(),
            websiteText = if (showWebsite) websiteDisplayText(loaded.websiteUrl) else null,
            onOpenWebsite = if (showWebsite && loaded.websiteUrl.isNotBlank()) {
                { platform.openUrl(loaded.websiteUrl) }
            } else {
                null
            },
            boostedMerchants = boostedMerchants,
            events = events,
            activity = activity,
            onOpenActivity = { item -> platform.openUrl(item.osmUrl) },
            activityUserNames = activityUserNames,
            userAvatarUrl = { id -> services.api.commentAuthorAvatarUrl(id) },
            activityOsmAvatarUrls = activityOsmAvatarUrls,
            issues = issues,
            offlineState = packed ?: OfflineAreaState.None,
            offlineStyleMatches = { downloaded ->
                services.offlineStyleMatches(offlineStyleUrl, downloaded)
            },
            strings = labels.area,
            onOpenPlace = platform::openPlace,
            onOpenEvent = onOpenEvent,
            onOpenIssues = onOpenIssues,
            onDownload = { showOfflineDialog = true },
            onDelete = { showDeleteConfirm = true },
            maintainers = maintainers,
            maintainerAvatarUrls = maintainerAvatarUrls,
            verifiedAt = loaded.verifiedAt,
            onClaimArea = onClaimArea,
            iconUrl = loaded.icon ?: loaded.iconWide,
            offlineDialog = if (showOfflineDialog && bounds != null) {
                AreaOfflineDialog(
                    areaName = name,
                    styleName = labels.offlineStyleName,
                    bounds = bounds,
                )
            } else {
                null
            },
            onDismissOfflineDialog = { showOfflineDialog = false },
            onConfirmOfflineDownload = { maxZoom ->
                showOfflineDialog = false
                bounds?.let { region ->
                    services.offlinePacks.download(
                        areaId = loaded.id,
                        areaName = name,
                        bounds = region,
                        styleUrl = offlineStyleUrl,
                        maxZoom = maxZoom,
                    )
                }
            },
            boostedMarkerColor = markerPalette(services.settings).boostedMarkerBackground,
            map = mapPreview,
            modifier = Modifier.verticalScroll(rememberScrollState()),
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(labels.offlineDeleteTitle) },
            text = { Text(labels.offlineDeleteMessage) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        services.offlinePacks.delete(loaded.id)
                    },
                ) {
                    Text(labels.area.offlineDelete)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(labels.area.cancel)
                }
            },
        )
    }
}

/**
 * The area's bounding box as [OfflineBounds], or null when any side is missing:
 * an area without a bbox has no offline region to download.
 */
fun Area.offlineBounds(): OfflineBounds? {
    val west = bboxWest ?: return null
    val south = bboxSouth ?: return null
    val east = bboxEast ?: return null
    val north = bboxNorth ?: return null
    return OfflineBounds(west = west, south = south, east = east, north = north)
}
