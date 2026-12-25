package org.btcmap.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.btcmap.db.table.place.Marker
import org.btcmap.i18n.Strings
import org.btcmap.ui.MapMenuColors as Ink
import org.btcmap.ui.MapMenuLabels
import org.btcmap.ui.MaterialSymbol

@Composable
internal fun MapFilters(
    labels: MapMenuLabels,
    visible: Set<MarkerKind>,
    state: BusinessFilterState,
    markers: State<Set<Marker>>,
    onApply: (Set<MarkerKind>) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val active = state.applied.size
    Box(Modifier.padding(end = 7.dp)) {
        Row(
            modifier = Modifier.clip(CircleShape)
                .clickable(role = Role.Button) {
                    state.requestTags()
                    expanded = true
                }
                .height(48.dp).padding(vertical = 3.dp)
                .background(if (active > 0) Ink.accent else Ink.highlight, CircleShape)
                .padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val tint = if (active > 0) Ink.surface else Ink.accent
            MaterialSymbol("tune", null, tint = tint, size = 20.sp)
            Text(
                if (active == 0) labels.filters else labels.filters + " · " + active,
                modifier = Modifier.widthIn(max = 90.dp),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    if (expanded) {
        FilterSheet(labels, visible, state, markers, onDismiss = { expanded = false }) { kinds, filters ->
            state.applied = filters
            onApply(kinds)
            expanded = false
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterSheet(
    labels: MapMenuLabels,
    visible: Set<MarkerKind>,
    state: BusinessFilterState,
    markers: State<Set<Marker>>,
    onDismiss: () -> Unit,
    onApply: (Set<MarkerKind>, BusinessFilters) -> Unit,
) {
    val strings = labels.strings
    var choices by remember { mutableStateOf(state.applied) }
    var kinds by remember { mutableStateOf(visible) }
    var layers by remember { mutableStateOf(false) }
    val saved = state.saved
    val directory = state.directory
    // Preview the draft against the very same viewport rows used to build the clusters.
    val rows = markers.value
    val count by produceState<Int?>(null, choices, rows, directory, saved, kinds) {
        value = null
        if (MarkerKind.Merchants in visible && MarkerKind.Merchants in kinds) {
            value = withContext(Dispatchers.Default) {
                val matcher = BusinessMatcher(choices, directory.orEmpty(), saved.orEmpty())
                if (choices.size == 0) rows.size else rows.count(matcher::matches)
            }
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Ink.surface,
        scrimColor = Color(0x50132237),
        dragHandle = null,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp).size(38.dp, 4.dp)
                .background(Ink.muted.copy(alpha = 0.3f), CircleShape))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(labels.filters, Modifier.weight(1f), fontSize = 23.sp, color = Ink.text, fontWeight = FontWeight.Bold)
                TextButton(onClick = {
                    choices = BusinessFilters()
                    kinds = DEFAULT_VISIBLE_MARKER_KINDS
                }) {
                    Text(strings["reset"], color = Ink.accent)
                }
                IconButton(onClick = onDismiss) {
                    MaterialSymbol("close", labels.close, tint = Ink.text)
                }
            }
            Row(Modifier.fillMaxWidth().background(Ink.divider, CircleShape).padding(3.dp).selectableGroup()) {
                listOf(labels.places, strings["filter_layers"]).forEachIndexed { index, text ->
                    val selected = layers == (index == 1)
                    Text(
                        text,
                        Modifier.weight(1f).clip(CircleShape)
                            .background(if (selected) Ink.surface else Color.Transparent)
                            .selectable(selected, role = Role.Tab) { layers = index == 1 }
                            .heightIn(min = 48.dp)
                            .wrapContentHeight()
                            .padding(vertical = 11.dp),
                        textAlign = TextAlign.Center,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) Ink.accent else Ink.muted,
                    )
                }
            }
            val layerScroll = rememberScrollState()
            val businessScroll = rememberScrollState()
            Column(
                Modifier.weight(1f, fill = false).fillMaxWidth()
                    .verticalScroll(if (layers) layerScroll else businessScroll)
                    .padding(top = 6.dp, bottom = 10.dp),
            ) {
                if (layers) {
                    LayerChoices(labels, kinds) { kind ->
                        kinds = kinds.toggled(kind)
                        if (MarkerKind.Merchants !in kinds) choices = BusinessFilters()
                    }
                } else {
                    BusinessChoices(strings, choices, state) {
                        choices = it
                        if (it.size > 0) kinds = kinds + MarkerKind.Merchants
                    }
                }
            }
            HorizontalDivider(color = Ink.divider)
            Row(
                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!layers && count != null) {
                    Column(Modifier.weight(1f).semantics(mergeDescendants = true) {
                        liveRegion = LiveRegionMode.Polite
                    }) {
                        Text(strings["filter_matches"], fontSize = 12.sp, color = Ink.muted)
                        Text(count.toString(), fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Ink.text)
                    }
                }
                Button(
                    onClick = { onApply(kinds, choices) },
                    modifier = Modifier.weight(if (layers || count == null) 1f else 1.5f).heightIn(min = 50.dp),
                    shape = RoundedCornerShape(15.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Ink.accent, contentColor = Ink.surface),
                ) {
                    Text(strings["filter_apply"], fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp))
                    MaterialSymbol("arrow_forward", null, size = 18.sp)
                }
            }
        }
    }
}

