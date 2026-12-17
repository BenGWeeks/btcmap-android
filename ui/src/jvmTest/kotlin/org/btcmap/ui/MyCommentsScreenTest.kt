package org.btcmap.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The my-comments screen: own comments render with place, text and date,
 * anonymity can be switched, and delete/restore update the row.
 */
class MyCommentsScreenTest {

    private val labels = TEST_MY_COMMENTS_LABELS

    private fun comment(
        id: Long,
        placeId: Long = 42,
        placeName: String = "Cafe",
        text: String = "Great coffee",
        createdAt: String = "2026-10-01T04:22:53.706Z",
        anonymous: Boolean = false,
        deleted: Boolean = false,
    ) = MyCommentUi(
        id = id,
        placeId = placeId,
        placeName = placeName,
        text = text,
        createdAt = createdAt,
        anonymous = anonymous,
        deleted = deleted,
    )

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun listsOwnCommentsWithPlaceDateAndAnonymity() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    MyCommentsScreen(
                        labels = labels,
                        load = {
                            listOf(
                                comment(1, text = "Great coffee"),
                                comment(
                                    2,
                                    placeName = "Bar",
                                    text = "Anonymous tip",
                                    createdAt = "2026-10-02T04:22:53.706Z",
                                    anonymous = true,
                                    deleted = true,
                                ),
                            )
                        },
                        updateAnonymous = { _, _ -> },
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
            onNodeWithText("Anonymous tip").assertExists()
            onNodeWithText("date:2026-10-01T04:22:53.706Z").assertExists()
            onNodeWithText("Deleted").assertExists()
            onNodeWithTag(MY_COMMENTS_PUBLIC_TAG_PREFIX + 1L).assertExists()
            onNodeWithTag(MY_COMMENTS_ANONYMOUS_TAG_PREFIX + 1L).assertExists()
            onNodeWithTag(MY_COMMENTS_RESTORE_TAG_PREFIX + 2L).assertExists()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun switchingAnonymityUpdatesTheComment() {
        val updates = mutableListOf<Pair<Long, Boolean>>()
        runComposeUiTest {
            setContent {
                AppTheme {
                    MyCommentsScreen(
                        labels = labels,
                        load = { listOf(comment(1, anonymous = true)) },
                        updateAnonymous = { id, anonymous -> updates += id to anonymous },
                        delete = {},
                        restore = {},
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Great coffee").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithTag(MY_COMMENTS_PUBLIC_TAG_PREFIX + 1L).performClick()
            waitUntil(timeoutMillis = 5_000) { updates.isNotEmpty() }
        }
        assertEquals(listOf(1L to false), updates)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun deleteMarksDeletedAndRestoreClearsIt() {
        val deleted = mutableListOf<Long>()
        val restored = mutableListOf<Long>()
        runComposeUiTest {
            setContent {
                AppTheme {
                    MyCommentsScreen(
                        labels = labels,
                        load = { listOf(comment(1)) },
                        updateAnonymous = { _, _ -> },
                        delete = { deleted += it.id },
                        restore = { restored += it.id },
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Great coffee").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithTag(MY_COMMENTS_DELETE_TAG_PREFIX + 1L).performClick()
            onNodeWithTag(MY_COMMENTS_DELETE_CONFIRM_TAG_PREFIX + 1L).performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Deleted").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithTag(MY_COMMENTS_RESTORE_TAG_PREFIX + 1L).performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Deleted").fetchSemanticsNodes().isEmpty()
            }
            onNodeWithTag(MY_COMMENTS_DELETE_TAG_PREFIX + 1L).assertExists()
        }
        assertEquals(listOf(1L), deleted)
        assertEquals(listOf(1L), restored)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun loadFailure_showsTheRetryAction() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    MyCommentsScreen(
                        labels = labels,
                        load = { error("offline") },
                        updateAnonymous = { _, _ -> },
                        delete = {},
                        restore = {},
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Couldn't load your comments")
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            onNodeWithText("Retry").assertIsDisplayed()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun restoreFailure_showsTheErrorBanner() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    MyCommentsScreen(
                        labels = labels,
                        load = { listOf(comment(7, deleted = true)) },
                        updateAnonymous = { _, _ -> },
                        delete = {},
                        restore = { error("forbidden") },
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Great coffee").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithTag(MY_COMMENTS_RESTORE_TAG_PREFIX + 7L).performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Couldn't restore the comment")
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            onNodeWithTag(MY_COMMENTS_ERROR_TAG).assertIsDisplayed()
            assertTrue(onAllNodesWithText("Deleted").fetchSemanticsNodes().isNotEmpty())
        }
    }
}
