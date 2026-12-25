package org.btcmap.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import org.btcmap.db.table.area.AreaGeometry
import org.btcmap.util.rethrowIfCancellation
import org.btcmap.util.toInstantOrNull

/** Test tag prefix for a row's ticket action, keyed by the submission id. */
const val MANAGE_SUBMISSIONS_TICKET_TAG_PREFIX = "manage-submissions-ticket-"

/** Test tag prefix for a whole card, keyed by the submission id. */
const val MANAGE_SUBMISSIONS_CARD_TAG_PREFIX = "manage-submissions-card-"

/** Test tag for the single filter action in the top action bar. */
const val MANAGE_SUBMISSIONS_FILTER_TAG = "manage-submissions-filter"

/** Test tag for the area picker's search field. */
const val MANAGE_SUBMISSIONS_AREA_SEARCH_TAG = "manage-submissions-area-search"

/** Test tag for the area filter's add button. */
const val MANAGE_SUBMISSIONS_AREA_ADD_TAG = "manage-submissions-area-add"

/** Test tag prefix for a selected area chip, keyed by the area id. */
const val MANAGE_SUBMISSIONS_AREA_CHIP_TAG_PREFIX = "manage-submissions-area-chip-"

/** Test tag prefix for an area picker option, keyed by the area id. */
const val MANAGE_SUBMISSIONS_AREA_OPTION_TAG_PREFIX = "manage-submissions-area-option-"

/** Test tag prefix for a date filter option, keyed by the option name. */
const val MANAGE_SUBMISSIONS_DATE_OPTION_TAG_PREFIX = "manage-submissions-date-option-"

/** Test tag prefix for an origin filter option, keyed by the origin name. */
const val MANAGE_SUBMISSIONS_ORIGIN_OPTION_TAG_PREFIX = "manage-submissions-origin-option-"

/** The origins offered by the origin filter. */
val MANAGE_SUBMISSION_ORIGINS = listOf("user", "square", "btcmap-website")

/**
 * The window width at or above which the list splits off a map pane, matching
 * the my-events and my-submissions screens.
 */
private val MANAGE_SUBMISSIONS_WIDE_LAYOUT_WIDTH = 840.dp

/** The width of the card rail beside the map on a wide window. */
private val MANAGE_SUBMISSIONS_LIST_PANE_WIDTH = 400.dp

/** The banner's width-to-height ratio, proportional on a tablet-sized card. */
private const val MANAGE_SUBMISSION_CARD_MAP_ASPECT = 2.5f

/** The date filter's options; [days] is the lookback window, or null when off. */
enum class ManageSubmissionDateFilter(val days: Int?) {
    Off(null),
    OneDay(1),
    SevenDays(7),
    ThirtyDays(30),
}

/** One area the area filter can narrow the list to, with its parsed geometry. */
data class ManageSubmissionAreaUi(
    val id: Long,
    val name: String,
    val geometry: AreaGeometry,
)

/** The manage-submissions filter selections; all off by default. */
data class ManageSubmissionFilters(
    val date: ManageSubmissionDateFilter = ManageSubmissionDateFilter.Off,
    /** Empty means off; otherwise submissions must fall inside any selected area. */
    val areaIds: Set<Long> = emptySet(),
    /** Null means off; otherwise only this origin is shown. */
    val origin: String? = null,
)

/** The hoisted state shared by the top-bar filter actions and the list. */
class ManageSubmissionsFilterState(
    initial: ManageSubmissionFilters = ManageSubmissionFilters(),
) {
    var filters by mutableStateOf(initial)
    var areas by mutableStateOf<List<ManageSubmissionAreaUi>>(emptyList())
}

/** Loads the selectable areas for the area filter and remembers the filter state. */
@Composable
fun rememberManageSubmissionsFilterState(
    loadAreas: suspend () -> List<ManageSubmissionAreaUi> = { emptyList() },
): ManageSubmissionsFilterState {
    val state = remember { ManageSubmissionsFilterState() }
    LaunchedEffect(Unit) {
        try {
            state.areas = loadAreas().sortedBy { it.name.lowercase() }
        } catch (t: Throwable) {
            t.rethrowIfCancellation()
        }
    }
    return state
}

/** One open place submission on the moderation screen. */
data class ManageSubmissionUi(
    val id: Long,
    /** The source origin, e.g. `user` or `square`. */
    val origin: String,
    val name: String,
    /** The API's OSM-style category token, e.g. `cafe`. */
    val category: String,
    val lat: Double,
    val lon: Double,
    /** The RFC 3339 timestamp the submission was created at, formatted by the host. */
    val createdAt: String,
    /** The review issue's URL, or null while no ticket has been created. */
    val ticketUrl: String? = null,
)

