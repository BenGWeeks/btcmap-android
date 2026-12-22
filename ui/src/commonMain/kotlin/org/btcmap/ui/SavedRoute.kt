package org.btcmap.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.withContext
import org.btcmap.db.Database
import org.btcmap.platform.ioDispatcher
import org.btcmap.saved.SavedItems
import org.btcmap.saved.withLocalizedAreaNames
import org.btcmap.saved.withLocalizedPlaceNames

@Composable
internal fun SavedRoute(
    services: AppServices,
    labels: AppLabels,
    signedIn: Boolean,
    areas: Boolean,
    onSelectAreas: (Boolean) -> Unit,
    onBack: () -> Unit,
    onShowAuth: () -> Unit,
    onOpen: (AppRoute) -> Unit,
) {
    ScreenPage(title = labels.feedSavedTab, onBack = onBack, backContentDescription = labels.back) {
        Column(Modifier.fillMaxSize()) {
            PrimaryTabRow(selectedTabIndex = if (areas) 1 else 0) {
                Tab(selected = !areas, onClick = { onSelectAreas(false) }, text = { Text(labels.savedPlacesTitle) })
                Tab(selected = areas, onClick = { onSelectAreas(true) }, text = { Text(labels.savedAreasTitle) })
            }
            if (!signedIn) {
                Column(
                    Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                ) {
                    MaterialSymbol("bookmark", null, tint = MaterialTheme.colorScheme.primary, size = 40.sp)
                    Text(
                        if (areas) labels.savedAreasTitle else labels.savedPlacesTitle,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Button(onClick = onShowAuth) { Text(labels.settings.logIn) }
                }
            } else {
                key(areas) {
                    if (areas) {
                        SavedItemsScreen(
                            labels = labels.savedAreas,
                            load = { services.db.loadSavedAreas() },
                            delete = { SavedItems.removeArea(services.api, services.db, it.id) },
                            onOpen = { onOpen(AppRoute.Area(it.id, it.name)) },
                        )
                    } else {
                        SavedItemsScreen(
                            labels = labels.savedPlaces,
                            load = { services.db.loadSavedPlaces() },
                            delete = { SavedItems.removePlace(services.api, services.db, it.id) },
                            onOpen = { onOpen(AppRoute.Place(it.id, it.name)) },
                        )
                    }
                }
            }
        }
    }
}

internal suspend fun Database.loadSavedPlaces(): List<SavedItemUi> {
    val saved = withContext(ioDispatcher) { user.select()?.savedPlaces.orEmpty() }
    return saved.withLocalizedPlaceNames(this).map { SavedItemUi(it.id, it.name) }
}

internal suspend fun Database.loadSavedAreas(): List<SavedItemUi> {
    val saved = withContext(ioDispatcher) { user.select()?.savedAreas.orEmpty() }
    return saved.withLocalizedAreaNames(this).map { SavedItemUi(it.id, it.name) }
}
