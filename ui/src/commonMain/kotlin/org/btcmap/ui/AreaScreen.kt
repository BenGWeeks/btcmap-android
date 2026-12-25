package org.btcmap.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import org.btcmap.api.AreaActivityItem
import org.btcmap.api.GetEventsItem
import org.btcmap.api.PublicUser
import org.btcmap.area.AreaIssues
import org.btcmap.area.descriptionParagraphs
import org.btcmap.db.table.place.Place
import org.btcmap.i18n.getLocalizedName
import org.btcmap.map.eventPinGlyph
import org.btcmap.offline.OfflineAreaState
import org.btcmap.offline.OfflineBounds
import org.btcmap.offline.OfflineRegionEstimates
import org.btcmap.util.preferredUserName
import kotlin.time.Instant

/** Test tags for the area body's sections and rows. */
const val AREA_DESCRIPTION_TAG = "area-description"
const val AREA_HEADER_TAG = "area-header"
const val AREA_MAP_TAG = "area-map"
const val AREA_READ_MORE_TAG = "area-read-more"
const val AREA_WEBSITE_TAG = "area-website"
const val AREA_MAINTAINERS_TITLE_TAG = "area-maintainers-title"
const val AREA_MAINTAINER_ROW_TAG = "area-maintainer-row"
const val AREA_CLAIM_PANEL_TAG = "area-claim-panel"
const val AREA_CLAIM_BUTTON_TAG = "area-claim-button"
const val AREA_HELP_BUTTON_TAG = "area-help-button"
const val AREA_MAINTENANCE_TITLE_TAG = "area-maintenance-title"
const val AREA_VERIFICATION_TAG = "area-verification"
const val AREA_BOOSTED_TITLE_TAG = "area-boosted-title"
const val AREA_BOOSTED_CARD_TAG = "area-boosted-card"
const val AREA_EVENTS_TITLE_TAG = "area-events-title"
const val AREA_EVENT_CARD_TAG = "area-event-card"
const val AREA_ACTIVITY_TITLE_TAG = "area-activity-title"
const val AREA_ACTIVITY_CARD_TAG = "area-activity-card"
const val AREA_ACTIVITY_ROW_TAG = "area-activity-row"
const val AREA_ACTIVITY_EXPAND_TAG = "area-activity-expand"

/** How many activity entries the card shows before expanding. */
private const val AREA_ACTIVITY_PREVIEW_COUNT = 5
const val AREA_ISSUES_TITLE_TAG = "area-issues-title"
const val AREA_ISSUES_PANEL_TAG = "area-issues-panel"
const val AREA_ISSUES_ROW_TAG = "area-issues-row"
const val AREA_SEE_ISSUES_BUTTON_TAG = "area-see-issues-button"
const val AREA_ISSUE_CARD_TAG = "area-issue-card"
const val AREA_OFFLINE_TAG = "area-offline"
const val AREA_OFFLINE_STATUS_TAG = "area-offline-status"
const val AREA_OFFLINE_PROGRESS_TAG = "area-offline-progress"
const val AREA_OFFLINE_DOWNLOAD_TAG = "area-offline-download"
const val AREA_OFFLINE_DELETE_TAG = "area-offline-delete"

/** The side of the round area icon drawn at the top-left of the body. */
private val AREA_ICON_SIZE = 96.dp

/** A smaller icon on phone-width and wide layouts so the description keeps a good measure. */
private val AREA_ICON_SIZE_COMPACT = 72.dp

/** The fixed width of the map column on extra-wide windows. */
private val AREA_MAP_COLUMN_WIDTH = 300.dp

/** The map preview's landscape frame; shorter than a square so it does not tower over the body. */
private const val AREA_MAP_ASPECT_RATIO = 4f / 3f

/** The Material 3 expanded size class: from here the body uses two panes. */
private val AREA_EXPANDED_WIDTH = 840.dp

/** From this width the body gains a map column on the left when a map is supplied. */
private val AREA_EXTRA_WIDE_LAYOUT_WIDTH = 1200.dp

/** The widest the expanded two-pane body grows before it stops and centres. */
private val AREA_WIDE_MAX_WIDTH = 1000.dp

/** The widest the three-column extra-wide body grows before it stops and centres. */
private val AREA_EXTRA_WIDE_MAX_WIDTH = 1280.dp

