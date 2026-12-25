package org.btcmap.ui

import kotlinx.coroutines.delay
import kotlinx.datetime.minus
import kotlinx.datetime.TimeZone
import kotlinx.datetime.DateTimePeriod
import kotlin.time.Clock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.material3.SheetValue
import org.btcmap.api.PlaceHistoryItem
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
            containerColor = PlaceColors.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            dragHandle = {
                Box(
                    Modifier.padding(vertical = 12.dp).size(42.dp, 5.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(3.dp)),
                )
            },
        ) {
            BoxWithConstraints {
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
                    onDismiss = onDismiss,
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
    onDismiss: (() -> Unit)? = null,
    /** Whether a photo upload is running, so the add affordance is busy. */
    addingPhoto: Boolean = false,
    /**
     * A transient confirmation shown under the header right after the share
     * action fires. The desktop copies the place link, so it confirms it; null
     * shows nothing, as on Android, where share opens the chooser.
     */
    shareConfirmation: String? = null,
    /**
     * Whether the header lays its overflow actions out inline (below the header)
     * instead of in a dropdown. The desktop needs this: a popup inside the
     * sheet's dialog layer is positioned against the window, not the sheet, so a
     * dropdown opens at the sheet's edge rather than under its button.
     */
    overflowInline: Boolean = false,
    /** Whether the body scrolls itself; the standalone screen supplies its own scroll in compact layouts. */
    scrollable: Boolean = true,
    /** Whether the comments section is drawn here; the standalone screen renders them in its own tab. */
    showComments: Boolean = true,
    footer: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var overflowExpanded by remember { mutableStateOf(false) }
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp),
            ) {
                PlaceHeading(place, strings, showName = true, modifier = Modifier.weight(1f))
                if (overflowInline) {
                    IconButton(
                        onClick = { overflowExpanded = !overflowExpanded },
                        modifier = Modifier.testTag(PLACE_OVERFLOW_TAG),
                    ) {
                        MaterialSymbol(
                            glyph = if (overflowExpanded) "expand_less" else "more_horiz",
                            contentDescription = if (overflowExpanded) strings.collapse else strings.moreActions,
                        )
                    }
                } else {
                    PlaceOverflowMenu(
                        place = place,
                        strings = strings,
                        onAction = onAction,
                        onOpenFullScreen = onOpenFullScreen,
                    )
                }
                if (onDismiss != null) {
                    IconButton(onClick = onDismiss) {
                        Box(
                            Modifier.size(36.dp).background(
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                                RoundedCornerShape(18.dp),
                            ),
                            contentAlignment = Alignment.Center,
                        ) {
                            MaterialSymbol("close", contentDescription = strings.close)
                        }
                    }
                }
            }
            // The desktop lays the overflow out inline: a dropdown inside the
            // sheet's dialog layer opens at the sheet's edge, not under its
            // button.
            if (overflowInline && overflowExpanded) {
                Column {
                    PlaceOverflowItems(
                        place = place,
                        strings = strings,
                        onAction = onAction,
                        onDismiss = { overflowExpanded = false },
                        alignEnd = true,
                        onOpenFullScreen = onOpenFullScreen,
                    )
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

        place.requiredAppUrl?.let { requiredAppUrl ->
            InfoRow(
                glyph = "warning",
                text = strings.companionWarning(requiredAppUrl.toString().trimEnd('/')),
                tint = MaterialTheme.colorScheme.error,
            )
        }

        if (!showHeader) {
            PlaceHeading(place, strings, showName = false, modifier = Modifier.padding(horizontal = 16.dp))
        }

        if (showHeader) {
            PlaceActions {
                PlaceButton(strings.directions, "directions", Modifier.weight(1.35f).testTag(PLACE_DIRECTIONS_TAG), ActionStyle.Primary) {
                    onAction(PlaceAction.Directions)
                }
                PlaceButton(
                    if (bookmarked) strings.saved else strings.save,
                    if (bookmarked) "bookmark_added" else "bookmark",
                    Modifier.weight(1f).testTag(PLACE_WATCH_TAG).semantics {
                        onClick(label = if (bookmarked) strings.removeSaved else strings.save, action = null)
                    },
                    style = if (bookmarked) ActionStyle.Primary else ActionStyle.Secondary,
                ) { onAction(PlaceAction.ToggleBookmark) }
                PlaceButton(strings.share, "share", Modifier.weight(1f).testTag(PLACE_SHARE_TAG)) {
                    onAction(PlaceAction.Share)
                    if (shareConfirmation != null) shareConfirmed = true
                }
            }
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
        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        PlaceActions {
            PlaceButton(strings.verify, "verified", Modifier.weight(1f).testTag(PLACE_VERIFY_TAG)) {
                onAction(PlaceAction.Verify)
            }
            PlaceButton(strings.comment, "comment", Modifier.weight(1.2f).testTag(PLACE_ADD_COMMENT_TAG)) {
                onAction(PlaceAction.AddComment)
            }
            PlaceButton(strings.boost, "bolt", Modifier.weight(1f).testTag(PLACE_BOOST_TAG), ActionStyle.Boost) {
                onAction(PlaceAction.Boost)
            }
            // The standalone page supplies its own toolbar, without the sheet's overflow.
            if (!showHeader) {
                PlaceButton(strings.report, "warning", Modifier.weight(1f).testTag(PLACE_REPORT_TAG)) {
                    onAction(PlaceAction.Report)
                }
            }
        }

        var viewerIndex by remember { mutableStateOf<Int?>(null) }

        if (photos.isEmpty()) {
            TextButton(
                onClick = { onAction(PlaceAction.AddPhoto) },
                enabled = !addingPhoto,
                modifier = Modifier.align(Alignment.CenterHorizontally).testTag(PLACE_ADD_PHOTO_TAG),
            ) {
                if (addingPhoto) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                } else {
                    MaterialSymbol("add_a_photo", contentDescription = null, tint = PlaceColors.accent)
                }
                Text(strings.addPhoto, color = PlaceColors.accent, modifier = Modifier.padding(start = 8.dp))
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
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
                                glyph = "add",
                                contentDescription = strings.addPhoto,
                            )
                        }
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

@Composable
private fun PlaceHeading(place: Place, strings: PlaceSheetStrings, showName: Boolean, modifier: Modifier) {
    val verifiedAt = place.verifiedAt
    val outdated = place.isOutdated()
    var warning by remember(place.id) { mutableStateOf(false) }
    val tint = when {
        verifiedAt == null -> MaterialTheme.colorScheme.error
        outdated -> PlaceColors.amber
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(
        modifier = modifier
            .then(if (outdated) Modifier.clickable { warning = true } else Modifier)
            .heightIn(min = 48.dp)
            .padding(vertical = 5.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        if (showName) {
            Text(
                text = place.getLocalizedName(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            MaterialSymbol(
                glyph = if (outdated) "schedule" else "verified",
                contentDescription = null,
                tint = tint,
                size = 19.sp,
            )
            Text(
                text = verifiedAt?.let { strings.lastVerified(it.localizedDate()) } ?: strings.notVerified,
                style = MaterialTheme.typography.bodyMedium,
                color = tint,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
    }
    if (warning) {
        AlertDialog(
            onDismissRequest = { warning = false },
            title = { Text(strings.verificationWarningTitle) },
            text = {
                Text(if (verifiedAt == null) strings.verificationWarningNotVerified else strings.verificationWarningOutdated)
            },
            confirmButton = {
                TextButton(onClick = { warning = false }) { Text(strings.ok) }
            },
        )
    }
}

@Composable
private fun PlaceOverflowMenu(
    place: Place,
    strings: PlaceSheetStrings,
    onAction: (PlaceAction) -> Unit,
    onOpenFullScreen: (() -> Unit)?,
) {
    var expanded by remember { mutableStateOf(false) }

    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.testTag(PLACE_OVERFLOW_TAG),
        ) {
            MaterialSymbol(glyph = "more_horiz", contentDescription = strings.moreActions)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            PlaceOverflowItems(
                place = place,
                strings = strings,
                onAction = onAction,
                onDismiss = { expanded = false },
                onOpenFullScreen = onOpenFullScreen,
            )
        }
    }
}

/** Shared by the sheet dropdown and the inline menu on desktop. */
@Composable
private fun PlaceOverflowItems(
    place: Place,
    strings: PlaceSheetStrings,
    onAction: (PlaceAction) -> Unit,
    onDismiss: () -> Unit,
    onOpenFullScreen: (() -> Unit)?,
    alignEnd: Boolean = false,
) {
    val osmUrl = place.osmUrl()
    val osmEditUrl = place.osmEditUrl()

    if (onOpenFullScreen != null) {
        MenuItem(strings.openFullScreen, alignEnd, "open_in_full", Modifier.testTag(PLACE_FULL_SCREEN_TAG)) {
            onDismiss()
            onOpenFullScreen()
        }
    }
    MenuItem(strings.report, alignEnd, "warning", Modifier.testTag(PLACE_REPORT_TAG)) {
        onDismiss()
        onAction(PlaceAction.Report)
    }
    MenuItem(strings.viewOnBtcmap, alignEnd = alignEnd) {
        onDismiss(); onAction(PlaceAction.ViewOnBtcmap)
    }
    if (osmUrl != null) {
        MenuItem(strings.viewOnOsm, alignEnd = alignEnd) {
            onDismiss(); onAction(PlaceAction.ViewOnOsm)
        }
    }
    if (osmEditUrl != null) {
        MenuItem(strings.editOnOsm, alignEnd = alignEnd) {
            onDismiss(); onAction(PlaceAction.EditOnOsm)
        }
    }
}

@Composable
private fun MenuItem(
    label: String,
    alignEnd: Boolean = false,
    glyph: String? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        modifier = modifier,
        text = {
            Text(
                text = label,
                textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
                modifier = if (alignEnd) Modifier.fillMaxWidth() else Modifier,
            )
        },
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
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Let long translated labels wrap to another row instead of clipping the action. */
@Composable
private fun PlaceActions(content: @Composable FlowRowScope.() -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

/** True when the place has never been verified, or not within the last year. */
private fun Place.isOutdated(now: Instant = Clock.System.now()): Boolean {
    val verifiedAt = verifiedAt ?: return true
    return verifiedAt < now.minus(DateTimePeriod(years = 1), TimeZone.UTC)
}
