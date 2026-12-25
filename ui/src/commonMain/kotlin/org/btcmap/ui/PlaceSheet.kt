package org.btcmap.ui

import kotlinx.coroutines.delay
import kotlinx.datetime.minus
import kotlinx.datetime.TimeZone
import kotlinx.datetime.DateTimePeriod
import kotlin.time.Clock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.btcmap.api.PlaceHistoryItem
import org.btcmap.comment.CommentsAdapterItem
import org.btcmap.db.table.place.Place
import org.btcmap.i18n.getLocalizedName
import org.btcmap.openinghours.toOpeningHours
import org.btcmap.place.osmEditUrl
import org.btcmap.place.osmUrl
import org.btcmap.platform.currentLanguage
import kotlin.time.Instant
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.todayIn

/** Test tags for the place body's action buttons. */
const val PLACE_VERIFY_TAG = "place-verify"
const val PLACE_REPORT_TAG = "place-report"
const val PLACE_BOOST_TAG = "place-boost"
const val PLACE_ADD_COMMENT_TAG = "place-add-comment"
const val PLACE_ADD_PHOTO_TAG = "place-add-photo"

/** The place sheet header's expand, directions, save and share actions. */
const val PLACE_FULL_SCREEN_TAG = "place-full-screen"
const val PLACE_DIRECTIONS_TAG = "place-directions"
const val PLACE_WATCH_TAG = "place-watch"
const val PLACE_SHARE_TAG = "place-share"

/** The place sheet header's overflow action. */
const val PLACE_OVERFLOW_TAG = "place-overflow"

/** The transient share confirmation shown under the place sheet's header. */
const val PLACE_SHARE_CONFIRMATION_TAG = "place-share-confirmation"

/** Test tag prefix for a photo thumbnail in the strip; the suffix is its index. */
const val PLACE_PHOTO_TAG_PREFIX = "place-photo-"

/** Test tag on the former placeholder tile; the add tile now stands alone when there are no photos. */
const val PLACE_PHOTO_PLACEHOLDER_TAG = "place-photo-placeholder"

/** Test tag on the sheet's preview map, shown while the sheet is expanded. */
const val PLACE_SHEET_MAP_TAG = "place-sheet-map"

private val PLACE_SHEET_MAP_HEIGHT = 160.dp