/** The gap between the wide body's panes. */
private val AREA_WIDE_GAP = 24.dp

/** The area body's strings and formatters, resolved by the host. */
data class AreaStrings(
    val readMore: String,
    val collapse: String,
    val boostedMerchants: String,
    val events: String,
    val activity: String,
    val activityTime: (date: String) -> String,
    val activityShowAll: String,
    val activityShowLess: String,
    val admins: String,
    val maintenance: String,
    val noMaintainersTitle: String,
    val noMaintainersBody: (areaName: String) -> String,
    val claimArea: (areaName: String) -> String,
    val wantToHelp: String,
    val verifiedAt: (date: String) -> String,
    val notVerified: String,
    val seeIssues: String,
    val offlineMap: String,
    val offlineDownload: String,
    val offlineDownloadAgain: String,
    val offlineDelete: String,
    val cancel: String,
    val boosted: String,
    val boostedUntil: (date: String) -> String,
    val issues: (shown: Long, total: Long) -> String,
    val issueDescription: (code: String) -> String,
    val offlineStatusDownloading: (size: String) -> String,
    val offlineStatusProgress: (percent: Int, size: String) -> String,
    val offlineStatusDownloaded: (size: String, minZoom: Int, maxZoom: Int) -> String,
    val offlineStyleMismatch: String,
    val offlineStatusFailed: (message: String) -> String,
    val offlineDialogDescription: (areaName: String) -> String,
    val offlineDialogStyle: (styleName: String) -> String,
    val offlineDialogMaxZoom: (zoom: Int) -> String,
    val offlineDialogEstimatedSize: (size: String) -> String,
    val offlineDialogTooLarge: (size: String) -> String,
    val offlineDialogEstimateNote: String,
    val formatBytes: (Long) -> String,
    val activityText: ActivityTextLabels = defaultActivityTextLabels(),
)

/** The region and labels the offline download dialog needs. */
data class AreaOfflineDialog(
    val areaName: String,
    val styleName: String,
    val bounds: OfflineBounds,
)

/**
 * The area body: its description and website, the offline map panel and the
 * boosted merchant, upcoming event and place issue sections.
 *
 * The host owns the top bar and scrolls this; the body itself is a plain column
 * so it can sit inside the Views nested scroll view that drives the collapsing
 * toolbar. The three sections come from the shared [org.btcmap.area.AreaSections]
 * loaders.
 */
