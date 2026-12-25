package org.btcmap.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.btcmap.util.rethrowIfCancellation

/** Test tag so a test can retry a failed load. */
const val MY_SUBMISSIONS_RETRY_TAG = "my-submissions-retry"

/** Test tag prefix for a whole card, keyed by the submission id. */
const val MY_SUBMISSIONS_CARD_TAG_PREFIX = "my-submissions-card-"

/** Test tag prefix for a card's action overflow button, keyed by the submission id. */
const val MY_SUBMISSIONS_MENU_TAG_PREFIX = "my-submissions-menu-"

/** Test tag prefix for a card's view-ticket action, keyed by the submission id. */
const val MY_SUBMISSIONS_TICKET_TAG_PREFIX = "my-submissions-ticket-"

/**
 * The window width at or above which the list splits off a map pane, matching
 * the my-events screen.
 */
private val MY_SUBMISSIONS_WIDE_LAYOUT_WIDTH = 840.dp

/** The width of the card rail beside the map on a wide window. */
private val MY_SUBMISSIONS_LIST_PANE_WIDTH = 400.dp

/** The banner's width-to-height ratio, proportional on a tablet-sized card. */
private const val SUBMISSION_CARD_MAP_ASPECT = 2.5f

/** A submitted place's review state, as the API reports it. */
enum class MySubmissionStatus {
    Pending,
    Closed,
    Revoked;

    companion object {
        /**
         * Derives the state from the submission's fields: a revoked row wins
         * over a closed one, and an open row is still pending review.
         */
        fun fromSubmission(closedAt: String?, revoked: Boolean): MySubmissionStatus = when {
            revoked -> Revoked
            closedAt != null -> Closed
            else -> Pending
        }
    }
}

/** One of the signed-in user's submitted places, as the list renders it. */
data class MySubmissionUi(
    val id: Long,
    val lat: Double,
    val lon: Double,
    val name: String,
    /** The API's OSM-style category token, e.g. `cafe`. */
    val category: String,
    /** The RFC 3339 timestamp the submission was created at. */
    val createdAt: String,
    val status: MySubmissionStatus,
    /** The review issue's URL, or null while no ticket has been created. */
    val ticketUrl: String? = null,
)

/** The my-submissions screen's strings, so it stays resource-free. */
data class MySubmissionsLabels(
    val empty: String,
    val failed: String,
    val retry: String,
    val statusPending: String,
    val statusClosed: String,
    val statusRevoked: String,
    /** Formats a submission's creation timestamp for display. */
    val date: (String) -> String,
    /** The action that opens a submission's review ticket when it has one. */
    val viewTicket: String,
    /** The action overflow's content description. */
    val moreActions: String,
)

/**
 * The places the signed-in user has submitted, newest first, each a card with
 * its category, date and review status. The list is loaded through [load], so
 * the host owns the API call and the screen stays testable. The screen carries
 * no title of its own: the host shows "My submissions" in its own title bar,
 * and its back affordance leaves this screen.
 *
 * Below [MY_SUBMISSIONS_WIDE_LAYOUT_WIDTH] the cards sit in one column, each
 * with a map banner; above it the screen splits into a card rail beside
 * [overviewMap], which plots the submissions on one map and follows the card
 * selection. The rail drops the banners then, since the pane already shows where
 * the places are. Picking a card leaves only that submission's pin on the map,
 * and a click on the map drops the selection and restores the opening view.
 *
 * A submission with a review ticket gets an action overflow whose only item
 * opens [onOpenTicket] with the ticket URL. [map] renders the per-submission
 * banner and [overviewMap] the wide layout's map pane; the host supplies both
 * so a test can render the list without a GPU.
 */
