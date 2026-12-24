package org.btcmap.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.btcmap.api.PlaceHistoryItem
import org.btcmap.api.addPlaceImage
import org.btcmap.api.deletePlaceImage
import org.btcmap.api.getPlaceHistory
import org.btcmap.api.getOsmUserAvatarUrl
import org.btcmap.api.getPlaceImages
import org.btcmap.api.getPublicUser
import org.btcmap.api.preferredName
import org.btcmap.api.preferredPublicUserName
import org.btcmap.comment.CommentsAdapterItem
import org.btcmap.comment.commentDateFormatter
import org.btcmap.comment.resolveAuthorNames
import org.btcmap.comment.toAdapterItems
import org.btcmap.comment.withAuthorName
import org.btcmap.db.table.place.Place
import org.btcmap.db.table.place.toMarker
import org.btcmap.i18n.getLocalizedName
import org.btcmap.platform.ioDispatcher
import org.btcmap.place.btcmapUrl
import org.btcmap.place.canDeletePlaceImage
import org.btcmap.place.osmEditUrl
import org.btcmap.place.osmUrl
import org.btcmap.saved.SavedItems
import org.btcmap.settings.authorized
import org.btcmap.sync.SyncEvent
import org.btcmap.ui.map.PlacePreviewMap
import org.btcmap.util.rethrowIfCancellation

/** Test tag on the place screen's overflow action menu. */
const val PLACE_MENU_TAG = "place-menu"

/** Test tags on the comments/activity panel below the map. */
const val PLACE_TABS_TAG = "place-tabs"
const val PLACE_COMMENTS_TAB_TAG = "place-comments-tab"
const val PLACE_ACTIVITY_TAB_TAG = "place-activity-tab"
const val PLACE_ACTIVITY_RETRY_TAG = "place-activity-retry"

/** The map's height in the single-column body of a phone-width window. */
private val PLACE_MAP_HEIGHT = 240.dp

/** How tall the map may get in a wider single-column body. */
private val PLACE_MAP_MAX_HEIGHT = 360.dp

/** The map's height at the top of the wide place layout. */
private val PLACE_WIDE_MAP_HEIGHT = 300.dp

/** How far back and how many merged events the place activity tab asks for. */
private const val PLACE_HISTORY_DAYS = 3650
private const val PLACE_HISTORY_LIMIT = 1000

/** The width at which the body splits into a map pane and a details pane. */
private val PLACE_WIDE_LAYOUT_WIDTH = 1024.dp

/** The details pane's width on a wide window: two fifths, within these bounds. */
private val PLACE_DETAILS_MIN_WIDTH = 360.dp
private val PLACE_DETAILS_MAX_WIDTH = 520.dp

/**
 * The standalone place screen route: the shared [PlaceDetails] body under the
 * standard top bar, whose overflow menu carries directions, save, share and the
 * OpenStreetMap links.
 *
 * The place, its comments and its photos come from the local cache and the API,
 * and are re-read when a background sync changes the place table.
 */