@Composable
fun AreaScreen(
    areaName: String,
    description: String?,
    websiteText: String?,
    /** Opens the area's website; null leaves [websiteText] as plain text. */
    onOpenWebsite: (() -> Unit)? = null,
    boostedMerchants: List<Place>,
    events: List<GetEventsItem>,
    /**
     * The area's most recent OpenStreetMap edit history, newest first. Empty
     * hides the activity section.
     */
    activity: List<AreaActivityItem> = emptyList(),
    /** Opens an activity entry's OpenStreetMap page. */
    onOpenActivity: (AreaActivityItem) -> Unit = {},
    /** Resolved public names of linked BTC Map users, keyed by user id. */
    activityUserNames: Map<Long, String> = emptyMap(),
    /** Avatar URL for an activity author's linked BTC Map account. */
    userAvatarUrl: (Long) -> String? = { null },
    /** OSM avatar URLs keyed by OSM user id, used when a BTC Map avatar is absent. */
    activityOsmAvatarUrls: Map<Long, String> = emptyMap(),
    issues: AreaIssues?,
    offlineState: OfflineAreaState?,
    offlineStyleMatches: (styleUrl: String) -> Boolean,
    strings: AreaStrings,
    onOpenPlace: (Long) -> Unit,
    onOpenEvent: (GetEventsItem) -> Unit,
    onOpenIssues: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
    /**
     * The area's current maintainers, or null when they are not loaded (for
     * example offline). An empty list shows the claim-area call to action.
     */
    maintainers: List<PublicUser>? = null,
    /**
     * Maintainer avatar URLs keyed by user id. A missing id falls back to the
     * maintainer's initials.
     */
    maintainerAvatarUrls: Map<Long, String> = emptyMap(),
    onClaimArea: () -> Unit = {},
    /**
     * The area's last verification date (ISO-8601), or null when it has never
     * been verified. Shown in the maintenance section.
     */
    verifiedAt: String? = null,
    /**
     * The area's square icon URL, drawn at the top-left of the body. Null hides
     * it.
     */
    iconUrl: String? = null,
    offlineDialog: AreaOfflineDialog? = null,
    onDismissOfflineDialog: () -> Unit = {},
    onConfirmOfflineDownload: (maxZoom: Int) -> Unit = {},
    /**
     * The boosted marker colour from the user's settings, so the boosted
     * merchants' list icons match their pins on the map.
     */
    boostedMarkerColor: Color = Color(0xFFF7931A),
    /** The area's map preview, shown as a third column on extra-wide windows. */
    map: (@Composable (Modifier) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val expanded = maxWidth >= AREA_EXPANDED_WIDTH
        val compact = maxWidth < CONTENT_MAX_WIDTH
        val horizontal = if (compact) 16.dp else 24.dp
        val hasSections = events.isNotEmpty() ||
            boostedMerchants.isNotEmpty() ||
            (issues?.totalIssues ?: 0) > 0 ||
            verifiedAt != null ||
            !maintainers.isNullOrEmpty()
        val extraWideMap = map?.takeIf { maxWidth >= AREA_EXTRA_WIDE_LAYOUT_WIDTH }
        val extraWide = extraWideMap != null
        val contentWidth = when {
            extraWide && hasSections -> AREA_EXTRA_WIDE_MAX_WIDTH
            extraWide -> AREA_WIDE_MAX_WIDTH
            expanded -> AREA_WIDE_MAX_WIDTH
            else -> CONTENT_MAX_WIDTH
        }
        val iconSize = if (compact || expanded) AREA_ICON_SIZE_COMPACT else AREA_ICON_SIZE

        Column(
            modifier = Modifier
                .widthIn(max = contentWidth)
                .fillMaxWidth()
                // The icon is the first child; a 4dp top keeps the header compact
                // above the body while the bottom keeps the body's 16dp.
                .padding(start = horizontal, end = horizontal, top = 4.dp, bottom = 16.dp),
        ) {
            if (extraWideMap != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(AREA_WIDE_GAP),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.width(AREA_MAP_COLUMN_WIDTH)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(AREA_MAP_ASPECT_RATIO)
                                .clip(RoundedCornerShape(12.dp))
                                .testTag(AREA_MAP_TAG),
                        ) {
                            extraWideMap(Modifier.fillMaxSize())
                        }
                    }
                    Column(modifier = Modifier.weight(if (hasSections) 1.3f else 1f)) {
                        AreaOverview(
                            areaName = areaName,
                            iconUrl = iconUrl,
                            iconSize = iconSize,
                            iconGap = horizontal,
                            description = description,
                            websiteText = websiteText,
                            onOpenWebsite = onOpenWebsite,
                            activity = activity,
                            onOpenActivity = onOpenActivity,
                            activityUserNames = activityUserNames,
                            userAvatarUrl = userAvatarUrl,
                            activityOsmAvatarUrls = activityOsmAvatarUrls,
                            maintainers = maintainers,
                            maintainerAvatarUrls = maintainerAvatarUrls,
                            onClaimArea = onClaimArea,
                            offlineState = offlineState,
                            offlineStyleMatches = offlineStyleMatches,
                            strings = strings,
                            onDownload = onDownload,
                            onDelete = onDelete,
                        )
                    }
                    if (hasSections) {
                        Column(modifier = Modifier.weight(1f)) {
                            AreaSectionsContent(
                                events = events,
                                boostedMerchants = boostedMerchants,
                                issues = issues,
                                verifiedAt = verifiedAt,
                                maintainers = maintainers,
                                maintainerAvatarUrls = maintainerAvatarUrls,
                                onClaimArea = onClaimArea,
                                strings = strings,
                                onOpenPlace = onOpenPlace,
                                onOpenEvent = onOpenEvent,
                                onOpenIssues = onOpenIssues,
                                boostedMarkerColor = boostedMarkerColor,
                                firstSectionTop = 0.dp,
                            )
                        }
                    }
                }
            } else if (expanded && hasSections) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(AREA_WIDE_GAP),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.weight(1.3f)) {
                        AreaOverview(
                            areaName = areaName,
                            iconUrl = iconUrl,
                            iconSize = iconSize,
                            iconGap = horizontal,
                            description = description,
                            websiteText = websiteText,
                            onOpenWebsite = onOpenWebsite,
                            activity = activity,
                            onOpenActivity = onOpenActivity,
                            activityUserNames = activityUserNames,
                            userAvatarUrl = userAvatarUrl,
                            activityOsmAvatarUrls = activityOsmAvatarUrls,
                            maintainers = maintainers,
                            maintainerAvatarUrls = maintainerAvatarUrls,
                            onClaimArea = onClaimArea,
                            offlineState = offlineState,
                            offlineStyleMatches = offlineStyleMatches,
                            strings = strings,
                            onDownload = onDownload,
                            onDelete = onDelete,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        AreaSectionsContent(
                            events = events,
                            boostedMerchants = boostedMerchants,
                            issues = issues,
                            verifiedAt = verifiedAt,
                            maintainers = maintainers,
                            maintainerAvatarUrls = maintainerAvatarUrls,
                            onClaimArea = onClaimArea,
                            strings = strings,
                            onOpenPlace = onOpenPlace,
                            onOpenEvent = onOpenEvent,
                            onOpenIssues = onOpenIssues,
                            boostedMarkerColor = boostedMarkerColor,
                            firstSectionTop = 0.dp,
                        )
                    }
                }
            } else {
                AreaOverview(
                    areaName = areaName,
                    iconUrl = iconUrl,
                    iconSize = iconSize,
                    iconGap = horizontal,
                    description = description,
                    websiteText = websiteText,
                    onOpenWebsite = onOpenWebsite,
                    activity = activity,
                    onOpenActivity = onOpenActivity,
                    activityUserNames = activityUserNames,
                    userAvatarUrl = userAvatarUrl,
                    activityOsmAvatarUrls = activityOsmAvatarUrls,
                    maintainers = maintainers,
                    maintainerAvatarUrls = maintainerAvatarUrls,
                    onClaimArea = onClaimArea,
                    offlineState = offlineState,
                    offlineStyleMatches = offlineStyleMatches,
                    strings = strings,
                    onDownload = onDownload,
                    onDelete = onDelete,
                )
                AreaSectionsContent(
                    events = events,
                    boostedMerchants = boostedMerchants,
                    issues = issues,
                    verifiedAt = verifiedAt,
                    maintainers = maintainers,
                    maintainerAvatarUrls = maintainerAvatarUrls,
                    onClaimArea = onClaimArea,
                    strings = strings,
                    onOpenPlace = onOpenPlace,
                    onOpenEvent = onOpenEvent,
                    onOpenIssues = onOpenIssues,
                    boostedMarkerColor = boostedMarkerColor,
                    firstSectionTop = 24.dp,
                )
            }
        }
    }

    offlineDialog?.let { dialog ->
        OfflineMapDialog(
            dialog = dialog,
            strings = strings,
            onDismiss = onDismissOfflineDialog,
            onConfirm = onConfirmOfflineDownload,
        )
    }
}

