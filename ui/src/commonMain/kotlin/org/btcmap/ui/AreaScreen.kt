package org.btcmap.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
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
const val AREA_BOOSTED_TITLE_TAG = "area-boosted-title"
const val AREA_BOOSTED_CARD_TAG = "area-boosted-card"
const val AREA_EVENTS_TITLE_TAG = "area-events-title"
const val AREA_EVENT_CARD_TAG = "area-event-card"
const val AREA_ISSUES_TITLE_TAG = "area-issues-title"
const val AREA_ISSUES_PANEL_TAG = "area-issues-panel"
const val AREA_SEE_ISSUES_BUTTON_TAG = "area-see-issues-button"
const val AREA_ISSUE_CARD_TAG = "area-issue-card"
const val AREA_OFFLINE_TAG = "area-offline"
const val AREA_OFFLINE_STATUS_TAG = "area-offline-status"
const val AREA_OFFLINE_PROGRESS_TAG = "area-offline-progress"
const val AREA_OFFLINE_DOWNLOAD_TAG = "area-offline-download"
const val AREA_OFFLINE_DELETE_TAG = "area-offline-delete"

/** The side of the round area icon drawn at the top-left of the body. */
private val AREA_ICON_SIZE = 96.dp

/** A smaller icon on phone-width windows so the description keeps a good measure. */
private val AREA_ICON_SIZE_COMPACT = 72.dp

/** The Material 3 expanded size class: from here the body uses two panes. */
private val AREA_EXPANDED_WIDTH = 840.dp

/** From this width the body gains a map column on the left when a map is supplied. */
private val AREA_EXTRA_WIDE_LAYOUT_WIDTH = 1200.dp

/** The widest the expanded two-pane body grows before it stops and centres. */
private val AREA_WIDE_MAX_WIDTH = 1000.dp

/** The widest the three-column extra-wide body grows before it stops and centres. */
private val AREA_EXTRA_WIDE_MAX_WIDTH = 1440.dp

/** The gap between the wide body's panes. */
private val AREA_WIDE_GAP = 24.dp