@Composable
internal fun PlaceRoute(
    services: AppServices,
    platform: AppPlatform,
    labels: AppLabels,
    route: AppRoute.Place,
    onBack: () -> Unit,
    onNavigate: (AppRoute) -> Unit,
    onShowAuth: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var place by remember { mutableStateOf<Place?>(null) }
    var comments by remember { mutableStateOf(emptyList<CommentsAdapterItem>()) }
    var photos by remember { mutableStateOf(emptyList<PlacePhoto>()) }
    var history by remember { mutableStateOf<List<PlaceHistoryItem>?>(null) }
    var historyUserNames by remember { mutableStateOf<Map<Long, String>>(emptyMap()) }
    var historyOsmAvatarUrls by remember { mutableStateOf<Map<Long, String>>(emptyMap()) }
    var historyFailed by remember { mutableStateOf(false) }
    var historyRetryKey by remember { mutableIntStateOf(0) }
    var bookmarked by remember { mutableStateOf(false) }
    var addingPhoto by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableStateOf(0) }
    var menuOpen by remember { mutableStateOf(false) }

    LaunchedEffect(route.placeId, reloadKey) {
        val loaded = withContext(ioDispatcher) { services.db.place.selectById(route.placeId) }
            ?: return@LaunchedEffect
        place = loaded
        val storedComments = withContext(ioDispatcher) {
            services.db.comment.selectByPlaceId(loaded.id)
        }
        comments = storedComments.toAdapterItems(commentDateFormatter())
        launch {
            storedComments.resolveAuthorNames(
                loadAuthorName = { id -> services.api.getPublicUser(id).preferredName },
            ) { id, name ->
                comments = comments.withAuthorName(
                    authorId = id,
                    name = name,
                    avatarUrl = services.api.commentAuthorAvatarUrl(id),
                )
            }
        }
        photos = loadPhotos(services, loaded.id)
        bookmarked = SavedItems.isPlaceSaved(services.db, loaded.id)
    }

    LaunchedEffect(route.placeId, historyRetryKey) {
        history = null
        historyUserNames = emptyMap()
        historyOsmAvatarUrls = emptyMap()
        historyFailed = false
        try {
            val loadedHistory = services.api.getPlaceHistory(
                placeId = route.placeId.toString(),
                days = PLACE_HISTORY_DAYS,
                limit = PLACE_HISTORY_LIMIT,
            )
            history = loadedHistory
            launch {
                loadedHistory.mapNotNull { it.userId }.resolveAuthorNames(
                    loadAuthorName = { id -> services.api.getPublicUser(id).preferredName },
                ) { id, name ->
                    historyUserNames = historyUserNames + (id to name)
                }
            }
            launch {
                loadedHistory
                    .filter { it.userId == null }
                    .mapNotNull { it.osmUserId }
                    .distinct()
                    .forEach { id ->
                        val avatarUrl = try {
                            services.api.getOsmUserAvatarUrl(id)
                        } catch (t: Throwable) {
                            t.rethrowIfCancellation()
                            null
                        }
                        if (avatarUrl != null) {
                            historyOsmAvatarUrls = historyOsmAvatarUrls + (id to avatarUrl)
                        }
                    }
            }
        } catch (t: Throwable) {
            t.rethrowIfCancellation()
            historyFailed = true
        }
    }

    // A background sync can rewrite the cached place or comments this screen is
    // showing, including a comment published after its invoice was paid.
    LaunchedEffect(route.placeId) {
        services.syncController.events.collect { event ->
            if (event == SyncEvent.PlacesChanged || event == SyncEvent.CommentsChanged) {
                reloadKey++
            }
        }
    }

    val loaded = place ?: return Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxSize(),
    ) {
        CircularProgressIndicator()
    }

    val name = loaded.getLocalizedName()
    val osmUrl = loaded.osmUrl()
    val osmEditUrl = loaded.osmEditUrl()
    val mapStyle = services.rememberMapStyle()

    fun toggleSaved() {
        if (!services.settings.authorized) {
            onShowAuth()
            return
        }
        scope.launch {
            try {
                SavedItems.togglePlace(services.api, services.db, loaded.id, name)
                bookmarked = SavedItems.isPlaceSaved(services.db, loaded.id)
            } catch (t: Throwable) {
                t.rethrowIfCancellation()
                platform.showError(t)
            }
        }
    }

    fun addPhoto() {
        if (!services.settings.authorized) {
            onShowAuth()
            return
        }
        scope.launch {
            addingPhoto = true
            try {
                val picked = platform.pickPhotos()
                picked.firstOrNull()?.let { bytes ->
                    try {
                        services.api.addPlaceImage(loaded.id, bytes)
                    } catch (t: Throwable) {
                        t.rethrowIfCancellation()
                        platform.showError(t)
                    }
                    photos = loadPhotos(services, loaded.id)
                }
            } finally {
                addingPhoto = false
            }
        }
    }

    val shareUrl = loaded.btcmapUrl()
    val directions: () -> Unit = { platform.openDirections(loaded.lat, loaded.lon) }
    val share: () -> Unit = { platform.shareText(shareUrl) }

    ScreenPage(
        title = name,
        onBack = onBack,
        backContentDescription = labels.back,
        actions = {
            IconButton(onClick = directions) {
                MaterialSymbol(
                    glyph = "directions",
                    contentDescription = labels.placeStrings.directions,
                )
            }
            IconButton(onClick = { toggleSaved() }) {
                MaterialSymbol(
                    glyph = if (bookmarked) "bookmark_remove" else "bookmark_add",
                    contentDescription = labels.save,
                )
            }
            IconButton(onClick = share) {
                MaterialSymbol(
                    glyph = "share",
                    contentDescription = labels.placeStrings.share,
                )
            }
            Box {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.testTag(PLACE_MENU_TAG),
                ) {
                    MaterialSymbol(
                        glyph = "more_vert",
                        contentDescription = labels.moreActions,
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(labels.placeStrings.viewOnBtcmap) },
                        onClick = {
                            menuOpen = false
                            platform.openOnBtcmap(shareUrl)
                        },
                    )
                    if (osmUrl != null) {
                        DropdownMenuItem(
                            text = { Text(labels.placeStrings.viewOnOsm) },
                            onClick = {
                                menuOpen = false
                                platform.openUrl(osmUrl)
                            },
                        )
                    }
                    if (osmEditUrl != null) {
                        DropdownMenuItem(
                            text = { Text(labels.placeStrings.editOnOsm) },
                            onClick = {
                                menuOpen = false
                                platform.openUrl(osmEditUrl)
                            },
                        )
                    }
                }
            }
        },
        overflowActions = { dismiss ->
            DropdownMenuItem(
                text = { Text(labels.placeStrings.directions) },
                onClick = {
                    dismiss()
                    directions()
                },
            )
            DropdownMenuItem(
                text = { Text(labels.save) },
                onClick = {
                    dismiss()
                    toggleSaved()
                },
            )
            DropdownMenuItem(
                text = { Text(labels.placeStrings.share) },
                onClick = {
                    dismiss()
                    share()
                },
            )
            DropdownMenuItem(
                text = { Text(labels.placeStrings.viewOnBtcmap) },
                onClick = {
                    dismiss()
                    platform.openOnBtcmap(shareUrl)
                },
            )
            if (osmUrl != null) {
                DropdownMenuItem(
                    text = { Text(labels.placeStrings.viewOnOsm) },
                    onClick = {
                        dismiss()
                        platform.openUrl(osmUrl)
                    },
                )
            }
            if (osmEditUrl != null) {
                DropdownMenuItem(
                    text = { Text(labels.placeStrings.editOnOsm) },
                    onClick = {
                        dismiss()
                        platform.openUrl(osmEditUrl)
                    },
                )
            }
        },
        overflowContentDescription = labels.moreActions,
    ) {
        val previewMap: @Composable (Modifier) -> Unit = { mapModifier ->
            Box(
                modifier = mapModifier.clickable { platform.openPlace(loaded.id) },
            ) {
                PlacePreviewMap(
                    lat = loaded.lat,
                    lon = loaded.lon,
                    marker = loaded.toMarker(),
                    styleUrl = mapStyle.url,
                    styleJson = mapStyle.json,
                    palette = markerPalette(services.settings),
                    usingOpenFreeMap = services.usingOpenFreeMap,
                    iconFont = services.iconFont,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        val details: @Composable (Modifier, Boolean) -> Unit = { detailsModifier, scrollable ->
            PlaceDetails(
                place = loaded,
                comments = comments,
                photos = photos,
                bookmarked = bookmarked,
                strings = labels.placeStrings,
                onAction = { action ->
                    when (action) {
                        PlaceAction.Directions -> platform.openDirections(loaded.lat, loaded.lon)

                        PlaceAction.Verify -> {
                            if (services.settings.authorized) {
                                onNavigate(AppRoute.Report(loaded.id, name, "verified"))
                            } else {
                                onShowAuth()
                            }
                        }

                        PlaceAction.Report -> {
                            if (services.settings.authorized) {
                                onNavigate(AppRoute.Report(loaded.id, name, null))
                            } else {
                                onShowAuth()
                            }
                        }

                        PlaceAction.Boost -> onNavigate(AppRoute.Boost(loaded.id, name))
                        PlaceAction.AddComment -> onNavigate(AppRoute.AddComment(loaded.id, name))
                        PlaceAction.AddPhoto -> addPhoto()
                        PlaceAction.ToggleBookmark -> toggleSaved()
                        PlaceAction.Phone -> platform.openDialer(loaded.phone)
                        PlaceAction.Website -> loaded.website?.let { platform.openUrl(it.toString()) }
                        PlaceAction.Email -> platform.openEmail(loaded.email)
                        PlaceAction.Telegram -> loaded.telegram?.let { platform.openUrl(it.toString()) }
                        PlaceAction.Line -> loaded.line?.let { platform.openUrl(it.toString()) }
                        PlaceAction.Twitter -> loaded.twitter?.let { platform.openUrl(it.toString()) }
                        PlaceAction.Facebook -> loaded.facebook?.let { platform.openUrl(it.toString()) }
                        PlaceAction.Instagram -> loaded.instagram?.let { platform.openUrl(it.toString()) }
                        else -> {}
                    }
                },
                onDeletePhoto = { photo ->
                    scope.launch {
                        try {
                            services.api.deletePlaceImage(photo.placeId, photo.imageId)
                        } catch (t: Throwable) {
                            t.rethrowIfCancellation()
                            platform.showError(t)
                        }
                        photos = loadPhotos(services, loaded.id)
                    }
                },
                showHeader = false,
                showComments = false,
                addingPhoto = addingPhoto,
                scrollable = scrollable,
                modifier = detailsModifier,
            )
        }
        val tabsPanel: @Composable (Modifier, Boolean) -> Unit = { panelModifier, scrollable ->
            PlaceTabsPanel(
                comments = comments,
                history = history,
                historyUserNames = historyUserNames,
                historyOsmAvatarUrls = historyOsmAvatarUrls,
                historyFailed = historyFailed,
                onRetryHistory = { historyRetryKey++ },
                strings = labels.placeStrings,
                onOpenUrl = platform::openUrl,
                userAvatarUrl = { id -> services.api.commentAuthorAvatarUrl(id) },
                scrollable = scrollable,
                modifier = panelModifier,
            )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val availableWidth = maxWidth
            if (availableWidth >= PLACE_WIDE_LAYOUT_WIDTH) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        previewMap(
                            Modifier
                                .fillMaxWidth()
                                .height(PLACE_WIDE_MAP_HEIGHT),
                        )
                        tabsPanel(
                            Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            true,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(
                                (availableWidth * 0.4f)
                                    .coerceIn(PLACE_DETAILS_MIN_WIDTH, PLACE_DETAILS_MAX_WIDTH),
                            )
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        details(
                            Modifier
                                .fillMaxHeight()
                                .padding(horizontal = 16.dp),
                            true,
                        )
                    }
                }
            } else {
                val compact = maxWidth < CONTENT_MAX_WIDTH
                val mapHeight = if (compact) {
                    PLACE_MAP_HEIGHT
                } else {
                    (maxWidth / 2).coerceAtMost(PLACE_MAP_MAX_HEIGHT)
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    previewMap(Modifier.fillMaxWidth().height(mapHeight))
                    details(
                        Modifier
                            .widthIn(max = CONTENT_MAX_WIDTH)
                            .fillMaxWidth(),
                        false,
                    )
                    tabsPanel(
                        Modifier
                            .widthIn(max = CONTENT_MAX_WIDTH)
                            .fillMaxWidth(),
                        false,
                    )
                }
            }
        }
    }
}