/**
 * The place details shown when a marker is selected, the map's place sheet: the
 * name, the verification state, the contact details and the main actions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaceSheet(
    place: Place,
    comments: List<CommentsAdapterItem>,
    photos: List<PlacePhoto>,
    bookmarked: Boolean,
    strings: PlaceSheetStrings,
    onAction: (PlaceAction) -> Unit,
    onDismiss: () -> Unit,
    onDeletePhoto: ((PlacePhoto) -> Unit)? = null,
    previewMap: (@Composable () -> Unit)? = null,
    onOpenFullScreen: (() -> Unit)? = null,
    addingPhoto: Boolean = false,
    /**
     * A transient confirmation shown under the header after the share action
     * fires (see [PlaceDetails]). Null shows nothing, as on Android, where share
     * opens the chooser.
     */
    shareConfirmation: String? = null,
    history: List<PlaceHistoryItem>? = null,
    historyUserNames: Map<Long, String> = emptyMap(),
    historyOsmAvatarUrls: Map<Long, String> = emptyMap(),
    historyFailed: Boolean = false,
    onRetryHistory: () -> Unit = {},
    onOpenUrl: (String) -> Unit = {},
    userAvatarUrl: (Long) -> String? = { null },
) {
    // Open at the half-expanded height so the map stays visible behind it; the
    // user can drag it up to full screen. The body fills the sheet's height so
    // the expanded anchor is the full screen rather than the content height,
    // which otherwise made the sheet stop a few percent higher when dragged.
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    // Track the settled anchors so the map's height follows the sheet's drag
    // offset continuously instead of jumping in and out with the snap state.
    var expandedOffset by remember { mutableStateOf<Float?>(null) }
    var partiallyExpandedOffset by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(sheetState.currentValue) {
        val offset = runCatching { sheetState.requireOffset() }.getOrNull()
            ?: return@LaunchedEffect
        when (sheetState.currentValue) {
            SheetValue.Expanded -> expandedOffset = offset
            SheetValue.PartiallyExpanded -> partiallyExpandedOffset = offset
            else -> Unit
        }
    }
    val sheetOffset = runCatching { sheetState.requireOffset() }.getOrNull()
    val expanded = expandedOffset
    val partiallyExpanded = partiallyExpandedOffset
    val dragFraction = if (expanded != null && partiallyExpanded != null && sheetOffset != null) {
        val span = partiallyExpanded - expanded
        if (span > 0f) {
            (1f - (sheetOffset - expanded) / span).coerceIn(0f, 1f)
        } else {
            0f
        }
    } else {
        null
    }
    // The expanded anchor is only known once the sheet has settled there the
    // first time; fade the map in smoothly then, and follow the drag offset
    // directly on every later drag.
    val firstExpandFraction by animateFloatAsState(
        targetValue = if (expanded != null) 1f else 0f,
        animationSpec = tween(durationMillis = 250),
        label = "place-sheet-map",
    )
    val mapFraction = when {
        dragFraction != null -> dragFraction * firstExpandFraction
        expanded != null && sheetState.currentValue == SheetValue.Expanded -> firstExpandFraction
        else -> 0f
    }
    BoxWithConstraints {
        val screenWidth = maxWidth
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
        ) {
            BoxWithConstraints(modifier = LocalTestTagModifier.current) {
                val minHeight = if (maxHeight.value.isFinite()) maxHeight else 0.dp
                // The mini map is for narrow mobile screens where the sheet spans
                // the window. On a wider window Material caps and centres the sheet
                // at SheetMaxWidth, leaving the map visible behind it, so the preview
                // would only repeat it inside a panel narrower than the screen.
                val sheetSpansScreen = maxWidth >= screenWidth
                // On a wide window the sheet is a narrow panel, so dragging it
                // fully open hands off to the full-screen place page instead of
                // growing a tall panel that leaves the map visible beside it.
                LaunchedEffect(sheetSpansScreen, sheetState.currentValue) {
                    if (!sheetSpansScreen && sheetState.currentValue == SheetValue.Expanded) {
                        onOpenFullScreen?.invoke()
                    }
                }
                val animatedPreviewMap: (@Composable () -> Unit)? =
                    if (sheetSpansScreen) {
                        previewMap?.let { map ->
                            {
                                PlaceSheetPreviewMap(fraction = mapFraction) { map() }
                            }
                        }
                    } else {
                        null
                    }
                PlaceDetails(
                    place = place,
                    comments = comments,
                    photos = photos,
                    bookmarked = bookmarked,
                    strings = strings,
                    onAction = onAction,
                    onDeletePhoto = onDeletePhoto,
                    previewMap = animatedPreviewMap,
                    onOpenFullScreen = onOpenFullScreen,
                    showHeader = true,
                    addingPhoto = addingPhoto,
                    shareConfirmation = shareConfirmation,
                    showComments = false,
                    footer = {
                        PlaceTabsPanel(
                            comments = comments,
                            history = history,
                            historyUserNames = historyUserNames,
                            historyOsmAvatarUrls = historyOsmAvatarUrls,
                            historyFailed = historyFailed,
                            onRetryHistory = onRetryHistory,
                            strings = strings,
                            onOpenUrl = onOpenUrl,
                            userAvatarUrl = userAvatarUrl,
                            scrollable = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                        )
                    },
                    modifier = Modifier.heightIn(min = minHeight),
                )
            }
        }
    }
}