@Composable
private fun AreaOverview(
    areaName: String,
    iconUrl: String?,
    iconSize: Dp,
    iconGap: Dp,
    description: String?,
    websiteText: String?,
    onOpenWebsite: (() -> Unit)?,
    activity: List<AreaActivityItem>,
    onOpenActivity: (AreaActivityItem) -> Unit,
    activityUserNames: Map<Long, String>,
    userAvatarUrl: (Long) -> String?,
    activityOsmAvatarUrls: Map<Long, String>,
    maintainers: List<PublicUser>?,
    maintainerAvatarUrls: Map<Long, String>,
    onClaimArea: () -> Unit,
    offlineState: OfflineAreaState?,
    offlineStyleMatches: (styleUrl: String) -> Boolean,
    strings: AreaStrings,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier.fillMaxWidth(),
    ) {
        iconUrl?.let { url ->
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(iconSize)
                    .clip(CircleShape)
                    .testTag(AREA_HEADER_TAG),
            )
            Spacer(Modifier.width(iconGap))
        }
        Column(modifier = Modifier.weight(1f)) {
            DescriptionSection(description = description, strings = strings)
            websiteText?.let { WebsiteRow(it, onOpenWebsite) }
        }
    }
    if (maintainers != null && maintainers.isEmpty()) {
        ClaimAreaPanel(areaName = areaName, strings = strings, onClaimArea = onClaimArea)
    }
    OfflinePanel(
        state = offlineState,
        styleMatches = offlineStyleMatches,
        strings = strings,
        onDownload = onDownload,
        onDelete = onDelete,
    )
    if (activity.isNotEmpty()) {
        SectionTitle(
            text = strings.activity,
            tag = AREA_ACTIVITY_TITLE_TAG,
            bottomPadding = 12.dp,
        )
        AreaActivityCard(
            activity = activity,
            strings = strings,
            activityUserNames = activityUserNames,
            userAvatarUrl = userAvatarUrl,
            activityOsmAvatarUrls = activityOsmAvatarUrls,
            onOpenActivity = onOpenActivity,
        )
    }
}

