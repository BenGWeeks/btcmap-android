package org.btcmap.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import org.btcmap.area.AreaIssues
import org.btcmap.area.AreaPlaceIssue
import kotlin.test.Test
import kotlin.test.assertEquals

/** The area issues screen loads every page, shows the rows and opens them. */
@OptIn(ExperimentalTestApi::class)
class AreaIssuesScreenTest {

    private val labels = AreaIssuesLabels(
        total = { "Issues ($it)" },
        howToHelp = "How to help",
        empty = "No issues found",
        failed = "Couldn't load the issues",
        retry = "Retry",
        issueDescription = { code -> "issue:$code" },
    )

    private fun issue(id: Long, name: String, code: String = "missing_icon") = AreaPlaceIssue(
        elementOsmType = "node",
        elementOsmId = id,
        elementName = name,
        issueCode = code,
        placeIcon = null,
    )

    @Test
    fun loadsAllPagesAndOpensIssueAndHelp() {
        val offsets = mutableListOf<Long>()
        val opened = mutableListOf<Long>()
        var helpClicks = 0
        runComposeUiTest {
            setContent {
                AppTheme {
                    AreaIssuesScreen(
                        labels = labels,
                        load = { offset, _ ->
                            offsets += offset
                            if (offset == 0L) {
                                AreaIssues(
                                    rows = listOf(issue(1, "One"), issue(2, "Two")),
                                    totalIssues = 3,
                                )
                            } else {
                                AreaIssues(rows = listOf(issue(3, "Three")), totalIssues = 3)
                            }
                        },
                        onOpenIssue = { opened += it.elementOsmId },
                        onJoinUs = { helpClicks++ },
                        pageSize = 2,
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Three").fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals(listOf(0L, 2L), offsets)
            onNodeWithText("Issues (3)").assertIsDisplayed()
            onNodeWithText("One").assertIsDisplayed()
            onNodeWithText("Two").assertIsDisplayed()
            onNodeWithText("Three").assertIsDisplayed()
            onAllNodesWithTag(AREA_ISSUE_CARD_TAG)[0].performClick()
            onNodeWithText("How to help").performClick()
        }
        assertEquals(listOf(1L), opened)
        assertEquals(1, helpClicks)
    }

    @Test
    fun failedLoadOffersRetry() {
        var attempts = 0
        runComposeUiTest {
            setContent {
                AppTheme {
                    AreaIssuesScreen(
                        labels = labels,
                        load = { _, _ ->
                            attempts++
                            if (attempts == 1) error("boom")
                            AreaIssues(rows = listOf(issue(1, "One")), totalIssues = 1)
                        },
                        onOpenIssue = {},
                        onJoinUs = {},
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Couldn't load the issues").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithTag(AREA_ISSUES_RETRY_TAG).performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithTag(AREA_ISSUE_CARD_TAG).fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("One").assertIsDisplayed()
        }
        assertEquals(2, attempts)
    }
}
