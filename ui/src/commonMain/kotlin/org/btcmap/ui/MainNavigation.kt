package org.btcmap.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.btcmap.map.MapArea
import org.btcmap.ui.map.AddLocationLabels

// Android popups have their own semantics root. Apply the host modifier to each window.
internal val LocalTestTagModifier = staticCompositionLocalOf<Modifier> { Modifier }

data class MapMenuLabels(
    val add: String,
    val heading: String,
    val placeHint: String,
    val eventHint: String,
    val noteHint: String,
    val close: String,
    val filters: String,
    val places: String,
    val events: String,
    val exchanges: String,
    val notes: String,
)

internal object MapMenuColors {
    val dark: Boolean @Composable get() = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val surface: Color @Composable get() = if (dark) Color(0xFF192533) else Color.White
    val text: Color @Composable get() = if (dark) Color(0xFFF4F8FA) else Color(0xFF172538)
    val muted: Color @Composable get() = if (dark) Color(0xFFBCCAD7) else Color(0xFF526477)
    val accent: Color @Composable get() = if (dark) Color(0xFF86DFDF) else Color(0xFF006E7E)
    val highlight: Color @Composable get() = if (dark) Color(0xFF164551) else Color(0xFFE1F4F3)
    val divider: Color @Composable get() = if (dark) Color(0xFF364453) else Color(0xFFE4E9EC)
}

// The full raised circle belongs to the Add touch target, including the part over the map.
private val AddRise = 16.dp

/** Read on a tap, so moving the camera does not recompose the navigation bar. */
class MapNavigationState {
    internal var center: (() -> Pair<Double, Double>)? = null
    internal var areas: List<MapArea> = emptyList()

    internal fun feed() = AppRoute.Feed(
        areaIds = areas.map { it.urlAlias },
        areaNames = areas.map { it.name },
        areaTypes = areas.map { it.type },
    )
}

/** A successful note submission reveals the map, even when Add was opened on another tab. */
internal fun NavController<AppRoute>.returnFromSubmittedNote(back: () -> Unit) {
    if (AppRoute.Map in routes) popTo(AppRoute.Map) else back()
}

private fun AppRoute.isMainDestination() =
    this == AppRoute.Map || this == AppRoute.Saved || this is AppRoute.Feed || this == AppRoute.Settings

/** Switching destinations never builds up a history of tabs. Back returns to the map. */
private fun NavController<AppRoute>.selectDestination(destination: AppRoute) {
    if (current == destination) return
    popTo(AppRoute.Map)
    pushUnique(destination)
}

@Composable
internal fun MainNavigation(
    nav: NavController<AppRoute>,
    labels: AppLabels,
    map: MapNavigationState,
    lastCenter: () -> Pair<Double, Double>,
    onAdd: (AppRoute) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val current = nav.current
    // Hosts can also embed a standalone screen with its own Back behaviour.
    val showBar = nav.routes.first() == AppRoute.Map && current.isMainDestination()
    var addAt by remember(current) { mutableStateOf<Pair<Double, Double>?>(null) }
    val focus = LocalFocusManager.current
    val bar: @Composable (Boolean) -> Unit = { adding ->
        MainNavigationBar(
            current = current,
            labels = labels,
            adding = adding,
            onSelect = {
                focus.clearFocus()
                addAt = null
                nav.selectDestination(it)
            },
            onActivity = {
                addAt = null
                if (current !is AppRoute.Feed) nav.selectDestination(map.feed())
            },
            onAdd = {
                focus.clearFocus()
                addAt = if (adding) null else map.center?.invoke() ?: lastCenter()
            },
        )
    }
    Column(
        // Only the sheet's copy of the bar should be reachable while it is open.
        modifier = if (addAt == null) modifier.then(LocalTestTagModifier.current) else modifier.clearAndSetSemantics {},
        verticalArrangement = Arrangement.spacedBy(if (showBar) -AddRise else 0.dp),
    ) {
        Box(
            Modifier.weight(1f).fillMaxWidth().then(
                if (showBar) {
                    Modifier.consumeWindowInsets(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                } else {
                    Modifier
                },
            ),
        ) {
            content()
        }
        if (showBar) bar(false)
    }
    addAt?.let { (lat, lon) ->
        AddLocationSheet(
            labels = labels.addLocation,
            menu = labels.mapMenu,
            onDismiss = { addAt = null },
            onAdd = {
                addAt = null
                onAdd(it)
            },
            lat = lat,
            lon = lon,
            bottomBar = { bar(true) },
        )
    }
}

@Composable
private fun MainNavigationBar(
    current: AppRoute,
    labels: AppLabels,
    adding: Boolean,
    onSelect: (AppRoute) -> Unit,
    onActivity: () -> Unit,
    onAdd: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Box(
            Modifier.matchParentSize().padding(top = AddRise)
                .shadow(6.dp, clip = false).background(MapMenuColors.surface),
        ) {
            HorizontalDivider(color = MapMenuColors.divider)
        }
        Row(
            modifier = Modifier.navigationBarsPadding().widthIn(max = 600.dp).fillMaxWidth()
                .padding(horizontal = 4.dp).selectableGroup(),
        ) {
            Destination("nav-map", labels.settings.sectionMap, "map", !adding && current == AppRoute.Map) {
                onSelect(AppRoute.Map)
            }
            Destination("nav-saved", labels.feedSavedTab, "bookmark", !adding && current == AppRoute.Saved) {
                onSelect(AppRoute.Saved)
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f).testTag("nav-add")
                    .semantics { if (adding) stateDescription = labels.mapMenu.heading }
                    .clickable(role = Role.Button, onClick = onAdd)
                    .padding(bottom = 7.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(bottom = 3.dp).size(52.dp)
                        .shadow(5.dp, CircleShape)
                        .background(BtcMapBrandBlue, CircleShape)
                        .border(3.dp, MapMenuColors.surface, CircleShape),
                ) {
                    MaterialSymbol("add", null, tint = Color.White, size = 27.sp)
                }
                NavigationLabel(
                    labels.mapMenu.add,
                    adding,
                    if (MapMenuColors.dark) MapMenuColors.text else BtcMapBrandBlue,
                )
            }
            Destination("nav-activity", labels.feedTitle, "vital_signs", !adding && current is AppRoute.Feed) {
                onActivity()
            }
            Destination("nav-settings", labels.settingsTitle, "settings", !adding && current == AppRoute.Settings) {
                onSelect(AppRoute.Settings)
            }
        }
    }
}