@Composable
private fun AreaSectionsContent(
    events: List<GetEventsItem>,
    boostedMerchants: List<Place>,
    issues: AreaIssues?,
    verifiedAt: String?,
    maintainers: List<PublicUser>?,
    maintainerAvatarUrls: Map<Long, String>,
    onClaimArea: () -> Unit,
    strings: AreaStrings,
    onOpenPlace: (Long) -> Unit,
    onOpenEvent: (GetEventsItem) -> Unit,
    onOpenIssues: () -> Unit,
    boostedMarkerColor: Color,
    firstSectionTop: Dp,
) {
    var sectionStarted = false

    if (events.isNotEmpty()) {
        SectionTitle(
            text = strings.events,
            tag = AREA_EVENTS_TITLE_TAG,
            topPadding = if (sectionStarted) 24.dp else firstSectionTop,
        )
        sectionStarted = true
        events.forEach { event ->
            AreaCard(
                glyph = eventPinGlyph(event.type),
                iconTint = MaterialTheme.colorScheme.secondary,
                title = event.name,
                subtitle = event.startsAt.localizedDateTime(),
                tag = AREA_EVENT_CARD_TAG,
                onClick = { onOpenEvent(event) },
            )
        }
    }

    if (boostedMerchants.isNotEmpty()) {
        SectionTitle(
            text = strings.boostedMerchants,
            tag = AREA_BOOSTED_TITLE_TAG,
            topPadding = if (sectionStarted) 24.dp else firstSectionTop,
        )
        sectionStarted = true
        boostedMerchants.forEach { place ->
            AreaCard(
                glyph = place.icon,
                iconTint = boostedMarkerColor,
                title = place.getLocalizedName().takeIf { it.isNotBlank() },
                subtitle = boostSubtitle(place.boostedUntil, strings),
                tag = AREA_BOOSTED_CARD_TAG,
                onClick = { onOpenPlace(place.id) },
            )
        }
    }

    val activeIssues = issues?.takeIf { it.totalIssues > 0 }
    val activeMaintainers = maintainers.orEmpty()
    if (activeIssues != null || verifiedAt != null || activeMaintainers.isNotEmpty()) {
        SectionTitle(
            text = strings.maintenance,
            tag = AREA_MAINTENANCE_TITLE_TAG,
            topPadding = if (sectionStarted) 24.dp else firstSectionTop,
            bottomPadding = 12.dp,
        )
        MaintenancePanel(
            issues = activeIssues,
            verifiedAt = verifiedAt,
            maintainers = activeMaintainers,
            maintainerAvatarUrls = maintainerAvatarUrls,
            strings = strings,
            onOpenIssues = onOpenIssues,
            onClaimArea = onClaimArea,
            modifier = Modifier.padding(bottom = 16.dp),
        )
    }
}