/**
 * The sheet's preview map, clipped to [fraction] of its height as the sheet is
 * dragged. The map stays composed at full size even at zero height so its
 * first appearance is a smooth reveal rather than a map initialisation pop.
 */
@Composable
private fun PlaceSheetPreviewMap(fraction: Float, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(PLACE_SHEET_MAP_HEIGHT * fraction)
            .clipToBounds()
            .testTag(PLACE_SHEET_MAP_TAG),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .requiredHeight(PLACE_SHEET_MAP_HEIGHT),
        ) {
            content()
        }
    }
}

/**
 * The place's scrollable body: its preview map, verification state, contact
 * details, photos, comments and actions. Shared by the map's [PlaceSheet] and
 * the standalone place screen, which supplies its own top bar and therefore
 * hides [showHeader]'s name row and overflow menu.
 */
@Composable
fun PlaceDetails(
    place: Place,
    comments: List<CommentsAdapterItem>,
    photos: List<PlacePhoto>,
    bookmarked: Boolean,
    strings: PlaceSheetStrings,
    onAction: (PlaceAction) -> Unit,
    onDeletePhoto: ((PlacePhoto) -> Unit)? = null,
    previewMap: (@Composable () -> Unit)? = null,
    /** Opens the place as its own screen; null draws no expand action. */
    onOpenFullScreen: (() -> Unit)? = null,
    showHeader: Boolean = true,
    /** Whether a photo upload is running, so the add affordance is busy. */
    addingPhoto: Boolean = false,
    /**
     * A transient confirmation shown under the header right after the share
     * action fires. The desktop copies the place link, so it confirms it; null
     * shows nothing, as on Android, where share opens the chooser.
     */
    shareConfirmation: String? = null,
    /** Whether the body scrolls itself; the standalone screen supplies its own scroll in compact layouts. */
    scrollable: Boolean = true,
    /** Whether the comments section is drawn here; the standalone screen renders them in its own tab. */
    showComments: Boolean = true,
    /** Extra content drawn below the details, such as the sheet's comments and activity tabs. */
    footer: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var shareConfirmed by remember { mutableStateOf(false) }

    // The confirmation is transient: show it, then drop it after a moment.
    LaunchedEffect(shareConfirmed) {
        if (shareConfirmed) {
            delay(3_000)
            shareConfirmed = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(bottom = 32.dp),
    ) {
        if (showHeader) {
            val shareAction = {
                onAction(PlaceAction.Share)
                if (shareConfirmation != null) shareConfirmed = true
            }
            val overflowAction: (PlaceAction) -> Unit = { action ->
                if (action == PlaceAction.Share) shareAction() else onAction(action)
            }
            // The header's own width decides how many actions fit beside the
            // title. The title stays on one line, the actions that fit stay
            // inline, and the rest collapse into the overflow menu.
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val title = place.getLocalizedName()
                val titleStyle = MaterialTheme.typography.headlineSmall
                val textMeasurer = rememberTextMeasurer()
                val density = LocalDensity.current
                val headerActions = remember(onOpenFullScreen != null) {
                    buildList {
                        add(PlaceHeaderAction.Directions)
                        add(PlaceHeaderAction.ToggleBookmark)
                        add(PlaceHeaderAction.Share)
                        if (onOpenFullScreen != null) add(PlaceHeaderAction.FullScreen)
                    }
                }
                val titleWidthPx = remember(title, titleStyle, textMeasurer) {
                    textMeasurer.measure(
                        text = AnnotatedString(title),
                        style = titleStyle,
                        maxLines = 1,
                        softWrap = false,
                    ).size.width
                }
                val horizontalPaddingPx = with(density) { 24.dp.roundToPx() }
                // The overflow button always occupies one action slot.
                val actionWidthPx = with(density) { 48.dp.roundToPx() }
                val availableForActionsPx =
                    constraints.maxWidth - horizontalPaddingPx - titleWidthPx - actionWidthPx
                val visibleCount = if (actionWidthPx > 0) {
                    (availableForActionsPx / actionWidthPx).coerceIn(0, headerActions.size)
                } else {
                    0
                }
                val visibleActions = headerActions.take(visibleCount).toSet()
                val hiddenActions = headerActions.filterNot { it in visibleActions }.toSet()
                // BoxWithConstraints is a Box, so the header row and anything
                // below it need a Column to stack in.
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp),
                    ) {
                        Text(
                            text = title,
                            style = titleStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        // Directions, save and share are the actions worth a
                        // toolbar tap; the rest stay in the overflow menu.
                        if (PlaceHeaderAction.Directions in visibleActions) {
                            IconButton(
                                onClick = { onAction(PlaceAction.Directions) },
                                modifier = Modifier.testTag(PLACE_DIRECTIONS_TAG),
                            ) {
                                MaterialSymbol(
                                    glyph = "directions",
                                    contentDescription = strings.directions,
                                )
                            }
                        }
                        if (PlaceHeaderAction.ToggleBookmark in visibleActions) {
                            IconButton(
                                onClick = { onAction(PlaceAction.ToggleBookmark) },
                                modifier = Modifier.testTag(PLACE_WATCH_TAG),
                            ) {
                                MaterialSymbol(
                                    glyph = if (bookmarked) "bookmark_remove" else "bookmark_add",
                                    contentDescription = if (bookmarked) strings.unwatch else strings.watch,
                                )
                            }
                        }
                        if (PlaceHeaderAction.Share in visibleActions) {
                            IconButton(
                                onClick = shareAction,
                                modifier = Modifier.testTag(PLACE_SHARE_TAG),
                            ) {
                                MaterialSymbol(glyph = "share", contentDescription = strings.share)
                            }
                        }
                        if (PlaceHeaderAction.FullScreen in visibleActions && onOpenFullScreen != null) {
                            IconButton(
                                onClick = onOpenFullScreen,
                                modifier = Modifier.testTag(PLACE_FULL_SCREEN_TAG),
                            ) {
                                MaterialSymbol(
                                    glyph = "open_in_full",
                                    contentDescription = strings.openFullScreen,
                                )
                            }
                        }
                        PlaceOverflowMenu(
                            place = place,
                            strings = strings,
                            bookmarked = bookmarked,
                            onAction = overflowAction,
                            onOpenFullScreen = onOpenFullScreen,
                            hiddenActions = hiddenActions,
                        )
                    }
                }
            }
            if (shareConfirmed && shareConfirmation != null) {
                Text(
                    text = shareConfirmation,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .testTag(PLACE_SHARE_CONFIRMATION_TAG),
                )
            }
        }

        previewMap?.invoke()

        // The photos sit above the verification state and the contact details.
        var viewerIndex by remember { mutableStateOf<Int?>(null) }

        // The strip always draws at the same height, with the add tile last:
        // just the tile when the place has no photos (its glyph combines the
        // gallery and the plus), the photos followed by the tile otherwise. The
        // photos are fetched after the sheet opens, so a constant height keeps
        // the actions below from jumping when they arrive.
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
        ) {
            itemsIndexed(photos) { index, photo ->
                AsyncImage(
                    model = photo.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(8.dp))
                        // The tile reads immediately while its bytes load.
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { viewerIndex = index }
                        .testTag(PLACE_PHOTO_TAG_PREFIX + index),
                )
            }
            // The add affordance is a trailing squared tile, so the row keeps
            // its height whether or not the place has photos.
            item {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(enabled = !addingPhoto) {
                            onAction(PlaceAction.AddPhoto)
                        }
                        .testTag(PLACE_ADD_PHOTO_TAG),
                ) {
                    if (addingPhoto) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(24.dp),
                        )
                    } else {
                        MaterialSymbol(
                            glyph = if (photos.isEmpty()) "add_photo_alternate" else "add",
                            contentDescription = strings.addPhoto,
                        )
                    }
                }
            }
        }

        viewerIndex?.let { index ->
            PlacePhotoViewer(
                photos = photos,
                initialIndex = index,
                uploadedBy = strings.uploadedBy,
                deleteDescription = strings.deletePhoto,
                onDelete = onDeletePhoto?.let { delete ->
                    { photo ->
                        delete(photo)
                        viewerIndex = null
                    }
                },
                onDismiss = { viewerIndex = null },
            )
        }

        // The actions sit directly below the photo carousel.
        ActionRow(
            startLabel = strings.verify,
            onStart = { onAction(PlaceAction.Verify) },
            startGlyph = "verified",
            startTag = PLACE_VERIFY_TAG,
            endLabel = strings.report,
            onEnd = { onAction(PlaceAction.Report) },
            endGlyph = "warning",
            endTag = PLACE_REPORT_TAG,
        )
        ActionRow(
            startLabel = strings.boost,
            onStart = { onAction(PlaceAction.Boost) },
            startGlyph = "rocket_launch",
            startTag = PLACE_BOOST_TAG,
            endLabel = strings.comment,
            onEnd = { onAction(PlaceAction.AddComment) },
            endGlyph = "comment",
            endTag = PLACE_ADD_COMMENT_TAG,
            bottomPadding = 0.dp,
        )

        place.requiredAppUrl?.let { requiredAppUrl ->
            InfoRow(
                glyph = "warning",
                text = strings.companionWarning(requiredAppUrl.toString().trimEnd('/')),
                tint = MaterialTheme.colorScheme.error,
            )
        }

        val outdated = place.isOutdated()
        val verifiedAt = place.verifiedAt
        var warning by remember { mutableStateOf<String?>(null) }

        if (verifiedAt == null) {
            InfoRow(
                glyph = "verified",
                text = strings.notVerified,
                tint = MaterialTheme.colorScheme.error,
                onClick = { warning = strings.verificationWarningNotVerified },
            )
        } else {
            InfoRow(
                glyph = "verified",
                text = formatVerifiedAt(verifiedAt),
                tint = if (outdated) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = if (outdated) {
                    { warning = strings.verificationWarningOutdated }
                } else {
                    null
                },
            )
        }

        warning?.let { message ->
            AlertDialog(
                onDismissRequest = { warning = null },
                title = { Text(text = strings.verificationWarningTitle) },
                text = { Text(text = message) },
                confirmButton = {
                    TextButton(onClick = { warning = null }) {
                        Text(text = strings.ok)
                    }
                },
            )
        }

        place.address?.takeIf { it.isNotBlank() }?.let {
            InfoRow(glyph = "place", text = it, onClick = { onAction(PlaceAction.Directions) })
        }
        place.phone?.takeIf { it.isNotBlank() }?.let {
            InfoRow(glyph = "call", text = it, onClick = { onAction(PlaceAction.Phone) })
        }
        place.website?.let {
            InfoRow(
                glyph = "public",
                text = it.toString().replace("https://", "").trimEnd('/'),
                onClick = { onAction(PlaceAction.Website) },
            )
        }
        place.email?.let {
            InfoRow(glyph = "mail", text = it, onClick = { onAction(PlaceAction.Email) })
        }
        place.telegram?.let {
            InfoRow(
                glyph = "send",
                text = it.toString().replace("https://t.me/", ""),
                onClick = { onAction(PlaceAction.Telegram) },
            )
        }
        place.line?.let {
            InfoRow(glyph = "chat", text = it.toString(), onClick = { onAction(PlaceAction.Line) })
        }
        place.twitter?.let {
            InfoRow(glyph = "link", text = it.toString(), onClick = { onAction(PlaceAction.Twitter) })
        }
        place.facebook?.let {
            InfoRow(
                glyph = "link",
                text = it.toString(),
                onClick = { onAction(PlaceAction.Facebook) },
            )
        }
        place.instagram?.let {
            InfoRow(
                glyph = "link",
                text = it.toString(),
                onClick = { onAction(PlaceAction.Instagram) },
            )
        }
        place.openingHours?.takeIf { it.isNotBlank() }?.let {
            OpeningHoursRow(hours = it, strings = strings)
        }

        if (showComments && comments.isNotEmpty()) {
            InfoRow(glyph = "comment", text = strings.commentsTitle(comments.size.toLong()))
            comments.forEach { CommentRow(item = it) }
        }

        footer?.invoke()
    }
}

