package org.btcmap.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.material3.IconButton
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import org.btcmap.platform.ioDispatcher
import kotlinx.coroutines.withContext
import org.btcmap.api.ActivityFeedItem
import org.btcmap.api.getActivity
import org.btcmap.settings.ActivityInterval
import org.btcmap.settings.activityIntervalDays
import org.btcmap.settings.authorized

/**
 * The activity feed route: a Local and a Saved tab over the shared
 * [ActivityFeedPage], with the area/interval filter in the top bar.
 *
 * The Local tab queries the API for the areas around the map; the Saved tab
 * reads the signed-in user's saved areas and places from the local cache. The
 * feed reloads once per confirmed change to the filters or session.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FeedRoute(
    services: AppServices,
    authReload: Int,
    onShowAuth: () -> Unit,
    platform: AppPlatform,
    labels: AppLabels,
    route: AppRoute.Feed,
    onBack: () -> Unit,
    onOpenPlace: (Long) -> Unit,
) {
    var tab by remember { mutableStateOf(0) }
    var days by remember { mutableStateOf(services.settings.activityIntervalDays) }
    var showFilter by remember { mutableStateOf(false) }
    var selected by remember {
        mutableStateOf(
            route.areaIds.indices
                .filter { route.areaTypes.getOrNull(it) != "country" }
                .ifEmpty { route.areaIds.indices.toList() }
                .toSet(),
        )
    }
    var savedItemsEmpty by remember { mutableStateOf(false) }

    val load: suspend () -> List<ActivityFeedItem> = when (tab) {
        0 -> {
            {
                val ids = selected.toList().map { route.areaIds[it] }
                if (ids.isEmpty()) {
                    emptyList()
                } else {
                    services.api.getActivity(
                        areaIds = ids,
                        days = days,
                    )
                }
            }
        }

        else -> {
            {
                if (!services.settings.authorized) {
                    emptyList()
                } else {
                    val user = withContext(ioDispatcher) { services.db.user.select() }
                    savedItemsEmpty = user == null ||
                        (user.savedAreas.isEmpty() && user.savedPlaces.isEmpty())
                    if (user == null || savedItemsEmpty) {
                        emptyList()
                    } else {
                        services.api.getActivity(
                            areaIds = user.savedAreas.map { it.id.toString() },
                            placeIds = user.savedPlaces.map { it.id.toString() },
                            days = days,
                        )
                    }
                }
            }
        }
    }

    val emptyMessage: () -> String = when (tab) {
        0 -> {
            { if (route.areaIds.isEmpty()) labels.feedNoArea else labels.feedEmptyLocal }
        }

        else -> {
            {
                when {
                    !services.settings.authorized -> labels.feedEmptySavedSignedOut
                    savedItemsEmpty -> labels.feedEmptySavedNoItems
                    else -> labels.feedEmptySavedNoActivity
                }
            }
        }
    }

    ScreenPage(
        title = labels.feedTitle,
        onBack = onBack,
        backContentDescription = labels.back,
        actions = {
            IconButton(onClick = { showFilter = true }) {
                MaterialSymbol(glyph = "filter_list", contentDescription = labels.feedFilter)
            }
        },
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            PrimaryTabRow(selectedTabIndex = tab) {
                Tab(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    text = { Text(labels.feedLocalTab) },
                )
                Tab(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    text = { Text(labels.feedSavedTab) },
                )
            }

            val signedOut = tab == 1 && !services.settings.authorized
            if (!signedOut) {
                Row(
                    Modifier.fillMaxWidth().clickable { showFilter = true }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MaterialSymbol(if (tab == 0) "location_on" else "bookmark", null, tint = feedAccent)
                    Text(
                        if (tab == 1) labels.feedSavedTab else selected.sorted().joinToString(", ") {
                            route.areaNames.getOrNull(it) ?: route.areaIds[it]
                        }.ifEmpty { labels.feedAreasLabel },
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(labels.feedRange(days), style = MaterialTheme.typography.labelLarge, color = feedAccent)
                }
            }
            key(tab, days, selected, authReload) {
                ActivityFeedPage(
                    load = load,
                    toRow = labels.feedRow,
                    emptyMessage = emptyMessage,
                    errorMessage = labels.feedError,
                    onItemClick = { item ->
                        if (item.type == ActivityFeedItem.TYPE_PLACE_DELETED) {
                            platform.openFeedItem(item)
                        } else {
                            onOpenPlace(item.placeId)
                        }
                    },
                    kinds = labels.feedKinds,
                    emptyAction = if (signedOut) {
                        { Button(onClick = onShowAuth) { Text(labels.account.signIn) } }
                    } else null,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    if (showFilter) {
        var draftAreas by remember { mutableStateOf(selected) }
        var draftDays by remember { mutableStateOf(days) }
        ModalBottomSheet(
            onDismissRequest = { showFilter = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(labels.feedFilter, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = { showFilter = false }) {
                        MaterialSymbol("close", contentDescription = labels.cancel)
                    }
                }
                ChipFilterContent(
                    modifier = Modifier.weight(1f, fill = false),
                    areasLabel = labels.feedAreasLabel,
                    areaOptions = if (tab == 0) {
                        route.areaIds.mapIndexed { index, id ->
                            ChipOption(id, route.areaNames.getOrNull(index) ?: id, index in draftAreas)
                        }
                    } else emptyList(),
                    intervalLabel = labels.feedIntervalLabel,
                    intervalOptions = ActivityInterval.entries.map {
                        ChipOption(it.days.toString(), labels.feedIntervalName(it), it.days == draftDays)
                    },
                    onAreaToggle = { id ->
                        val index = route.areaIds.indexOf(id)
                        draftAreas = if (index in draftAreas) draftAreas - index else draftAreas + index
                    },
                    onIntervalSelect = { draftDays = it.toInt() },
                )
                Button(
                    onClick = {
                        selected = draftAreas
                        days = draftDays
                        services.settings.activityIntervalDays = days
                        showFilter = false
                    },
                    enabled = tab == 1 || route.areaIds.isEmpty() || draftAreas.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = feedAccent, contentColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(labels.feedApply) }
            }
        }
    }
}
