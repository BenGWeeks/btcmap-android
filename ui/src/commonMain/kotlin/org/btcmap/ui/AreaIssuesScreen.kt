package org.btcmap.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.withContext
import org.btcmap.area.AreaIssues
import org.btcmap.area.AreaPlaceIssue
import org.btcmap.area.AreaSections
import org.btcmap.area.osmEditUrl
import org.btcmap.platform.ioDispatcher
import org.btcmap.util.rethrowIfCancellation

const val AREA_ISSUES_LIST_TAG = "area-issues-list"
const val AREA_ISSUES_RETRY_TAG = "area-issues-retry"

/** How many issues the issues screen requests per page while filling the list. */
const val AREA_ISSUES_PAGE_SIZE = 100L

private const val JOIN_US_URL = "https://btcmap.org/join-us"

/** The area issues screen's strings, so the screen stays resource-free. */
data class AreaIssuesLabels(
    val total: (Long) -> String,
    val howToHelp: String,
    val empty: String,
    val failed: String,
    val retry: String,
    val issueDescription: (code: String) -> String,
)

/**
 * The full list of an area's place issues, with its total count and a link to
 * the help guide. Rows open the matching place's OpenStreetMap edit page.
 *
 * [load] fetches one page of issues at [offset] up to [limit]; the screen loops
 * through pages until every issue is loaded, so the user does not have to page
 * through them by hand. [onOpenIssue] and [onJoinUs] are host callbacks.
 */
@Composable
fun AreaIssuesScreen(
    labels: AreaIssuesLabels,
    load: suspend (offset: Long, limit: Long) -> AreaIssues,
    onOpenIssue: (AreaPlaceIssue) -> Unit,
    onJoinUs: () -> Unit,
    modifier: Modifier = Modifier,
    pageSize: Long = AREA_ISSUES_PAGE_SIZE,
) {
    var loaded by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableStateOf(0) }
    var totalIssues by remember { mutableStateOf(0L) }
    val rows = remember { mutableStateListOf<AreaPlaceIssue>() }

    LaunchedEffect(reloadKey) {
        loaded = false
        failed = false
        totalIssues = 0
        rows.clear()
        try {
            var offset = 0L
            while (true) {
                val page = load(offset, pageSize)
                totalIssues = page.totalIssues
                rows.addAll(page.rows)
                offset += page.rows.size
                if (page.rows.isEmpty() || offset >= page.totalIssues) break
            }
        } catch (t: Throwable) {
            t.rethrowIfCancellation()
            failed = true
        } finally {
            loaded = true
        }
    }

    ContentColumn(modifier = modifier, margin = true) {
        when {
            !loaded -> Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
                CircularProgressIndicator()
            }

            failed -> IssuesStateMessage(
                icon = "error",
                text = labels.failed,
                modifier = Modifier.weight(1f),
            ) {
                TextButton(
                    onClick = { reloadKey++ },
                    modifier = Modifier.testTag(AREA_ISSUES_RETRY_TAG),
                ) {
                    Text(labels.retry)
                }
            }

            rows.isEmpty() -> IssuesStateMessage(
                icon = "check_circle",
                text = labels.empty,
                modifier = Modifier.weight(1f),
            )

            else -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                ) {
                    Text(
                        text = labels.total(totalIssues),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f).testTag(AREA_ISSUES_TITLE_TAG),
                    )
                    TextButton(onClick = onJoinUs) {
                        Text(labels.howToHelp)
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag(AREA_ISSUES_LIST_TAG),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
                ) {
                    items(
                        items = rows,
                        key = { "${it.elementOsmType}:${it.elementOsmId}:${it.issueCode}" },
                    ) { issue ->
                        val placeIcon = issue.placeIcon?.takeIf { it.isNotBlank() }
                        AreaCard(
                            glyph = placeIcon ?: "warning",
                            iconTint = if (placeIcon != null) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                            title = issue.elementName.takeIf { it.isNotBlank() },
                            subtitle = labels.issueDescription(issue.issueCode),
                            tag = AREA_ISSUE_CARD_TAG,
                            onClick = { onOpenIssue(issue) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IssuesStateMessage(
    icon: String,
    text: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier.fillMaxWidth(),
    ) {
        MaterialSymbol(glyph = icon, contentDescription = null, size = 40.sp)
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 12.dp),
        )
        if (action != null) {
            Box(modifier = Modifier.padding(top = 8.dp)) {
                action()
            }
        }
    }
}

/** The route wrapper: the issues list under the standard app bar. */
@Composable
internal fun AreaIssuesRoute(
    services: AppServices,
    platform: AppPlatform,
    labels: AppLabels,
    route: AppRoute.AreaIssues,
    onBack: () -> Unit,
) {
    ScreenPage(
        title = labels.areaIssuesTitle(route.areaName),
        onBack = onBack,
        backContentDescription = labels.back,
    ) {
        AreaIssuesScreen(
            labels = labels.areaIssues,
            load = { offset, limit ->
                withContext(ioDispatcher) {
                    AreaSections.placeIssues(
                        api = services.api,
                        db = services.db,
                        areaId = route.areaId,
                        limit = limit,
                        offset = offset,
                    )
                }
            },
            onOpenIssue = { issue -> platform.openUrl(issue.osmEditUrl()) },
            onJoinUs = { platform.openUrl(JOIN_US_URL) },
        )
    }
}