/** The manage-submissions screen's strings, so the screen stays resource-free. */
data class ManageSubmissionsLabels(
    val empty: String,
    val failed: String,
    val retry: String,
    /** Formats a submission's creation timestamp for display. */
    val date: (String) -> String,
    /** The action that opens a submission's review ticket. */
    val viewTicket: String,
    val filterTitle: String,
    val filterDate: String,
    val filterArea: String,
    val filterOrigin: String,
    val filterOff: String,
    val filterOneDay: String,
    val filterSevenDays: String,
    val filterThirtyDays: String,
    val filterClear: String,
    val filterDone: String,
    val areaSearch: String,
    val areaNoMatches: String,
    val add: String,
    /** The accessible label for removing a selected area chip. */
    val removeArea: (String) -> String,
    val earth: String,
)

/**
 * The "manage submissions" screen: every open, non-revoked place submission
 * across all origins, newest updated first, each a card with its category,
 * source, date and an optional review-ticket link. It is reached from the
 * admin settings panel.
 *
 * The host renders three independent filters in its top action bar — a date
 * lookback (1, 7 or 30 days), any number of areas, and one origin, all off by
 * default — through [ManageSubmissionsFilterActions], sharing
 * [ManageSubmissionsFilterState] with this screen. The filtered list feeds both
 * the cards and the map.
 *
 * Below [MANAGE_SUBMISSIONS_WIDE_LAYOUT_WIDTH] the cards sit in one column,
 * each with a map banner; above it the screen splits into a card rail beside
 * [overviewMap], which plots the submissions on one map and follows the card
 * selection. The rail drops the banners then, since the pane already shows
 * where the places are. Picking a card leaves only that submission's pin on the
 * map, and a click on the map drops the selection and restores the opening
 * view.
 *
 * The list is loaded through [load], so the host owns the API call and the
 * screen stays testable. [map] renders the per-submission banner and
 * [overviewMap] the wide layout's map pane; the host supplies both so a test
 * can render the list without a GPU. The screen carries no title of its own:
 * the host shows "Manage submissions" in its own bar, and its back affordance
 * leaves this screen.
 */