@Composable
private fun BusinessChoices(
    strings: Strings,
    choices: BusinessFilters,
    state: BusinessFilterState,
    onChange: (BusinessFilters) -> Unit,
) {
    var allTypes by remember { mutableStateOf(false) }
    var allCuisines by remember { mutableStateOf(false) }
    Section(strings["filter_types"], strings, allTypes) { allTypes = !allTypes }
    val types = BusinessType.entries.filter { allTypes || it.ordinal < 6 || it in choices.types }
    val shape = RoundedCornerShape(14.dp)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        types.chunked(3).forEach { group ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                group.forEach { type ->
                    val selected = type in choices.types
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clip(shape)
                            .background(if (selected) Ink.highlight else Ink.surface)
                            .border(1.dp, if (selected) Ink.accent else Ink.divider, shape)
                            .toggleable(selected, role = Role.Checkbox) {
                                onChange(choices.copy(types = choices.types.toggleChoice(type)))
                            }
                            .padding(vertical = 9.dp, horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                    ) {
                        MaterialSymbol(type.glyph, null, tint = if (selected) Ink.accent else Ink.muted, size = 23.sp)
                        Text(type.label(strings), fontSize = 12.sp, lineHeight = 15.sp,
                            color = if (selected) Ink.accent else Ink.text, textAlign = TextAlign.Center,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                    }
                }
                repeat(3 - group.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    if (state.failed) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(strings["filter_offline"], Modifier.weight(1f), fontSize = 13.sp, color = Ink.muted)
            TextButton(onClick = state::requestTags) { Text(strings["retry"], color = Ink.accent) }
        }
    }
    if (!state.failed || choices.cuisines.isNotEmpty()) {
        if (!state.failed) Section(strings["filter_cuisine"], strings, allCuisines) { allCuisines = !allCuisines }
        if (!state.failed && state.directory == null) {
            Text(strings["filter_loading"], color = Ink.muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 10.dp))
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Cuisine.entries.filter { it in choices.cuisines || (!state.failed && (allCuisines || it.ordinal < 4)) }.forEach { cuisine ->
                    val selected = cuisine in choices.cuisines
                    FilterChip(
                        selected = selected,
                        onClick = { onChange(choices.copy(cuisines = choices.cuisines.toggleChoice(cuisine))) },
                        label = { Text(cuisine.label(strings), fontSize = 13.sp) },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = Ink.text, selectedContainerColor = Ink.accent, selectedLabelColor = Ink.surface,
                        ),
                    )
                }
            }
        }
    }
    Text(strings["filter_more"], Modifier.semantics { heading() }.padding(top = 12.dp, bottom = 4.dp),
        color = Ink.text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
    Detail.entries.forEach { detail ->
        val enabled = detail != Detail.Saved || state.saved != null || detail in choices.details
        val checked = detail in choices.details
        Row(
            Modifier.fillMaxWidth().toggleable(checked, enabled, Role.Switch) {
                onChange(choices.copy(details = choices.details.toggleChoice(detail)))
            }.heightIn(min = 50.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MaterialSymbol(detail.glyph, null, tint = Ink.muted, size = 21.sp)
            Column(Modifier.weight(1f)) {
                Text(strings["filter_" + detail.key], color = Ink.text, fontSize = 15.sp)
                if (!enabled) Text(strings["filter_login"], color = Ink.muted, fontSize = 12.sp)
            }
            Switch(checked, onCheckedChange = null, enabled = enabled,
                colors = SwitchDefaults.colors(checkedTrackColor = Ink.accent, checkedThumbColor = Ink.surface))
        }
    }
}

@Composable
private fun Section(title: String, strings: Strings, expanded: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).semantics { heading() }, color = Ink.text,
            fontSize = 16.sp, fontWeight = FontWeight.Bold)
        TextButton(onClick = onClick) {
            val action = strings[if (expanded) "filter_collapse" else "filter_expand"]
            Text(action, Modifier.clearAndSetSemantics { contentDescription = "$title, $action" },
                color = Ink.accent, fontSize = 13.sp)
            MaterialSymbol(if (expanded) "expand_less" else "expand_more", null, tint = Ink.accent, size = 17.sp)
        }
    }
}