/**
 * The panel under the map: the place's comments and its merged activity history
 * (OSM edits, comments and boosts) as two tabs.
 */
@Composable
fun PlaceTabsPanel(
    comments: List<CommentsAdapterItem>,
    history: List<PlaceHistoryItem>?,
    historyFailed: Boolean,
    onRetryHistory: () -> Unit,
    strings: PlaceSheetStrings,
    onOpenUrl: (String) -> Unit,
    scrollable: Boolean,
    historyUserNames: Map<Long, String> = emptyMap(),
    historyOsmAvatarUrls: Map<Long, String> = emptyMap(),
    userAvatarUrl: (Long) -> String? = { null },
    modifier: Modifier = Modifier,
) {
    var tab by remember { mutableStateOf(0) }

    Column(
        modifier = modifier.testTag(PLACE_TABS_TAG),
    ) {
        PrimaryTabRow(
            selectedTabIndex = tab,
            containerColor = Color.Transparent,
        ) {
            Tab(
                selected = tab == 0,
                onClick = { tab = 0 },
                text = { Text(strings.commentsTitle(comments.size.toLong())) },
                modifier = Modifier.testTag(PLACE_COMMENTS_TAB_TAG),
            )
            Tab(
                selected = tab == 1,
                onClick = { tab = 1 },
                text = {
                    Text(
                        history?.let { strings.activityTitle(it.size.toLong()) }
                            ?: strings.activityTab,
                    )
                },
                modifier = Modifier.testTag(PLACE_ACTIVITY_TAB_TAG),
            )
        }

        val contentModifier = if (scrollable) {
            Modifier.fillMaxWidth().weight(1f)
        } else {
            Modifier.fillMaxWidth()
        }
        if (tab == 0) {
            CommentsTabContent(
                comments = comments,
                strings = strings,
                lazy = scrollable,
                modifier = contentModifier,
            )
        } else {
            ActivityTabContent(
                history = history,
                historyUserNames = historyUserNames,
                historyOsmAvatarUrls = historyOsmAvatarUrls,
                failed = historyFailed,
                onRetry = onRetryHistory,
                strings = strings,
                onOpenUrl = onOpenUrl,
                userAvatarUrl = userAvatarUrl,
                lazy = scrollable,
                modifier = contentModifier,
            )
        }
    }
}