private enum class PlaceHeaderAction {
    FullScreen,
    Directions,
    ToggleBookmark,
    Share,
}

@Composable
private fun PlaceOverflowMenu(
    place: Place,
    strings: PlaceSheetStrings,
    bookmarked: Boolean,
    onAction: (PlaceAction) -> Unit,
    onOpenFullScreen: (() -> Unit)?,
    hiddenActions: Set<PlaceHeaderAction>,
) {
    var expanded by remember { mutableStateOf(false) }

    // The menu anchors to its button, so the Box wraps both and the popup
    // opens under the button instead of at the header row's edge.
    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.testTag(PLACE_OVERFLOW_TAG),
        ) {
            MaterialSymbol(glyph = "more_vert", contentDescription = null)
        }

        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            PlaceOverflowItems(
                place = place,
                strings = strings,
                bookmarked = bookmarked,
                onAction = onAction,
                onDismiss = { expanded = false },
                onOpenFullScreen = onOpenFullScreen,
                hiddenActions = hiddenActions,
            )
        }
    }
}

/**
 * The actions the header's overflow holds: the two site links and the OSM edit
 * link, plus whichever toolbar actions did not fit beside the title
 * ([hiddenActions]).
 */
@Composable
private fun PlaceOverflowItems(
    place: Place,
    strings: PlaceSheetStrings,
    bookmarked: Boolean,
    onAction: (PlaceAction) -> Unit,
    onDismiss: () -> Unit,
    onOpenFullScreen: (() -> Unit)?,
    hiddenActions: Set<PlaceHeaderAction>,
) {
    val osmUrl = place.osmUrl()
    val osmEditUrl = place.osmEditUrl()

    if (PlaceHeaderAction.Directions in hiddenActions) {
        MenuItem(strings.directions, glyph = "directions") {
            onDismiss(); onAction(PlaceAction.Directions)
        }
    }
    if (PlaceHeaderAction.ToggleBookmark in hiddenActions) {
        MenuItem(
            if (bookmarked) strings.unwatch else strings.watch,
            glyph = if (bookmarked) "bookmark_remove" else "bookmark_add",
        ) {
            onDismiss(); onAction(PlaceAction.ToggleBookmark)
        }
    }
    if (PlaceHeaderAction.Share in hiddenActions) {
        MenuItem(strings.share, glyph = "share") {
            onDismiss(); onAction(PlaceAction.Share)
        }
    }
    MenuItem(strings.viewOnBtcmap, glyph = "public") {
        onDismiss(); onAction(PlaceAction.ViewOnBtcmap)
    }
    if (osmUrl != null) {
        MenuItem(strings.viewOnOsm, glyph = "public") {
            onDismiss(); onAction(PlaceAction.ViewOnOsm)
        }
    }
    if (osmEditUrl != null) {
        MenuItem(strings.editOnOsm, glyph = "edit") {
            onDismiss(); onAction(PlaceAction.EditOnOsm)
        }
    }
    if (PlaceHeaderAction.FullScreen in hiddenActions && onOpenFullScreen != null) {
        MenuItem(strings.openFullScreen, glyph = "open_in_full") {
            onDismiss(); onOpenFullScreen()
        }
    }
}