/** The area's verification status: its last verification date, or a warning. */
@Composable
private fun AreaVerificationRow(
    verifiedAt: String?,
    strings: AreaStrings,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .testTag(AREA_VERIFICATION_TAG),
    ) {
        if (verifiedAt == null) {
            MaterialSymbol(
                glyph = "warning",
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = strings.notVerified,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            MaterialSymbol(
                glyph = "verified",
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = strings.verifiedAt(verifiedAt),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The area's recent OpenStreetMap edits, each opening its OSM changeset page. */
@Composable
private fun AreaActivityCard(
    activity: List<AreaActivityItem>,
    strings: AreaStrings,
    activityUserNames: Map<Long, String>,
    userAvatarUrl: (Long) -> String?,
    activityOsmAvatarUrls: Map<Long, String>,
    onOpenActivity: (AreaActivityItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember(activity) { mutableStateOf(false) }
    val visible = if (expanded) activity else activity.take(AREA_ACTIVITY_PREVIEW_COUNT)
    val hasMore = activity.size > AREA_ACTIVITY_PREVIEW_COUNT
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag(AREA_ACTIVITY_CARD_TAG),
    ) {
        Column {
            visible.forEachIndexed { index, item ->
                if (index > 0) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenActivity(item) }
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag(AREA_ACTIVITY_ROW_TAG),
                ) {
                    val userId = item.userId
                    val osmUserName = item.osmUserName
                    val osmAvatarUrl = item.osmUserId?.let { activityOsmAvatarUrls[it] }
                    if (userId != null || !osmUserName.isNullOrBlank() || osmAvatarUrl != null) {
                        UserAvatar(
                            name = userId?.let { activityUserNames[it] } ?: osmUserName.orEmpty(),
                            imageUrl = userId?.let { userAvatarUrl(it) },
                            fallbackImageUrl = osmAvatarUrl,
                            textStyle = MaterialTheme.typography.titleSmall,
                            size = 40.dp,
                        )
                    } else {
                        AnonymousAvatar()
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 16.dp),
                    ) {
                        Text(
                            text = item.activityText(labels = strings.activityText),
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
            if (hasMore) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                TextButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(AREA_ACTIVITY_EXPAND_TAG),
                ) {
                    Text(if (expanded) strings.activityShowLess else strings.activityShowAll)
                }
            }
        }
    }
}

/** The maintenance card: verification, maintainers and the area's open issues. */
@Composable
private fun MaintenancePanel(
    issues: AreaIssues?,
    verifiedAt: String?,
    maintainers: List<PublicUser>,
    maintainerAvatarUrls: Map<Long, String>,
    strings: AreaStrings,
    onOpenIssues: () -> Unit,
    onClaimArea: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag(AREA_ISSUES_PANEL_TAG),
    ) {
        Column {
            if (maintainers.isNotEmpty()) {
                MaintainerAvatarsRow(
                    maintainers = maintainers,
                    maintainerAvatarUrls = maintainerAvatarUrls,
                    strings = strings,
                    onClaimArea = onClaimArea,
                )
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            AreaVerificationRow(
                verifiedAt = verifiedAt,
                strings = strings,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
            if (issues != null) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenIssues)
                        .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
                        .testTag(AREA_ISSUES_ROW_TAG),
                ) {
                    MaterialSymbol(
                        glyph = "warning",
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                    )
                    Text(
                        text = strings.issues(issues.totalIssues, issues.totalIssues),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 12.dp)
                            .testTag(AREA_ISSUES_TITLE_TAG),
                    )
                    TextButton(
                        onClick = onOpenIssues,
                        modifier = Modifier.testTag(AREA_SEE_ISSUES_BUTTON_TAG),
                    ) {
                        Text(strings.seeIssues)
                    }
                }
            }
        }
    }
}