@Composable
private fun CommentsTabContent(
    comments: List<CommentsAdapterItem>,
    strings: PlaceSheetStrings,
    lazy: Boolean,
    modifier: Modifier = Modifier,
) {
    if (comments.isEmpty()) {
        EmptyTabMessage(text = strings.commentsEmpty, modifier = modifier)
        return
    }
    if (lazy) {
        LazyColumn(
            modifier = modifier,
            contentPadding = PaddingValues(top = 8.dp),
        ) {
            items(comments, key = { it.id }) { item ->
                CommentRow(item = item)
            }
        }
    } else {
        Column(modifier = modifier.padding(top = 8.dp)) {
            comments.forEach { item ->
                CommentRow(item = item)
            }
        }
    }
}

@Composable
private fun ActivityTabContent(
    history: List<PlaceHistoryItem>?,
    historyUserNames: Map<Long, String>,
    historyOsmAvatarUrls: Map<Long, String>,
    failed: Boolean,
    onRetry: () -> Unit,
    strings: PlaceSheetStrings,
    onOpenUrl: (String) -> Unit,
    userAvatarUrl: (Long) -> String?,
    lazy: Boolean,
    modifier: Modifier = Modifier,
) {
    when {
        failed -> Box(
            modifier = modifier.fillMaxWidth().padding(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = strings.activityError,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .clickable(onClick = onRetry)
                    .testTag(PLACE_ACTIVITY_RETRY_TAG),
            )
        }

        history == null -> Box(
            modifier = modifier.fillMaxWidth().padding(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }

        history.isEmpty() -> EmptyTabMessage(text = strings.activityEmpty, modifier = modifier)

        lazy -> LazyColumn(
            modifier = modifier,
            contentPadding = PaddingValues(top = 8.dp),
        ) {
            val firstOsmEvent = history.lastOrNull { it.type == PlaceHistoryItem.TYPE_OSM }
            items(history) { item ->
                PlaceHistoryRow(
                    item = item,
                    isFirstOsmEvent = item == firstOsmEvent,
                    strings = strings,
                    historyUserNames = historyUserNames,
                    historyOsmAvatarUrls = historyOsmAvatarUrls,
                    userAvatarUrl = userAvatarUrl,
                    onOpenUrl = onOpenUrl,
                )
            }
        }

        else -> Column(modifier = modifier.padding(top = 8.dp)) {
            val firstOsmEvent = history.lastOrNull { it.type == PlaceHistoryItem.TYPE_OSM }
            history.forEach { item ->
                PlaceHistoryRow(
                    item = item,
                    isFirstOsmEvent = item == firstOsmEvent,
                    strings = strings,
                    historyUserNames = historyUserNames,
                    historyOsmAvatarUrls = historyOsmAvatarUrls,
                    userAvatarUrl = userAvatarUrl,
                    onOpenUrl = onOpenUrl,
                )
            }
        }
    }
}

@Composable
private fun EmptyTabMessage(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth().padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun PlaceHistoryRow(
    item: PlaceHistoryItem,
    isFirstOsmEvent: Boolean,
    strings: PlaceSheetStrings,
    historyUserNames: Map<Long, String>,
    historyOsmAvatarUrls: Map<Long, String>,
    userAvatarUrl: (Long) -> String?,
    onOpenUrl: (String) -> Unit,
) {
    val text = item.activityTabText(strings, isFirstOsmEvent)
    val url = item.osmUrl.takeIf { item.type == PlaceHistoryItem.TYPE_OSM }
    val userId = item.userId
    val osmUserName = item.osmUserName
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (url != null) Modifier.clickable { onOpenUrl(url) } else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        when {
            userId != null -> UserAvatar(
                name = historyUserNames[userId] ?: osmUserName.orEmpty(),
                imageUrl = userAvatarUrl(userId),
                textStyle = MaterialTheme.typography.titleSmall,
                size = 40.dp,
            )

            item.type == PlaceHistoryItem.TYPE_OSM && !osmUserName.isNullOrBlank() -> UserAvatar(
                name = osmUserName,
                imageUrl = item.osmUserId?.let { historyOsmAvatarUrls[it] },
                textStyle = MaterialTheme.typography.titleSmall,
                size = 40.dp,
            )

            else -> AnonymousAvatar()
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = strings.activityTime(item.date),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Loads a place's photos, leaving the strip empty when the fetch fails. */
private suspend fun loadPhotos(services: AppServices, placeId: Long): List<PlacePhoto> = try {
    withContext(ioDispatcher) {
        val user = services.db.user.select()
        services.api.getPlaceImages(placeId).map {
            services.api.toPlacePhoto(
                it,
                canDelete = user?.canDeletePlaceImage(it) ?: false,
                authorName = services.api.preferredPublicUserName(it.createdBy, it.authorName),
            )
        }
    }
} catch (t: Throwable) {
    t.rethrowIfCancellation()
    emptyList()
}
