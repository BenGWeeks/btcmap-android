package org.btcmap.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.btcmap.api.ActivityFeedItem
import org.btcmap.feed.feedKey
import org.btcmap.util.rethrowIfCancellation

/** Test tag on the tappable retry shown after a failed load. */
const val FEED_RETRY_TAG = "feed-retry"

/** One activity feed row. */
data class ActivityFeedRow(
    val key: String,
    val type: String,
    val day: String,
    val icon: String,
    val placeName: String,
    val subtitle: String,
    val date: String,
)

sealed interface ActivityFeedState {
    data object Loading : ActivityFeedState

    /** Nothing to show: either genuinely empty, or a failure when [retryable]. */
    data class Empty(val message: String, val retryable: Boolean) : ActivityFeedState

    data class Content(val rows: List<ActivityFeedRow>) : ActivityFeedState
}

/**
 * The activity feed's load and state machine: it runs [load] whenever
 * [reloadKey] changes or the retry is tapped, maps the items with [toRow] and
 * renders [ActivityFeedScreen]. An empty result shows [emptyMessage] (not
 * retryable); a thrown load shows [errorMessage] as retryable. Tapping a row
 * resolves its [ActivityFeedItem] back and calls [onItemClick].
 */
@Composable
fun ActivityFeedPage(
    load: suspend () -> List<ActivityFeedItem>,
    toRow: (ActivityFeedItem) -> ActivityFeedRow,
    emptyMessage: () -> String,
    errorMessage: String,
    onItemClick: (ActivityFeedItem) -> Unit,
    reloadKey: Int = 0,
    kinds: Map<String, String> = emptyMap(),
    emptyAction: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var state by remember { mutableStateOf<ActivityFeedState>(ActivityFeedState.Loading) }
    var itemsByKey by remember { mutableStateOf<Map<String, ActivityFeedItem>>(emptyMap()) }
    var retryKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloadKey, retryKey) {
        state = ActivityFeedState.Loading
        try {
            val items = load()
            itemsByKey = items.associateBy { it.feedKey() }
            state = if (items.isEmpty()) {
                ActivityFeedState.Empty(emptyMessage(), retryable = false)
            } else {
                ActivityFeedState.Content(items.map(toRow))
            }
        } catch (e: Throwable) {
            e.rethrowIfCancellation()
            state = ActivityFeedState.Empty(errorMessage, retryable = true)
        }
    }

    ActivityFeedScreen(
        state = state,
        kinds = kinds,
        emptyAction = emptyAction,
        onItemClick = { key -> itemsByKey[key]?.let(onItemClick) },
        onRetry = { retryKey++ },
        modifier = modifier,
    )
}

@Composable
fun ActivityFeedScreen(
    state: ActivityFeedState,
    onItemClick: (key: String) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    kinds: Map<String, String> = emptyMap(),
    emptyAction: (@Composable () -> Unit)? = null,
) {
    Box(modifier.fillMaxSize()) {
        when (state) {
            ActivityFeedState.Loading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            is ActivityFeedState.Empty -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
            ) {
                MaterialSymbol(
                    if (state.retryable) "refresh" else "vital_signs",
                    contentDescription = null,
                    tint = feedAccent,
                    modifier = Modifier.background(feedAccent.copy(alpha = 0.1f), CircleShape).padding(16.dp),
                )
                Text(
                    text = state.message,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    modifier = if (state.retryable) {
                        Modifier.clickable(onClick = onRetry).testTag(FEED_RETRY_TAG).padding(12.dp)
                    } else Modifier,
                )
                if (!state.retryable) emptyAction?.invoke()
            }
            is ActivityFeedState.Content -> ActivityTimeline(state.rows, kinds, onItemClick)
        }
    }
}

internal val feedAccent: Color
    @Composable get() = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) Color(0xFF86DFDF) else Color(0xFF006E7E)

@Composable
private fun ActivityTimeline(
    rows: List<ActivityFeedRow>,
    kinds: Map<String, String>,
    onItemClick: (String) -> Unit,
) {
    var selected by remember(rows) { mutableStateOf("") }
    val counts = remember(rows) { rows.groupingBy { it.type }.eachCount() }
    val groups = remember(rows, selected) {
        rows.filter { selected.isEmpty() || it.type == selected }.groupBy { it.day }
    }
    Column {
        if (counts.size > 1 && kinds.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
            ) {
                items(kinds.keys.filter { it.isEmpty() || it in counts }) { type ->
                    FilterChip(
                        selected = selected == type,
                        onClick = { selected = type },
                        label = { Text("${kinds.getValue(type)}  ${counts[type] ?: rows.size}") },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = feedAccent,
                            selectedLabelColor = MaterialTheme.colorScheme.surface,
                        ),
                    )
                }
            }
        }
        key(selected) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                groups.forEach { (day, events) ->
                    item {
                        Text(
                            day,
                            style = MaterialTheme.typography.labelLarge,
                            color = feedAccent,
                            modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 6.dp),
                        )
                    }
                    items(events, key = { it.key }) { row ->
                        ActivityFeedItemRow(row) { onItemClick(row.key) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityFeedItemRow(row: ActivityFeedRow, onClick: () -> Unit) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val accent = when (row.type) {
        ActivityFeedItem.TYPE_PLACE_BOOSTED -> if (dark) Color(0xFFFFCF85) else Color(0xFF965000)
        ActivityFeedItem.TYPE_PLACE_ADDED -> if (dark) Color(0xFF78E0B0) else Color(0xFF00794F)
        ActivityFeedItem.TYPE_PLACE_DELETED -> MaterialTheme.colorScheme.error
        ActivityFeedItem.TYPE_PLACE_COMMENTED -> MaterialTheme.colorScheme.primary
        else -> feedAccent
    }
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(44.dp).background(accent.copy(alpha = 0.12f), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) { MaterialSymbol(row.icon, contentDescription = null, tint = accent) }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(row.placeName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (row.subtitle.isNotBlank()) {
                Text(
                    text = row.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (row.date != row.day) {
            Text(row.date, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    HorizontalDivider(Modifier.padding(start = 72.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
}