@Composable
private fun MenuItem(
    label: String,
    glyph: String? = null,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(text = label) },
        leadingIcon = glyph?.let { { MaterialSymbol(glyph = it, contentDescription = null) } },
        onClick = onClick,
    )
}

@Composable
private fun OpeningHoursRow(hours: String, strings: PlaceSheetStrings) {
    val text = remember(hours, strings) {
        openingHoursText(
            raw = hours,
            closedLabel = strings.openingHoursClosed,
            aroundTheClockLabel = strings.openingHoursOpen24_7,
        )
    }
    InfoRow(glyph = "schedule", text = text, maxLines = Int.MAX_VALUE)
}

/**
 * The display text for a place's `opening_hours`: the parsed week, one line per
 * weekday with today's line underlined, or the raw OpenStreetMap value when the
 * week cannot be parsed faithfully. A week that never closes or opens collapses
 * to a single label and has no day to underline.
 */
internal fun openingHoursText(
    raw: String,
    closedLabel: String,
    aroundTheClockLabel: String,
    today: DayOfWeek = Clock.System.todayIn(TimeZone.currentSystemDefault()).dayOfWeek,
    language: String = currentLanguage(),
): AnnotatedString {
    val hours = raw.toOpeningHours() ?: return AnnotatedString(raw)

    val display = hours.toDisplayString(
        closedLabel = closedLabel,
        aroundTheClockLabel = aroundTheClockLabel,
        language = language,
    )
    val lineIndex = hours.todayLineIndex(today) ?: return AnnotatedString(display)

    val lines = display.split('\n')
    val start = lines.take(lineIndex).sumOf { it.length + 1 }
    val end = start + lines[lineIndex].length

    return buildAnnotatedString {
        append(display)
        addStyle(SpanStyle(textDecoration = TextDecoration.Underline), start, end)
    }
}