/** The maintainers as a compact row of avatars, with the help action. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MaintainerAvatarsRow(
    maintainers: List<PublicUser>,
    maintainerAvatarUrls: Map<Long, String>,
    strings: AreaStrings,
    onClaimArea: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = strings.admins,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(AREA_MAINTAINERS_TITLE_TAG),
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                maintainers.forEach { maintainer ->
                    val name = preferredUserName(maintainer.name, maintainer.displayName)
                    Box(
                        modifier = Modifier
                            .testTag(AREA_MAINTAINER_ROW_TAG)
                            .semantics { contentDescription = name },
                    ) {
                        UserAvatar(
                            name = name,
                            imageUrl = maintainerAvatarUrls[maintainer.id],
                            textStyle = MaterialTheme.typography.labelMedium,
                            size = 32.dp,
                        )
                    }
                }
            }
        }
        TextButton(
            onClick = onClaimArea,
            modifier = Modifier.testTag(AREA_HELP_BUTTON_TAG),
        ) {
            Text(strings.wantToHelp)
        }
    }
}

@Composable
private fun ClaimAreaPanel(
    areaName: String,
    strings: AreaStrings,
    onClaimArea: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp)
            .testTag(AREA_CLAIM_PANEL_TAG),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MaterialSymbol(glyph = "groups", contentDescription = null)
                Text(
                    text = strings.noMaintainersTitle,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
            Text(
                text = strings.noMaintainersBody(areaName),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 8.dp),
            )
            Button(
                onClick = onClaimArea,
                modifier = Modifier
                    .padding(top = 16.dp)
                    .testTag(AREA_CLAIM_BUTTON_TAG),
            ) {
                MaterialSymbol(glyph = "person_add", contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(strings.claimArea(areaName))
            }
        }
    }
}

@Composable
private fun DescriptionSection(description: String?, strings: AreaStrings) {
    if (description.isNullOrBlank()) return

    val paragraphs = remember(description) { descriptionParagraphs(description) }
    if (paragraphs.size <= 1) {
        Text(
            text = description,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.testTag(AREA_DESCRIPTION_TAG),
        )
        return
    }

    var expanded by remember(description) { mutableStateOf(false) }
    Text(
        text = if (expanded) paragraphs.joinToString("\n\n") else paragraphs.first(),
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.testTag(AREA_DESCRIPTION_TAG),
    )
    TextButton(
        onClick = { expanded = !expanded },
        // The default button padding would indent the label past the body text
        // it sits under, so drop it and keep the button aligned to the column.
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier.testTag(AREA_READ_MORE_TAG),
    ) {
        Text(if (expanded) strings.collapse else strings.readMore)
    }
}

@Composable
private fun WebsiteRow(text: String, onClick: (() -> Unit)?) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(top = 8.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        MaterialSymbol(
            glyph = "public",
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = if (onClick != null) {
                MaterialTheme.colorScheme.secondary
            } else {
                LocalContentColor.current
            },
            modifier = Modifier.padding(start = 16.dp).testTag(AREA_WEBSITE_TAG),
        )
    }
}

@Composable
private fun SectionTitle(
    text: String,
    tag: String,
    topPadding: Dp = 24.dp,
    bottomPadding: Dp = 16.dp,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topPadding, bottom = bottomPadding),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).testTag(tag),
        )
        trailing?.invoke()
    }
}

@Composable
internal fun AreaCard(
    glyph: String,
    iconTint: Color,
    title: String?,
    subtitle: String?,
    tag: String,
    onClick: (() -> Unit)?,
) {
    val interaction = if (onClick != null) {
        Modifier.clickable(onClick = onClick)
    } else {
        Modifier
    }
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
            .testTag(tag)
            .then(interaction),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(16.dp),
        ) {
            MaterialSymbol(glyph = glyph, contentDescription = null, tint = iconTint)
            Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                title?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = if (subtitle != null) {
                            Modifier.padding(bottom = 4.dp)
                        } else {
                            Modifier
                        },
                    )
                }
                subtitle?.let {
                    Text(text = it, style = MaterialTheme.typography.bodyLarge)
                }
            }
            if (onClick != null) {
                Spacer(modifier = Modifier.width(8.dp))
                MaterialSymbol(
                    glyph = "chevron_right",
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun OfflinePanel(
    state: OfflineAreaState?,
    styleMatches: (String) -> Boolean,
    strings: AreaStrings,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    // The panel appears only once a pack exists; before that the toolbar's
    // download action is the only offline affordance.
    val resolved = state?.takeIf { it !is OfflineAreaState.None } ?: return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp)
            .testTag(AREA_OFFLINE_TAG),
    ) {
        Text(
            text = strings.offlineMap,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        when (resolved) {
            is OfflineAreaState.Downloading -> {
                val size = strings.formatBytes(resolved.completedBytes)
                val progress = resolved.progress
                if (progress == null) {
                    Text(
                        text = strings.offlineStatusDownloading(size),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp).testTag(AREA_OFFLINE_STATUS_TAG),
                    )
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .testTag(AREA_OFFLINE_PROGRESS_TAG),
                    )
                } else {
                    val percent = (progress * 100).toInt().coerceIn(0, 100)
                    Text(
                        text = strings.offlineStatusProgress(percent, size),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp).testTag(AREA_OFFLINE_STATUS_TAG),
                    )
                    LinearProgressIndicator(
                        progress = { percent / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .testTag(AREA_OFFLINE_PROGRESS_TAG),
                    )
                }
            }

            is OfflineAreaState.Complete -> {
                val downloaded = strings.offlineStatusDownloaded(
                    strings.formatBytes(resolved.bytes),
                    OfflineRegionEstimates.MIN_ZOOM,
                    resolved.maxZoom,
                )
                Text(
                    text = if (styleMatches(resolved.styleUrl)) {
                        downloaded
                    } else {
                        downloaded + "\n" + strings.offlineStyleMismatch
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp).testTag(AREA_OFFLINE_STATUS_TAG),
                )
                OfflineButtons(
                    label = strings.offlineDownloadAgain,
                    showDelete = true,
                    strings = strings,
                    onDownload = onDownload,
                    onDelete = onDelete,
                )
            }

            is OfflineAreaState.Failed -> {
                Text(
                    text = strings.offlineStatusFailed(resolved.message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp).testTag(AREA_OFFLINE_STATUS_TAG),
                )
                OfflineButtons(
                    label = strings.offlineDownload,
                    showDelete = true,
                    strings = strings,
                    onDownload = onDownload,
                    onDelete = onDelete,
                )
            }

            OfflineAreaState.None -> Unit
        }
    }
}

@Composable
private fun OfflineButtons(
    label: String,
    showDelete: Boolean,
    strings: AreaStrings,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 8.dp),
    ) {
        Button(
            onClick = onDownload,
            modifier = Modifier.testTag(AREA_OFFLINE_DOWNLOAD_TAG),
        ) {
            Text(label)
        }
        if (showDelete) {
            TextButton(
                onClick = onDelete,
                modifier = Modifier.testTag(AREA_OFFLINE_DELETE_TAG),
            ) {
                Text(strings.offlineDelete)
            }
        }
    }
}

private fun boostSubtitle(
    boostedUntil: Instant?,
    strings: AreaStrings,
): String {
    val date = boostedUntil?.localizedDate() ?: return strings.boosted
    return strings.boostedUntil(date)
}

/**
 * The offline download dialog: it picks the maximum zoom (bounded by
 * [OfflineRegionEstimates]) and shows the estimated size, disabling the
 * download when the region would be too large.
 */
