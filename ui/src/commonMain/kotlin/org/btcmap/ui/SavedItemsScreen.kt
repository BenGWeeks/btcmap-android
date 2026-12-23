package org.btcmap.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.saveable.rememberSaveable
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
    val matches = remember(savedItems, query) {
        val term = query.trim()
        savedItems.filter { it.name.contains(term, ignoreCase = true) ||
            it.address?.contains(term, ignoreCase = true) == true }
    }
    val deleting = remember { mutableStateListOf<Long>() }
    val scope = rememberCoroutineScope()

    suspend fun reload() {
        savedItems = load()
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
                            } else {
                                Text(matches.size.toString(), style = MaterialTheme.typography.labelLarge)
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("saved-search"),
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
            modifier = Modifier.testTag(SAVED_ITEMS_DELETE_TAG_PREFIX + item.id),
        ) {
            if (deleting) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                MaterialSymbol(glyph = "delete", contentDescription = "$deleteDescription ${item.name}")
            }
        }
    }
}
