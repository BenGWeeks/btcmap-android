package org.btcmap.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The saved-items screen: the account's saved places or areas render, a delete
 * removes the row it belongs to, an account with nothing saved sees the empty
 * state, and a wide window caps and centres the list.
 */
class SavedItemsScreenTest {

    private val labels = SavedItemsLabels(
        empty = "No saved places",
        delete = "Delete",
    )

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun listsItemsAndDeletesOne() {
        val stored = mutableListOf(
            SavedItemUi(10, "Cafe"),
            SavedItemUi(11, "Bar"),
        )
        val deleted = mutableListOf<Long>()
        runComposeUiTest {
            setContent {
                AppTheme {
                    SavedItemsScreen(
                        labels = labels,
                        load = { stored.toList() },
                        delete = {
                            deleted += it.id
                            stored.removeAll { item -> item.id == it.id }
                        },
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Bar").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Cafe").assertExists()

            onNodeWithTag(SAVED_ITEMS_DELETE_TAG_PREFIX + 11L).performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Bar").fetchSemanticsNodes().isEmpty()
            }
            // Only the deleted row goes; the other stays.
            onNodeWithText("Cafe").assertExists()
        }
        assertEquals(listOf(11L), deleted)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun showsTheEmptyState() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    SavedItemsScreen(
                        labels = labels,
                        load = { emptyList() },
                        delete = {},
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("No saved places").fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun wideWindow_capsAndCentresTheList() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    Box(Modifier.requiredSize(1000.dp, 800.dp)) {
                        SavedItemsScreen(
                            labels = labels,
                            load = { listOf(SavedItemUi(10, "Cafe")) },
                            delete = {},
                        )
                    }
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Cafe").fetchSemanticsNodes().isNotEmpty()
            }
            val bounds = onNodeWithText("Cafe").getBoundsInRoot()
            // The centred list has 16dp gutters and a 68dp leading icon inset.
            assertEquals(284f, bounds.left.value, 2f)
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun filtersByAddressAndOpensMatchingPlace() {
        var opened: Long? = null
        runComposeUiTest {
            setContent {
                AppTheme {
                    SavedItemsScreen(
                        labels = labels.copy(search = "Search", noMatches = "No matches"),
                        load = { listOf(SavedItemUi(1, "Cafe", "Mill Road"), SavedItemUi(2, "Books")) },
                        delete = {},
                        onOpen = { opened = it },
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Books").fetchSemanticsNodes().isNotEmpty() }
            val search = onNodeWithTag("saved-search")
            search.performTextReplacement(" mill ")
            onNodeWithText("Books").assertDoesNotExist()
            onNodeWithText("Cafe").performClick()
            search.performTextReplacement("missing")
            onNodeWithText("No matches").assertExists()
            search.performTextReplacement("BOOK")
            onNodeWithText("Books").assertExists()
        }
        assertEquals(1L, opened)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun typeAndSearchCombineAndRemovingTheLastMatchResetsTheFilter() = runComposeUiTest {
        val stored = mutableListOf(
            SavedItemUi(1, "First", "Market Square", "restaurant"),
            SavedItemUi(2, "Second", "Market Street", "local_cafe"),
            SavedItemUi(3, "Third", icon = "unknown"),
        )
        setContent {
            AppTheme {
                SavedItemsScreen(
                    labels = labels.copy(search = "Search", typeLabel = { it }),
                    load = { stored.toList() },
                    delete = { stored.remove(it) },
                )
            }
        }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("First").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("saved-search").performTextReplacement("market")
        onNodeWithTag("saved-type").performClick()
        onNodeWithTag("saved-type-bakeries").assertDoesNotExist()
        onNodeWithTag("saved-type-other").assertExists()
        onNodeWithTag("saved-type-restaurants").performClick()
        onNodeWithText("First").assertExists()
        onNodeWithText("Second").assertDoesNotExist()
        onNodeWithTag("saved-type").performClick()
        onNodeWithTag("saved-type-all").performClick()
        onNodeWithText("Second").assertExists()
        onNodeWithText("Third").assertDoesNotExist()
        onNodeWithTag("saved-type").performClick()
        onNodeWithTag("saved-type-cafes").performClick()
        onNodeWithTag(SAVED_ITEMS_DELETE_TAG_PREFIX + 2).performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("First").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Second").assertDoesNotExist()
    }
}