@Composable
private fun InfoRow(
    glyph: String,
    text: String,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: (() -> Unit)? = null,
) = InfoRow(glyph = glyph, text = AnnotatedString(text), tint = tint, onClick = onClick)

@Composable
private fun InfoRow(
    glyph: String,
    text: AnnotatedString,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: (() -> Unit)? = null,
    maxLines: Int = 2,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        MaterialSymbol(glyph = glyph, contentDescription = null, tint = tint)
        Spacer(modifier = Modifier.width(20.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ActionRow(
    startLabel: String,
    onStart: () -> Unit,
    startGlyph: String? = null,
    startTag: String? = null,
    endLabel: String,
    onEnd: () -> Unit,
    endGlyph: String? = null,
    endTag: String? = null,
    bottomPadding: Dp = 4.dp,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomPadding),
    ) {
        OutlinedButton(
            onClick = onStart,
            modifier = Modifier
                .weight(1f)
                .then(if (startTag != null) Modifier.testTag(startTag) else Modifier),
        ) {
            ButtonLabel(label = startLabel, glyph = startGlyph)
        }
        OutlinedButton(
            onClick = onEnd,
            modifier = Modifier
                .weight(1f)
                .then(if (endTag != null) Modifier.testTag(endTag) else Modifier),
        ) {
            ButtonLabel(label = endLabel, glyph = endGlyph)
        }
    }
}

/** A button's optional leading icon followed by its label. */
@Composable
private fun ButtonLabel(label: String, glyph: String?) {
    if (glyph != null) {
        MaterialSymbol(glyph = glyph, contentDescription = null, size = 18.sp)
        Spacer(modifier = Modifier.width(8.dp))
    }
    Text(text = label, maxLines = 1)
}

private fun formatVerifiedAt(verifiedAt: Instant): String {
    return verifiedAt.localizedDate()
}

/** True when the place has never been verified, or not within the last year. */
private fun Place.isOutdated(now: Instant = Clock.System.now()): Boolean {
    val verifiedAt = verifiedAt ?: return true
    return verifiedAt < now.minus(DateTimePeriod(years = 1), TimeZone.UTC)
}