@Composable
private fun LayerChoices(labels: MapMenuLabels, visible: Set<MarkerKind>, onToggle: (MarkerKind) -> Unit) {
    MarkerKind.entries.forEach { kind ->
        val (label, glyph, tag) = when (kind) {
            MarkerKind.Merchants -> Triple(labels.places, "storefront", MARKER_FILTER_MERCHANTS_TAG)
            MarkerKind.Events -> Triple(labels.events, "event", MARKER_FILTER_EVENTS_TAG)
            MarkerKind.Exchanges -> Triple(labels.exchanges, "currency_exchange", MARKER_FILTER_EXCHANGES_TAG)
            MarkerKind.Notes -> Triple(labels.notes, "sticky_note_2", MARKER_FILTER_NOTES_TAG)
        }
        val checked = kind in visible
        Row(
            modifier = Modifier.fillMaxWidth().testTag(tag)
                .toggleable(checked, role = Role.Checkbox) { onToggle(kind) }
                .padding(vertical = 15.dp, horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MaterialSymbol(glyph, null, tint = if (checked) Ink.accent else Ink.muted)
            Text(label, Modifier.weight(1f), color = Ink.text, fontSize = 15.sp)
            Checkbox(checked, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = Ink.accent))
        }
    }
}

internal fun BusinessFilters.withSuggestion(suggestion: BusinessFilters) =
    if (suggestion.types.isEmpty()) copy(cuisines = suggestion.cuisines)
    else copy(types = suggestion.types)

/** One tap from a category query to the map, without requiring the term in the business name. */
internal fun suggestedFilter(query: String, strings: Strings): BusinessFilters? {
    val term = query.trim().lowercase().replace('é', 'e')
    if (term.length < 3) return null
    val type = when (term) {
        "pub", "bar", "bars" -> BusinessType.Pub
        "hotel", "hotels", "accommodation" -> BusinessType.Hotel
        "fast food", "takeaway" -> BusinessType.Takeaway
        "grocery", "supermarket" -> BusinessType.Grocery
        "bakery" -> BusinessType.Bakery
        else -> BusinessType.entries.firstOrNull {
            it.label(strings).lowercase().replace('é', 'e').startsWith(term)
        }
    }
    if (type != null) return BusinessFilters(types = setOf(type))
    val food = Cuisine.entries.firstOrNull { it.label(strings).lowercase().startsWith(term) || term in it.tokens }
    return food?.let { BusinessFilters(cuisines = setOf(it)) }
}

@Composable
internal fun FilterSummary(
    labels: MapMenuLabels,
    state: BusinessFilterState,
    query: String,
    count: State<Int>,
    onSearch: () -> Unit,
) {
    val strings = labels.strings
    val suggestion = suggestedFilter(query, strings)
    val suggested = suggestion?.let(state.applied::withSuggestion)
    if (suggested == null && state.applied.size == 0) return
    val selected = suggested ?: state.applied
    val names = selected.labels(strings)
    val primary = suggestion?.labels(strings)?.first() ?: names.first()
    val title = primary + if (names.size > 1) " +" + (names.size - 1) else ""
    val action = if (suggested == null) strings["filter_clear"] else strings["filter_map"]
    Surface(
        modifier = Modifier.padding(top = 8.dp),
        shape = CircleShape,
        color = Ink.surface,
        shadowElevation = 3.dp,
    ) {
        Row(
            Modifier.clickable(role = Role.Button, onClickLabel = action) {
                if (suggested == null) {
                    state.applied = BusinessFilters()
                } else {
                    state.requestTags()
                    state.applied = suggested
                    onSearch()
                }
            }.semantics {
                if (suggested == null) liveRegion = LiveRegionMode.Polite
            }.heightIn(min = 48.dp).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MaterialSymbol(selected.types.firstOrNull()?.glyph ?: "tune", null, tint = Ink.accent, size = 19.sp)
            val suffix = when {
                suggested != null -> action
                state.failed && selected.cuisines.isNotEmpty() -> strings["filter_offline"]
                state.requested -> "…"
                count.value == 0 -> strings["filter_empty"]
                else -> count.value.toString()
            }
            Text("$title · $suffix", Modifier.weight(1f, fill = false), color = Ink.accent, fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            MaterialSymbol(if (suggested == null) "close" else "arrow_forward", null, tint = Ink.accent, size = 18.sp)
        }
    }
}
