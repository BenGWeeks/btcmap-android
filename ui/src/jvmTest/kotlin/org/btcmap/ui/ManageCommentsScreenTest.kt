package org.btcmap.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The manage-comments screen: comments render with their place, text and date,
 * deleted comments show their status and restore action, a delete marks the row
 * deleted after confirmation, a restore clears the status, and the empty,
 * failure and restore-failure states are shown.
 */
class ManageCommentsScreenTest {

    private val labels = ManageCommentsLabels(
        empty = "No comments found",
        failed = "Couldn't load the comments",
        retry = "Retry",
        unknownPlace = { "Place #$it" },
        date = { "date:$it" },
        deleted = "Deleted",
        restore = "Restore",
        restoreFailed = "Couldn't restore the comment",
        loadMore = "Load more",
        loadMoreFailed = "Couldn't load more comments",
        delete = DeleteActionLabels(
            delete = "Delete",
            title = "Delete this comment?",
            message = "The comment will be hidden from everyone.",
            failed = "Couldn't delete the comment",
            cancel = "Cancel",
        ),
    )

    private fun comment(
        id: Long,
        placeId: Long = 42,
        placeName: String = "Cafe",
        text: String = "Great coffee",
        createdAt: String = "2026-10-01T04:22:53.706Z",
        deleted: Boolean = false,
    ) = ManageCommentUi(
        id = id,
        placeId = placeId,
        placeName = placeName,
        text = text,
        createdAt = createdAt,
        deleted = deleted,
    )

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun listsCommentsWithPlaceDateAndDeletedStatus() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    ManageCommentsScreen(
                        labels = labels,
                        load = { _, _ ->
                            listOf(
                                comment(1, text = "Great coffee"),
                                comment(
                                    2,
                                    placeName = "Bar",
                                    text = "Spam",
                                    createdAt = "2026-10-02T04:22:53.706Z",
                                    deleted = true,
                                ),
                            )
                        },
                        delete = {},
                        restore = {},
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Bar").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Cafe").assertExists()
            onNodeWithText("Great coffee").assertExists()
            onNodeWithText("Spam").assertExists()
            onNodeWithText("date:2026-10-01T04:22:53.706Z").assertExists()
            onNodeWithText("Deleted").assertExists()
            onNodeWithTag(MANAGE_COMMENTS_RESTORE_TAG_PREFIX + 2L).assertExists()
            onNodeWithTag(MANAGE_COMMENTS_DELETE_TAG_PREFIX + 1L).assertExists()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun deletesOneAfterConfirmingAndOffersRestore() {
        val deleted = mutableListOf<Long>()
        runComposeUiTest {
            setContent {
                AppTheme {
                    ManageCommentsScreen(
                        labels = labels,
                        load = { _, _ -> listOf(comment(1), comment(2, placeName = "Bar", text = "Spam")) },
                        delete = { deleted += it.id },
                        restore = {},
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Bar").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithTag(MANAGE_COMMENTS_DELETE_TAG_PREFIX + 2L).performClick()
            onNodeWithText("Delete").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithTag(MANAGE_COMMENTS_RESTORE_TAG_PREFIX + 2L)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            onNodeWithText("Deleted").assertExists()
            onNodeWithTag(MANAGE_COMMENTS_DELETE_TAG_PREFIX + 1L).assertExists()
        }
        assertEquals(listOf(2L), deleted)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun restoresADeletedComment() {
        val restored = mutableListOf<Long>()
        runComposeUiTest {
            setContent {
                AppTheme {
                    ManageCommentsScreen(
                        labels = labels,
                        load = { _, _ -> listOf(comment(7, text = "Spam", deleted = true)) },
                        delete = {},
                        restore = { restored += it.id },
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Spam").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithTag(MANAGE_COMMENTS_RESTORE_TAG_PREFIX + 7L).performClick()
            waitUntil(timeoutMillis = 5_000) { restored.isNotEmpty() }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithTag(MANAGE_COMMENTS_DELETE_TAG_PREFIX + 7L)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            assertTrue(onAllNodesWithText("Deleted").fetchSemanticsNodes().isEmpty())
        }
        assertEquals(listOf(7L), restored)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun restoreFailure_showsTheErrorBanner() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    ManageCommentsScreen(
                        labels = labels,
                        load = { _, _ -> listOf(comment(7, deleted = true)) },
                        delete = {},
                        restore = { error("forbidden") },
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithTag(MANAGE_COMMENTS_RESTORE_TAG_PREFIX + 7L)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            onNodeWithTag(MANAGE_COMMENTS_RESTORE_TAG_PREFIX + 7L).performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Couldn't restore the comment")
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            onNodeWithTag(MANAGE_COMMENTS_RESTORE_ERROR_TAG).assertIsDisplayed()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun wideWindow_selectionFollowsRowsAndMapDeselectRestoresThePins() {
        var paneComments: List<ManageCommentUi> = emptyList()
        var fitComments: List<ManageCommentUi> = emptyList()
        var selected: Long? = null
        var deselect: (() -> Unit)? = null
        runComposeUiTest {
            setContent {
                AppTheme {
                    Box(Modifier.requiredSize(1200.dp, 800.dp)) {
                        ManageCommentsScreen(
                            labels = labels,
                            load = { _, _ ->
                                listOf(
                                    comment(1, placeName = "Cafe", text = "Great coffee"),
                                    comment(2, placeName = "Bar", text = "Spam"),
                                )
                            },
                            delete = {},
                            restore = {},
                            overviewMap = { comments, fit, selectedId, _, onDeselect, _ ->
                                paneComments = comments
                                fitComments = fit
                                selected = selectedId
                                deselect = onDeselect
                            },
                        )
                    }
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithTag(MANAGE_COMMENTS_ROW_TAG_PREFIX + 1L)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            assertEquals(listOf(1L, 2L), paneComments.map { it.id })
            assertEquals(listOf(1L, 2L), fitComments.map { it.id })
            assertEquals(null, selected)

            onNodeWithTag(MANAGE_COMMENTS_ROW_TAG_PREFIX + 2L).performClick()
            waitUntil(timeoutMillis = 5_000) { selected == 2L }
            assertEquals(listOf(2L), paneComments.map { it.id })
            assertEquals(listOf(1L, 2L), fitComments.map { it.id })

            runOnIdle { deselect?.invoke() }
            waitUntil(timeoutMillis = 5_000) { selected == null }
            assertEquals(listOf(1L, 2L), paneComments.map { it.id })
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun loadMoreFetchesTheNextPageAndAppendsIt() {
        val pages = mutableListOf<Pair<Int, Int>>()
        runComposeUiTest {
            setContent {
                AppTheme {
                    ManageCommentsScreen(
                        labels = labels,
                        load = { offset, limit ->
                            pages += offset to limit
                            when (offset) {
                                0 -> listOf(comment(1, placeName = "Cafe"), comment(2, placeName = "Bar"))
                                2 -> listOf(comment(3, placeName = "Bakery"))
                                else -> emptyList()
                            }
                        },
                        delete = {},
                        restore = {},
                        pageSize = 2,
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Bar").fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals(listOf(0 to 2), pages)
            assertTrue(onAllNodesWithText("Bakery").fetchSemanticsNodes().isEmpty())

            onNodeWithTag(MANAGE_COMMENTS_LIST_TAG)
                .performScrollToNode(hasTestTag(MANAGE_COMMENTS_LOAD_MORE_TAG))
            onNodeWithTag(MANAGE_COMMENTS_LOAD_MORE_TAG).performClick()

            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Bakery").fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals(listOf(0 to 2, 2 to 2), pages)
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithTag(MANAGE_COMMENTS_LOAD_MORE_TAG).fetchSemanticsNodes().isEmpty()
            }
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun loadMoreFailureOffersRetryForTheSamePage() {
        val offsets = mutableListOf<Int>()
        var failFirstAttempt = true
        runComposeUiTest {
            setContent {
                AppTheme {
                    ManageCommentsScreen(
                        labels = labels,
                        load = { offset, _ ->
                            offsets += offset
                            when (offset) {
                                0 -> listOf(comment(1, placeName = "Cafe"), comment(2, placeName = "Bar"))
                                else -> if (failFirstAttempt) {
                                    failFirstAttempt = false
                                    error("offline")
                                } else {
                                    listOf(comment(3, placeName = "Bakery"))
                                }
                            }
                        },
                        delete = {},
                        restore = {},
                        pageSize = 2,
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Bar").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithTag(MANAGE_COMMENTS_LIST_TAG)
                .performScrollToNode(hasTestTag(MANAGE_COMMENTS_LOAD_MORE_TAG))
            onNodeWithTag(MANAGE_COMMENTS_LOAD_MORE_TAG).performClick()

            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Couldn't load more comments").fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals(listOf(0, 2), offsets)

            onNodeWithTag(MANAGE_COMMENTS_LOAD_MORE_TAG).performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Bakery").fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals(listOf(0, 2, 2), offsets)
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun showsTheEmptyState() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    ManageCommentsScreen(
                        labels = labels,
                        load = { _, _ -> emptyList() },
                        delete = {},
                        restore = {},
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("No comments found").fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun loadFailure_showsTheRetryAction() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    ManageCommentsScreen(
                        labels = labels,
                        load = { _, _ -> error("could not reach the server") },
                        delete = {},
                        restore = {},
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Couldn't load the comments")
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            onNodeWithText("Retry").assertIsDisplayed()
        }
    }
}