/** The area body's strings and formatters, resolved by the host. */
data class AreaStrings(
    val readMore: String,
    val collapse: String,
    val boostedMerchants: String,
    val events: String,
    val maintainers: String,
    val noMaintainersTitle: String,
    val noMaintainersBody: (areaName: String) -> String,
    val claimArea: (areaName: String) -> String,
    val wantToHelp: String,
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
    onClaimArea: () -> Unit = {},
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
            (issues?.totalIssues ?: 0) > 0
        val extraWideMap = map?.takeIf { maxWidth >= AREA_EXTRA_WIDE_LAYOUT_WIDTH }
        val extraWide = extraWideMap != null
        val contentWidth = when {
            extraWide && hasSections -> AREA_EXTRA_WIDE_MAX_WIDTH
            extraWide -> AREA_WIDE_MAX_WIDTH
            expanded -> AREA_WIDE_MAX_WIDTH
            else -> CONTENT_MAX_WIDTH
        }
        val iconSize = if (compact) AREA_ICON_SIZE_COMPACT else AREA_ICON_SIZE
        // The capped column is centred when the window is wider than it; shift
        // the icon left by half of that margin so it stays centred between the
        // window's left edge and the description text.
        val contentMargin = if (maxWidth > contentWidth) (maxWidth - contentWidth) / 2 else 0.dp
        val iconShift = if (extraWide) 0.dp else contentMargin / 2

        Column(
            modifier = Modifier
                .widthIn(max = contentWidth)
                .fillMaxWidth()
                // The icon is the first child; an 8dp top matches the 8dp spacer
                // under it, so the header's spacing is symmetrical. The bottom
                // keeps the body's 16dp.
                .padding(start = horizontal, end = horizontal, top = 8.dp, bottom = 16.dp),
        ) {
            if (extraWideMap != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(AREA_WIDE_GAP),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .testTag(AREA_MAP_TAG),
                        ) {
                            extraWideMap(Modifier.fillMaxSize())
                        }
                    }
                    Column(modifier = Modifier.weight(if (hasSections) 1f else 2f)) {
                        AreaOverview(
                            areaName = areaName,
                            iconUrl = iconUrl,
                            iconSize = iconSize,
                            iconGap = horizontal,
                            iconShift = iconShift,
                            description = description,
                            websiteText = websiteText,
                            onOpenWebsite = onOpenWebsite,
                            maintainers = maintainers,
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
                    Column(modifier = Modifier.weight(1f)) {
                        AreaOverview(
                            areaName = areaName,
                            iconUrl = iconUrl,
                            iconSize = iconSize,
                            iconGap = horizontal,
                            iconShift = iconShift,
                            description = description,
                            websiteText = websiteText,
                            onOpenWebsite = onOpenWebsite,
                            maintainers = maintainers,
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
                    iconShift = iconShift,
                    description = description,
                    websiteText = websiteText,
                    onOpenWebsite = onOpenWebsite,
                    maintainers = maintainers,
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
    iconShift: Dp,
    description: String?,
    websiteText: String?,
    onOpenWebsite: (() -> Unit)?,
    maintainers: List<PublicUser>?,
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
                    .offset(x = -iconShift)
                    .size(iconSize)
                    .clip(CircleShape)
                    .testTag(AREA_HEADER_TAG),
            )
            // Matching the screen margin (plus the centring shift applied to the
            // icon) puts its centre halfway between the window's left edge and
            // the text's left edge.
            Spacer(Modifier.width(iconGap))
        }
        Column(modifier = Modifier.weight(1f)) {
            DescriptionSection(description = description, strings = strings)
            websiteText?.let { WebsiteRow(it, onOpenWebsite) }
        }
    }
    MaintainersSection(
        areaName = areaName,
        maintainers = maintainers,
        strings = strings,
        onClaimArea = onClaimArea,
    )
    OfflinePanel(
        state = offlineState,
        styleMatches = offlineStyleMatches,
        strings = strings,
        onDownload = onDownload,
        onDelete = onDelete,
    )
}

@Composable
private fun AreaSectionsContent(
    events: List<GetEventsItem>,
    boostedMerchants: List<Place>,
    issues: AreaIssues?,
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

    issues?.takeIf { it.totalIssues > 0 }?.let { issues ->
        val top = if (sectionStarted) 24.dp else firstSectionTop
        IssuesSummaryPanel(
            issues = issues,
            strings = strings,
            onOpenIssues = onOpenIssues,
            modifier = Modifier.padding(top = top, bottom = 16.dp),
        )
    }
}

@Composable
private fun IssuesSummaryPanel(
    issues: AreaIssues,
    strings: AreaStrings,
    onOpenIssues: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onOpenIssues,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag(AREA_ISSUES_PANEL_TAG),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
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

@Composable
private fun MaintainersSection(
    areaName: String,
    maintainers: List<PublicUser>?,
    strings: AreaStrings,
    onClaimArea: () -> Unit,
) {
    if (maintainers == null) return
    if (maintainers.isEmpty()) {
        ClaimAreaPanel(areaName = areaName, strings = strings, onClaimArea = onClaimArea)
        return
    }

    SectionTitle(strings.maintainers, AREA_MAINTAINERS_TITLE_TAG)
    maintainers.forEach { maintainer ->
        val displayName = maintainer.displayName?.takeIf { it.isNotBlank() }
        AreaCard(
            glyph = "person",
            iconTint = MaterialTheme.colorScheme.secondary,
            title = preferredUserName(maintainer.name, maintainer.displayName),
            subtitle = displayName?.let { "@${maintainer.name}" },
            tag = AREA_MAINTAINER_ROW_TAG,
            onClick = null,
        )
    }
    Box(
        contentAlignment = Alignment.Center,
        // Pull the button up into the last card's 16dp bottom gap.
        modifier = Modifier
            .fillMaxWidth()
            .offset(y = (-8).dp),
    ) {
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
private fun SectionTitle(text: String, tag: String, topPadding: Dp = 24.dp) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = topPadding, bottom = 16.dp).testTag(tag),
    )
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
            Column(modifier = Modifier.padding(start = 12.dp)) {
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