@Composable
fun MySubmissionsScreen(
    labels: MySubmissionsLabels,
    load: suspend () -> List<MySubmissionUi>,
    modifier: Modifier = Modifier,
    /** Opens a submission's review ticket URL in the host's browser. */
    onOpenTicket: (String) -> Unit = {},
    map: @Composable (submission: MySubmissionUi, modifier: Modifier) -> Unit = { _, _ -> },
    overviewMap: @Composable (
        submissions: List<MySubmissionUi>,
        fitSubmissions: List<MySubmissionUi>,
        selectedId: Long?,
        onSelect: (Long) -> Unit,
        onDeselect: () -> Unit,
        modifier: Modifier,
    ) -> Unit = { _, _, _, _, _, _ -> },
) {
    var loaded by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var submissions by remember { mutableStateOf<List<MySubmissionUi>>(emptyList()) }
    var selectedId by remember { mutableStateOf<Long?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun reload() {
        loadError = null
        try {
            submissions = load()
        } catch (t: Throwable) {
            t.rethrowIfCancellation()
            loadError = t.message ?: t.toString()
        } finally {
            loaded = true
        }
    }

    LaunchedEffect(Unit) { reload() }

    val error = loadError
    when {
        !loaded -> Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        error != null -> MySubmissionsErrorState(
            message = labels.failed,
            retry = labels.retry,
            onRetry = { scope.launch { reload() } },
            modifier = modifier,
        )

        else -> BoxWithConstraints(modifier = modifier.fillMaxSize()) {
            // Remembered outside the branches, so dragging a window across the
            // breakpoint keeps the list's scroll position.
            val listState = rememberLazyListState()
            val selected = submissions.firstOrNull { it.id == selectedId }
            // The pane plots every submission, or only the single card the user
            // picked, and frames every submission when nothing is selected.
            val paneSubmissions = selected?.let { listOf(it) } ?: submissions

            LaunchedEffect(selected?.id) {
                val id = selected?.id ?: return@LaunchedEffect
                val index = submissions.indexOfFirst { it.id == id }
                if (index < 0) return@LaunchedEffect
                if (listState.layoutInfo.visibleItemsInfo.none { it.index == index }) {
                    listState.animateScrollToItem(index)
                }
            }

            if (maxWidth >= MY_SUBMISSIONS_WIDE_LAYOUT_WIDTH) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .width(MY_SUBMISSIONS_LIST_PANE_WIDTH)
                            .fillMaxHeight(),
                    ) {
                        if (submissions.isEmpty()) {
                            MySubmissionsEmptyState(
                                message = labels.empty,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            MySubmissionsList(
                                submissions = submissions,
                                labels = labels,
                                listState = listState,
                                showMaps = false,
                                selectedId = selected?.id,
                                onSelect = { selectedId = it },
                                onOpenTicket = onOpenTicket,
                                map = map,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    VerticalDivider(modifier = Modifier.fillMaxHeight())
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        overviewMap(
                            paneSubmissions,
                            submissions,
                            selected?.id,
                            { selectedId = it },
                            { selectedId = null },
                            Modifier.fillMaxSize(),
                        )
                    }
                }
            } else {
                // One column, capped and centred so a tablet-sized window does
                // not stretch the cards edge to edge.
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .widthIn(max = CONTENT_MAX_WIDTH)
                        .fillMaxWidth()
                        .fillMaxHeight(),
                ) {
                    if (submissions.isEmpty()) {
                        MySubmissionsEmptyState(
                            message = labels.empty,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        MySubmissionsList(
                            submissions = submissions,
                            labels = labels,
                            listState = listState,
                            showMaps = true,
                            selectedId = null,
                            onSelect = null,
                            onOpenTicket = onOpenTicket,
                            map = map,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
}

/** The cards themselves, shared by the single-column and the rail layouts. */
@Composable
private fun MySubmissionsList(
    submissions: List<MySubmissionUi>,
    labels: MySubmissionsLabels,
    listState: LazyListState,
    showMaps: Boolean,
    selectedId: Long?,
    onSelect: ((Long) -> Unit)?,
    onOpenTicket: (String) -> Unit,
    map: @Composable (submission: MySubmissionUi, modifier: Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier,
    ) {
        items(submissions, key = { it.id }) { submission ->
            MySubmissionCard(
                submission = submission,
                labels = labels,
                selected = submission.id == selectedId,
                showMap = showMaps,
                onClick = onSelect?.let { select -> { select(submission.id) } },
                onOpenTicket = onOpenTicket,
                map = map,
            )
        }
    }
}

@Composable
private fun MySubmissionCard(
    submission: MySubmissionUi,
    labels: MySubmissionsLabels,
    selected: Boolean,
    showMap: Boolean,
    /** Selects the card in the wide layout's map pane, or null on narrow windows. */
    onClick: (() -> Unit)?,
    onOpenTicket: (String) -> Unit,
    map: @Composable (submission: MySubmissionUi, modifier: Modifier) -> Unit,
) {
    SubmissionCardShell(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.testTag(MY_SUBMISSIONS_CARD_TAG_PREFIX + submission.id),
    ) {
        if (showMap) {
            // Full-width map banner; the card clips it to its rounded corners.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(SUBMISSION_CARD_MAP_ASPECT)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                map(submission, Modifier.fillMaxSize())
            }
        }

        // One list-item row, like a my-events card: the name and meta line on
        // the start, the review state and an action overflow on the end.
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
                val meta = submissionMetaText(submission, labels)
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            SubmissionStatusPill(status = submission.status, labels = labels)
            submission.ticketUrl?.let { ticketUrl ->
                Spacer(Modifier.width(8.dp))
                SubmissionActionMenu(
                    submission = submission,
                    labels = labels,
                    onViewTicket = { onOpenTicket(ticketUrl) },
                )
            }
        }
    }
}

/** The category and submission date shown under a card's name. */
internal fun submissionMetaText(
    submission: MySubmissionUi,
    labels: MySubmissionsLabels,
): String = listOfNotNull(
    submission.category.replace('_', ' ').trim().takeIf { it.isNotEmpty() },
    labels.date(submission.createdAt),
).joinToString(" · ")

/** The card's overflow: the view-ticket action behind one menu button. */
@Composable
private fun SubmissionActionMenu(
    submission: MySubmissionUi,
    labels: MySubmissionsLabels,
    onViewTicket: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }

    Box {
        IconButton(
            onClick = { menuOpen = true },
            modifier = Modifier.testTag(MY_SUBMISSIONS_MENU_TAG_PREFIX + submission.id),
        ) {
            MaterialSymbol(
                glyph = "more_vert",
                contentDescription = labels.moreActions,
            )
        }
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
        ) {
            DropdownMenuItem(
                text = { Text(labels.viewTicket) },
                leadingIcon = {
                    MaterialSymbol(glyph = "confirmation_number", contentDescription = null)
                },
                onClick = {
                    menuOpen = false
                    onViewTicket()
                },
                modifier = Modifier.testTag(MY_SUBMISSIONS_TICKET_TAG_PREFIX + submission.id),
            )
        }
    }
}

/**
 * The card's frame: outlined, tinted on hover with a mouse and in the primary
 * container when it is the selected submission, and clickable only where the
 * card is a map-pane selection target.
 */
@Composable
internal fun SubmissionCardShell(
    selected: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val colors = CardDefaults.outlinedCardColors(
        containerColor = when {
            selected -> MaterialTheme.colorScheme.secondaryContainer
            hovered -> MaterialTheme.colorScheme.surfaceVariant
            else -> MaterialTheme.colorScheme.surface
        },
    )
    val border = if (selected) {
        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    } else {
        CardDefaults.outlinedCardBorder()
    }

    if (onClick != null) {
        OutlinedCard(
            onClick = onClick,
            interactionSource = interaction,
            colors = colors,
            border = border,
            modifier = modifier.fillMaxWidth(),
            content = content,
        )
    } else {
        OutlinedCard(
            colors = colors,
            border = border,
            modifier = modifier.fillMaxWidth(),
            content = content,
        )
    }
}

/** The review state as a tonal pill, matching the my-events status pills. */
@Composable
private fun SubmissionStatusPill(
    status: MySubmissionStatus,
    labels: MySubmissionsLabels,
    modifier: Modifier = Modifier,
) {
    val container = when (status) {
        MySubmissionStatus.Pending -> MaterialTheme.colorScheme.tertiaryContainer
        MySubmissionStatus.Closed -> MaterialTheme.colorScheme.primaryContainer
        MySubmissionStatus.Revoked -> MaterialTheme.colorScheme.errorContainer
    }
    val content = when (status) {
        MySubmissionStatus.Pending -> MaterialTheme.colorScheme.onTertiaryContainer
        MySubmissionStatus.Closed -> MaterialTheme.colorScheme.onPrimaryContainer
        MySubmissionStatus.Revoked -> MaterialTheme.colorScheme.onErrorContainer
    }

    Surface(
        color = container,
        contentColor = content,
        shape = RoundedCornerShape(percent = 50),
        modifier = modifier,
    ) {
        Text(
            text = submissionStatusLabel(status, labels),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun MySubmissionsEmptyState(message: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 32.dp),
        ) {
            MaterialSymbol(
                glyph = "storefront",
                contentDescription = null,
                size = 48.sp,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Composable
private fun MySubmissionsErrorState(
    message: String,
    retry: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 32.dp),
        ) {
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
            TextButton(
                onClick = onRetry,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .testTag(MY_SUBMISSIONS_RETRY_TAG),
            ) {
                Text(retry)
            }
        }
    }
}

private fun submissionStatusLabel(
    status: MySubmissionStatus,
    labels: MySubmissionsLabels,
): String = when (status) {
    MySubmissionStatus.Pending -> labels.statusPending
    MySubmissionStatus.Closed -> labels.statusClosed
    MySubmissionStatus.Revoked -> labels.statusRevoked
}
