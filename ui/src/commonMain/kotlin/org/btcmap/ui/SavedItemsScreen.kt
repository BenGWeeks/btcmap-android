package org.btcmap.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.btcmap.util.rethrowIfCancellation

/** Test tag prefix for a saved item's delete button, keyed by the item id. */
const val SAVED_ITEMS_DELETE_TAG_PREFIX = "saved-items-delete-"

/** A saved place or area row: a name and a delete action. */
data class SavedItemUi(
    val id: Long,
    val name: String,
    val address: String? = null,
    val icon: String = "map",
    val available: Boolean = true,
)

/** A saved-items screen's strings, so the screen stays resource-free. */
data class SavedItemsLabels(
    val empty: String,
    val delete: String,
    val search: String? = null,
    val clear: String = "",
    val noMatches: String = "",
    val typeLabel: ((String) -> String)? = null,
)

/**
 * The signed-in user's saved places or saved areas, each a name and a delete
 * action. The list is loaded through [load] and deleted through [delete], so the
 * host owns the database and API work and the screen stays testable; a
 * successful delete reloads the list so it reflects any server-side change it
 * triggered. The screen carries no title of its own: the host shows "Saved
 * places" or "Saved areas" in its own title bar, and its back affordance leaves
 * this screen.
 *
 * The body is capped at [CONTENT_MAX_WIDTH] and centred, so a wide desktop or
 * tablet window keeps the rows readable instead of stretching them edge to edge
 * while leaving a phone unaffected.
 */