@Composable
private fun RowScope.Destination(tag: String, label: String, glyph: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.weight(1f).padding(top = AddRise).testTag(tag)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(vertical = 7.dp),
    ) {
        Box(
            modifier = Modifier.width(50.dp).height(32.dp)
                .background(if (selected) MapMenuColors.highlight else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            MaterialSymbol(glyph, null, tint = if (selected) MapMenuColors.accent else MapMenuColors.muted, size = 23.sp)
        }
        NavigationLabel(label, selected)
    }
}

@Composable
private fun NavigationLabel(label: String, selected: Boolean, active: Color = MapMenuColors.accent) {
    Text(
        label,
        modifier = Modifier.padding(top = 3.dp),
        color = if (selected) active else MapMenuColors.muted,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddLocationSheet(
    labels: AddLocationLabels,
    menu: MapMenuLabels,
    onDismiss: () -> Unit,
    onAdd: (AppRoute) -> Unit,
    lat: Double,
    lon: Double,
    bottomBar: @Composable () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MapMenuColors.surface,
        scrimColor = Color(0x43132237),
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 12.dp),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).width(38.dp).height(4.dp)
                .background(MapMenuColors.muted.copy(alpha = 0.28f), CircleShape))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(top = 7.dp, bottom = 2.dp),
            ) {
                Text(menu.heading, Modifier.weight(1f), color = MapMenuColors.text,
                    fontSize = 22.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onDismiss) {
                    Box(Modifier.size(36.dp).background(MapMenuColors.muted.copy(alpha = 0.09f), CircleShape),
                        contentAlignment = Alignment.Center) {
                        MaterialSymbol("close", menu.close, tint = MapMenuColors.text, size = 21.sp)
                    }
                }
            }
            AddOption(labels.addPlace, menu.placeHint, "add_location_alt", MapMenuColors.accent, MapMenuColors.highlight) {
                onAdd(AppRoute.AddPlace(lat, lon))
            }
            HorizontalDivider(color = MapMenuColors.divider)
            AddOption(
                labels.addEvent, menu.eventHint, "calendar_month",
                tint = if (MapMenuColors.dark) Color(0xFFB4CCFF) else Color(0xFF385DA7),
                fill = if (MapMenuColors.dark) Color(0xFF233F6C) else Color(0xFFE8EFFF),
            ) {
                onAdd(AppRoute.AddEvent(lat, lon))
            }
            HorizontalDivider(color = MapMenuColors.divider)
            AddOption(
                labels.addNote, menu.noteHint, "sticky_note_2",
                tint = if (MapMenuColors.dark) Color(0xFFFFD29E) else Color(0xFF97551B),
                fill = if (MapMenuColors.dark) Color(0xFF55381A) else Color(0xFFFFF1DC),
            ) {
                onAdd(AppRoute.AddNote(lat, lon))
            }
        }
        bottomBar()
    }
}

@Composable
private fun AddOption(title: String, hint: String, glyph: String, tint: Color, fill: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick).padding(vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(45.dp).background(fill, RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
            MaterialSymbol(glyph, null, tint = tint, size = 24.sp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = MapMenuColors.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(hint, color = MapMenuColors.muted, style = MaterialTheme.typography.bodySmall)
        }
        MaterialSymbol("chevron_right", null, tint = MapMenuColors.muted, size = 19.sp)
    }
}