@Composable
fun ManageSubmissionsScreen(
    labels: ManageSubmissionsLabels,
    load: suspend () -> List<ManageSubmissionUi>,
    modifier: Modifier = Modifier,
    filterState: ManageSubmissionsFilterState? = null,
    map: @Composable (submission: ManageSubmissionUi, modifier: Modifier) -> Unit = { _, _ -> },
    overviewMap: @Composable (
        submissions: List<ManageSubmissionUi>,
        fitSubmissions: List<ManageSubmissionUi>,
        selectedId: Long?,
        onSelect: (Long) -> Unit,
        onDeselect: () -> Unit,
        modifier: Modifier,
    ) -> Unit = { _, _, _, _, _, _ -> },
    onOpenTicket: (String) -> Unit = {},
) {
    val state = filterState ?: rememberManageSubmissionsFilterState()
    var loaded by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableStateOf(0) }
    var submissions by remember { mutableStateOf<List<ManageSubmissionUi>>(emptyList()) }
    var selectedId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(reloadKey) {
        failed = false
        loaded = false
        selectedId = null
        try {
            submissions = load()
        } catch (t: Throwable) {
            t.rethrowIfCancellation()
            failed = true
        } finally {
            loaded = true
        }
    }

    val filters = state.filters
    val areas = state.areas
    val filtered = remember(submissions, areas, filters) {
        filterManageSubmissions(submissions, areas, filters, Clock.System.now())
    }

    LaunchedEffect(filters) { selectedId = null }

    Box(modifier = modifier.fillMaxSize()) {
        when {
            !loaded -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }

            failed -> ManageSubmissionsStateMessage(
                icon = "error",
                text = labels.failed,
                modifier = Modifier.fillMaxSize(),
                action = {
                    TextButton(onClick = { reloadKey++ }) { Text(labels.retry) }
                },
            )

            else -> BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    // Remembered outside the branches, so dragging a window across
                    // the breakpoint keeps the list's scroll position.
                    val listState = rememberLazyListState()
                    val selected = filtered.firstOrNull { it.id == selectedId }
                    val paneSubmissions = selected?.let { listOf(it) } ?: filtered

                    LaunchedEffect(selected?.id) {
                        val id = selected?.id ?: return@LaunchedEffect
                        val index = filtered.indexOfFirst { it.id == id }
                        if (index < 0) return@LaunchedEffect
                        if (listState.layoutInfo.visibleItemsInfo.none { it.index == index }) {
                            listState.animateScrollToItem(index)
                        }
                    }

                    if (maxWidth >= MANAGE_SUBMISSIONS_WIDE_LAYOUT_WIDTH) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            Column(
                                modifier = Modifier
                                    .width(MANAGE_SUBMISSIONS_LIST_PANE_WIDTH)
                                    .fillMaxHeight(),
                            ) {
                                if (filtered.isEmpty()) {
                                    ManageSubmissionsStateMessage(
                                        icon = "storefront",
                                        text = labels.empty,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    ManageSubmissionsList(
                                        submissions = filtered,
                                        labels = labels,
                                        listState = listState,
                                        showMaps = false,
                                        selectedId = selected?.id,
                                        onSelect = { selectedId = it },
                                        map = map,
                                        onOpenTicket = onOpenTicket,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                            VerticalDivider(modifier = Modifier.fillMaxHeight())
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                overviewMap(
                                    paneSubmissions,
                                    filtered,
                                    selected?.id,
                                    { selectedId = it },
                                    { selectedId = null },
                                    Modifier.fillMaxSize(),
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .widthIn(max = CONTENT_MAX_WIDTH)
                                .fillMaxWidth()
                                .fillMaxHeight(),
                        ) {
                            if (filtered.isEmpty()) {
                                ManageSubmissionsStateMessage(
                                    icon = "storefront",
                                    text = labels.empty,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                ManageSubmissionsList(
                                    submissions = filtered,
                                    labels = labels,
                                    listState = listState,
                                    showMaps = true,
                                    selectedId = null,
                                    onSelect = null,
                                    map = map,
                                    onOpenTicket = onOpenTicket,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

@Composable
fun ManageSubmissionsFilterActions(
    state: ManageSubmissionsFilterState,
    labels: ManageSubmissionsLabels,
    modifier: Modifier = Modifier,
) {
    var dialogOpen by remember { mutableStateOf(false) }
    val filters = state.filters
    val active = filters.date != ManageSubmissionDateFilter.Off ||
        filters.areaIds.isNotEmpty() ||
        filters.origin != null

    IconButton(
        onClick = { dialogOpen = true },
        modifier = modifier.testTag(MANAGE_SUBMISSIONS_FILTER_TAG),
    ) {
        MaterialSymbol(
            glyph = "filter_alt",
            contentDescription = labels.filterTitle,
            tint = if (active) {
                MaterialTheme.colorScheme.primary
            } else {
                LocalContentColor.current
            },
        )
    }

    if (dialogOpen) {
        ManageSubmissionsFilterDialog(
            state = state,
            labels = labels,
            onDismiss = { dialogOpen = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManageSubmissionsFilterDialog(
    state: ManageSubmissionsFilterState,
    labels: ManageSubmissionsLabels,
    onDismiss: () -> Unit,
) {
    var areaPickerOpen by remember { mutableStateOf(false) }
    val filters = state.filters
    val selectedAreas = state.areas.filter { it.id in filters.areaIds }

    if (areaPickerOpen) {
        ManageSubmissionAreaSearchDialog(
            labels = labels,
            areas = state.areas,
            selectedIds = filters.areaIds,
            onSelectionChange = { state.filters = state.filters.copy(areaIds = it) },
            onDismiss = { areaPickerOpen = false },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(labels.filterTitle) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                FilterSectionHeader(labels.filterDate)
                ManageSubmissionDateFilter.entries.forEach { option ->
                    FilterRadioRow(
                        label = dateFilterOptionLabel(labels, option),
                        selected = filters.date == option,
                        onClick = { state.filters = state.filters.copy(date = option) },
                        modifier = Modifier.testTag(
                            MANAGE_SUBMISSIONS_DATE_OPTION_TAG_PREFIX + option.name,
                        ),
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                FilterSectionHeader(labels.filterOrigin)
                FilterRadioRow(
                    label = labels.filterOff,
                    selected = filters.origin == null,
                    onClick = { state.filters = state.filters.copy(origin = null) },
                    modifier = Modifier.testTag(
                        MANAGE_SUBMISSIONS_ORIGIN_OPTION_TAG_PREFIX + "off",
                    ),
                )
                MANAGE_SUBMISSION_ORIGINS.forEach { origin ->
                    FilterRadioRow(
                        label = origin,
                        selected = filters.origin == origin,
                        onClick = { state.filters = state.filters.copy(origin = origin) },
                        modifier = Modifier.testTag(
                            MANAGE_SUBMISSIONS_ORIGIN_OPTION_TAG_PREFIX + origin,
                        ),
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                FilterSectionHeader(labels.filterArea)
                Spacer(Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    selectedAreas.forEach { area ->
                        FilterChip(
                            selected = true,
                            onClick = {
                                state.filters = state.filters.copy(
                                    areaIds = filters.areaIds - area.id,
                                )
                            },
                            label = { Text(area.name) },
                            trailingIcon = {
                                MaterialSymbol(
                                    glyph = "close",
                                    contentDescription = labels.removeArea(area.name),
                                )
                            },
                            modifier = Modifier.testTag(
                                MANAGE_SUBMISSIONS_AREA_CHIP_TAG_PREFIX + area.id,
                            ),
                        )
                    }
                    AssistChip(
                        onClick = { areaPickerOpen = true },
                        label = { Text(labels.add) },
                        leadingIcon = {
                            MaterialSymbol(glyph = "add", contentDescription = null)
                        },
                        modifier = Modifier.testTag(MANAGE_SUBMISSIONS_AREA_ADD_TAG),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(labels.filterDone)
            }
        },
        dismissButton = {
            TextButton(
                onClick = { state.filters = ManageSubmissionFilters() },
            ) {
                Text(labels.filterClear)
            }
        },
    )
}

@Composable
private fun ManageSubmissionAreaSearchDialog(
    labels: ManageSubmissionsLabels,
    areas: List<ManageSubmissionAreaUi>,
    selectedIds: Set<Long>,
    onSelectionChange: (Set<Long>) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val matches = remember(areas, query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            areas
        } else {
            areas.filter { it.name.contains(trimmed, ignoreCase = true) }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(labels.filterArea) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    leadingIcon = {
                        MaterialSymbol(glyph = "search", contentDescription = null)
                    },
                    placeholder = { Text(labels.areaSearch) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(MANAGE_SUBMISSIONS_AREA_SEARCH_TAG),
                )
                Spacer(Modifier.height(8.dp))
                if (matches.isEmpty()) {
                    Text(
                        text = labels.areaNoMatches,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                    ) {
                        items(matches, key = { it.id }) { area ->
                            val checked = area.id in selectedIds
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .toggleable(
                                        value = checked,
                                        role = Role.Checkbox,
                                        onValueChange = { on ->
                                            onSelectionChange(
                                                if (on) selectedIds + area.id else selectedIds - area.id,
                                            )
                                        },
                                    )
                                    .testTag(
                                        MANAGE_SUBMISSIONS_AREA_OPTION_TAG_PREFIX + area.id,
                                    )
                                    .padding(vertical = 4.dp),
                            ) {
                                Checkbox(checked = checked, onCheckedChange = null)
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = area.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(labels.filterDone)
            }
        },
        dismissButton = {
            TextButton(onClick = { onSelectionChange(emptySet()) }) {
                Text(labels.filterClear)
            }
        },
    )
}

@Composable
private fun FilterSectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
    )
}

@Composable
private fun FilterRadioRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(vertical = 4.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
    }
}

/**
 * The host's action-bar title: [title] alone while every filter is off, or with
 * the active filters summarised in parentheses, e.g.
 * "Manage submissions (1 day, square, France)".
 */
fun manageSubmissionsActionBarTitle(
    title: String,
    labels: ManageSubmissionsLabels,
    state: ManageSubmissionsFilterState,
): String {
    val filters = state.filters
    val parts = buildList {
        if (filters.date != ManageSubmissionDateFilter.Off) {
            add(dateFilterOptionLabel(labels, filters.date))
        }
        filters.origin?.let { add(it) }
        if (filters.areaIds.isNotEmpty()) {
            state.areas
                .filter { it.id in filters.areaIds }
                .forEach { add(it.name) }
        }
    }
    return if (parts.isEmpty()) title else "$title (${parts.joinToString(", ")})"
}

private fun dateFilterOptionLabel(
    labels: ManageSubmissionsLabels,
    option: ManageSubmissionDateFilter,
): String = when (option) {
    ManageSubmissionDateFilter.Off -> labels.filterOff
    ManageSubmissionDateFilter.OneDay -> labels.filterOneDay
    ManageSubmissionDateFilter.SevenDays -> labels.filterSevenDays
    ManageSubmissionDateFilter.ThirtyDays -> labels.filterThirtyDays
}

/**
 * Applies the action-bar filters to [submissions]. A date filter keeps rows
 * created within the selected lookback window, an area filter keeps rows inside
 * any selected area, and an origin filter keeps only the selected source.
 */
internal fun filterManageSubmissions(
    submissions: List<ManageSubmissionUi>,
    areas: List<ManageSubmissionAreaUi>,
    filters: ManageSubmissionFilters,
    now: Instant = Clock.System.now(),
): List<ManageSubmissionUi> {
    val cutoff = filters.date.days?.let { now - it.days }
    val selectedAreas = if (filters.areaIds.isEmpty()) {
        emptyList()
    } else {
        areas.filter { it.id in filters.areaIds }
    }

    return submissions.filter { submission ->
        if (cutoff != null) {
            val createdAt = submission.createdAt.toInstantOrNull()
            if (createdAt == null || createdAt < cutoff) return@filter false
        }
        if (filters.areaIds.isNotEmpty() &&
            selectedAreas.none { it.geometry.contains(submission.lat, submission.lon) }
        ) {
            return@filter false
        }
        if (filters.origin != null && submission.origin != filters.origin) {
            return@filter false
        }
        true
    }
}

/** The cards themselves, shared by the single-column and the rail layouts. */
@Composable
private fun ManageSubmissionsList(
    submissions: List<ManageSubmissionUi>,
    labels: ManageSubmissionsLabels,
    listState: LazyListState,
    showMaps: Boolean,
    selectedId: Long?,
    onSelect: ((Long) -> Unit)?,
    map: @Composable (submission: ManageSubmissionUi, modifier: Modifier) -> Unit,
    onOpenTicket: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(
            start = 16.dp,
            top = 0.dp,
            end = 16.dp,
            bottom = 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier,
    ) {
        items(submissions, key = { it.id }) { submission ->
            ManageSubmissionCard(
                submission = submission,
                labels = labels,
                selected = submission.id == selectedId,
                showMap = showMaps,
                onClick = onSelect?.let { select -> { select(submission.id) } },
                map = map,
                onOpenTicket = onOpenTicket,
            )
        }
    }
}

@Composable
private fun ManageSubmissionCard(
    submission: ManageSubmissionUi,
    labels: ManageSubmissionsLabels,
    selected: Boolean,
    showMap: Boolean,
    /** Selects the card in the wide layout's map pane, or null on narrow windows. */
    onClick: (() -> Unit)?,
    map: @Composable (submission: ManageSubmissionUi, modifier: Modifier) -> Unit,
    onOpenTicket: (String) -> Unit,
) {
    SubmissionCardShell(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.testTag(MANAGE_SUBMISSIONS_CARD_TAG_PREFIX + submission.id),
    ) {
        if (showMap) {
            // Full-width map banner; the card clips it to its rounded corners.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(MANAGE_SUBMISSION_CARD_MAP_ASPECT)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                map(submission, Modifier.fillMaxSize())
            }
        }

        // One list-item row, like a my-events card: the name and meta line on
        // the start, the optional ticket action on the end.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 16.dp,
                    top = 12.dp,
                    end = if (submission.ticketUrl != null) 4.dp else 16.dp,
                    bottom = 12.dp,
                ),
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 4.dp)) {
                Text(
                    text = submission.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = manageSubmissionMetaText(submission, labels)
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            submission.ticketUrl?.let { ticketUrl ->
                IconButton(
                    onClick = { onOpenTicket(ticketUrl) },
                    modifier = Modifier.testTag(MANAGE_SUBMISSIONS_TICKET_TAG_PREFIX + submission.id),
                ) {
                    MaterialSymbol(
                        glyph = "open_in_new",
                        contentDescription = labels.viewTicket,
                    )
                }
            }
        }
    }
}

/** The category, source origin and submission date shown under a card's name. */
internal fun manageSubmissionMetaText(
    submission: ManageSubmissionUi,
    labels: ManageSubmissionsLabels,
): String = listOfNotNull(
    submission.category.replace('_', ' ').trim().takeIf { it.isNotEmpty() },
    submission.origin.takeIf { it.isNotBlank() },
    labels.date(submission.createdAt),
).joinToString(" · ")

/** One centred state: a symbol over a message and, for a failure, a retry action. */
@Composable
private fun ManageSubmissionsStateMessage(
    icon: String,
    text: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier.fillMaxSize().padding(24.dp),
    ) {
        MaterialSymbol(
            glyph = icon,
            contentDescription = null,
            size = 48.sp,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        action?.let {
            Spacer(modifier = Modifier.height(8.dp))
            it()
        }
    }
}