@Composable
fun SavedItemsScreen(
    labels: SavedItemsLabels,
    load: suspend () -> List<SavedItemUi>,
    delete: suspend (SavedItemUi) -> Unit,
    modifier: Modifier = Modifier,
    onOpen: ((Long) -> Unit)? = null,
) {
    var loaded by remember { mutableStateOf(false) }
    var savedItems by remember { mutableStateOf<List<SavedItemUi>>(emptyList()) }
    var query by rememberSaveable { mutableStateOf("") }
    var selectedType by rememberSaveable { mutableStateOf<String?>(null) }
    val types = remember(savedItems) { savedItems.map { savedPlaceType(it.icon) }.distinct() }
    val matches = remember(savedItems, query, selectedType) {
        val term = query.trim()
        savedItems.filter { item ->
            (selectedType == null || savedPlaceType(item.icon) == selectedType) &&
                (item.name.contains(term, ignoreCase = true) ||
                    item.address?.contains(term, ignoreCase = true) == true)
        }
    }
    val deleting = remember { mutableStateListOf<Long>() }
    val scope = rememberCoroutineScope()

    suspend fun reload() {
        savedItems = load()
        if (savedItems.none { savedPlaceType(it.icon) == selectedType }) selectedType = null
        loaded = true
    }

    LaunchedEffect(Unit) { reload() }

    ContentColumn(modifier = modifier) {
        when {
            !loaded -> Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
                CircularProgressIndicator()
            }

            savedItems.isEmpty() -> Text(
                text = labels.empty,
                modifier = Modifier.padding(16.dp),
            )

            else -> {
                labels.search?.let { hint ->
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { MaterialSymbol("search", null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    MaterialSymbol("close", labels.clear)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("saved-search"),
                    )
                }
                labels.typeLabel?.let { label ->
                    SavedTypeFilter(
                        types = types,
                        selected = selectedType,
                        label = label,
                        count = matches.size,
                        total = savedItems.size,
                        onSelect = { selectedType = it },
                    )
                }
                if (matches.isEmpty()) Text(labels.noMatches, modifier = Modifier.padding(24.dp))
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                ) {
                    items(matches, key = { it.id }) { item ->
                        SavedItemRow(
                            item = item,
                            onOpen = onOpen,
                            deleteDescription = labels.delete,
                            deleting = item.id in deleting,
                            onDelete = {
                                scope.launch {
                                    deleting.add(item.id)
                                    try {
                                        delete(item)
                                        reload()
                                    } catch (t: Throwable) {
                                        // A failed delete leaves the row in place; the
                                        // exception is swallowed rather than escaping
                                        // the screen's coroutine.
                                        t.rethrowIfCancellation()
                                    } finally {
                                        deleting.remove(item.id)
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedItemRow(
    item: SavedItemUi,
    onOpen: ((Long) -> Unit)?,
    deleteDescription: String,
    deleting: Boolean,
    onDelete: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val canOpen = onOpen != null && item.available
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.surfaceContainerLow)
            .then(if (canOpen) Modifier.clickable { onOpen?.invoke(item.id) } else Modifier)
            .padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(44.dp).background(Color(0xFF007A82), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            MaterialSymbol(glyph = item.icon, contentDescription = null, tint = Color.White)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(item.name, style = MaterialTheme.typography.titleMedium)
            item.address?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(
            onClick = onDelete,
            enabled = !deleting,
            modifier = Modifier.testTag(SAVED_ITEMS_DELETE_TAG_PREFIX + item.id)
                .semantics { contentDescription = "$deleteDescription ${item.name}" },
        ) {
            if (deleting) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                MaterialSymbol(glyph = "delete", contentDescription = null)
            }
        }
    }
}

// The local saved-place projection exposes the marker icon, without raw OSM tags.
internal fun savedPlaceType(icon: String): String = when (icon) {
    "restaurant", "restaurant_menu", "local_pizza", "dinner_dining", "ramen_dining" -> "restaurants"
    "local_cafe", "coffee", "coffee_maker" -> "cafes"
    "sports_bar", "local_bar", "wine_bar", "nightlife" -> "pubs"
    "fastfood", "lunch_dining", "takeout_dining" -> "takeaways"
    "bakery_dining", "cake" -> "bakeries"
    "icecream" -> "desserts"
    "local_grocery_store", "shopping_cart", "grocery" -> "groceries"
    "storefront", "store", "shop", "local_mall", "checkroom", "diamond", "card_giftcard", "menu_book", "shopping_bag" -> "shops"
    "hotel", "chalet", "camping", "bed" -> "stays"
    "pedal_bike", "directions_bike" -> "bikes"
    "car_repair", "directions_car", "local_car_wash", "local_gas_station", "ev_station" -> "motor"
    "content_cut", "spa" -> "beauty"
    "medical_services", "dentistry", "local_hospital", "local_pharmacy" -> "health"
    "fitness_center", "sports", "sports_martial_arts", "pool" -> "fitness"
    "computer", "smartphone" -> "tech"
    "pets" -> "pets"
    "palette", "local_movies", "museum", "music_note" -> "arts"
    "tour", "attractions", "local_taxi", "luggage" -> "travel"
    "school" -> "education"
    "business", "build", "construction", "local_laundry_service", "engineering", "balance" -> "services"
    "local_atm", "currency_exchange" -> "exchanges"
    else -> "other"
}

@Composable
private fun SavedTypeFilter(
    types: List<String>,
    selected: String?,
    label: (String) -> String,
    count: Int,
    total: Int,
    onSelect: (String?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Box {
            FilterChip(
                selected = selected != null,
                onClick = { expanded = true },
                label = { Text(label(selected ?: "all")) },
                leadingIcon = { MaterialSymbol("filter_list", null) },
                trailingIcon = { MaterialSymbol("arrow_drop_down", null) },
                modifier = Modifier.testTag("saved-type"),
            )
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                for (type in listOf(null) + types) {
                    DropdownMenuItem(
                        text = { Text(label(type ?: "all")) },
                        trailingIcon = { if (selected == type) MaterialSymbol("check", null) },
                        onClick = {
                            expanded = false
                            onSelect(type)
                        },
                        modifier = Modifier.testTag("saved-type-" + (type ?: "all")),
                    )
                }
            }
        }
        Text(
            text = if (count == total) total.toString() else "$count / $total",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