@Composable
private fun OfflineMapDialog(
    dialog: AreaOfflineDialog,
    strings: AreaStrings,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val bounds = dialog.bounds
    val minZoom = OfflineRegionEstimates.MIN_SELECTABLE_MAX_ZOOM
    val maxZoom = OfflineRegionEstimates.maxSelectableZoom(bounds)
    val withinLimit = OfflineRegionEstimates.isWithinLimit(bounds)
    val fixedZoom = maxZoom <= minZoom

    var selectedMaxZoom by remember(bounds) {
        mutableIntStateOf(
            OfflineRegionEstimates.defaultMaxZoom(bounds).coerceIn(minZoom, maxZoom),
        )
    }

    val bytes = OfflineRegionEstimates.estimatedBytes(
        bounds,
        OfflineRegionEstimates.MIN_ZOOM,
        selectedMaxZoom,
    )
    val size = strings.formatBytes(bytes)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = strings.offlineMap) },
        text = {
            Column {
                Text(
                    text = strings.offlineDialogDescription(dialog.areaName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = strings.offlineDialogStyle(dialog.styleName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Text(
                    text = strings.offlineDialogMaxZoom(selectedMaxZoom),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 16.dp),
                )
                if (!fixedZoom) {
                    Slider(
                        value = selectedMaxZoom.toFloat(),
                        onValueChange = { selectedMaxZoom = it.toInt() },
                        valueRange = minZoom.toFloat()..maxZoom.toFloat(),
                        steps = (maxZoom - minZoom - 1).coerceAtLeast(0),
                    )
                }
                Text(
                    text = if (withinLimit) {
                        strings.offlineDialogEstimatedSize(size)
                    } else {
                        strings.offlineDialogTooLarge(size)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = strings.offlineDialogEstimateNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(selectedMaxZoom) },
                enabled = withinLimit,
            ) {
                Text(strings.offlineDownload)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        },
    )
}
