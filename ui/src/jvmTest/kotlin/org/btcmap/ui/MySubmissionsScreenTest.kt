package org.btcmap.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The my-submissions list: fetched rows render with their category, date and
 * review status, an empty result shows the empty state, a failed load can be
 * retried, and the wide layout keeps the map pane in step with the selection.
 */
class MySubmissionsScreenTest {

    private val labels = TEST_MY_SUBMISSIONS_LABELS

    private val pending = MySubmissionUi(
        id = 1L,
        lat = 18.2649,
        lon = 98.5013,
        name = "Satoshi Cafe",
        category = "cafe",
        createdAt = "2026-08-25T02:25:35.917Z",
        status = MySubmissionStatus.Pending,
    )
    private val closed = MySubmissionUi(
        id = 2L,
        lat = 48.8566,
        lon = 2.3522,
        name = "Barber Shop",
        category = "beauty_and_barber_shops",
        createdAt = "2026-08-20T02:25:35.917Z",
        status = MySubmissionStatus.Closed,
    )
    private val revoked = MySubmissionUi(
        id = 3L,
        lat = 40.7128,
        lon = -74.0060,
        name = "Old Diner",
        category = "restaurant",
        createdAt = "2026-08-15T02:25:35.917Z",
        status = MySubmissionStatus.Revoked,
    )

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun rendersSubmissionsWithStatusAndMeta() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    MySubmissionsScreen(
                        labels = labels,
                        load = { listOf(pending, closed, revoked) },
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Satoshi Cafe").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Satoshi Cafe").assertIsDisplayed()
            onNodeWithText("cafe · date:2026-08-25T02:25:35.917Z").assertIsDisplayed()
            onNodeWithText("Pending review").assertIsDisplayed()
            onNodeWithText("Barber Shop").assertIsDisplayed()
            onNodeWithText("beauty and barber shops · date:2026-08-20T02:25:35.917Z")
                .assertIsDisplayed()
            onNodeWithText("Closed").assertIsDisplayed()
            onNodeWithText("Old Diner").assertIsDisplayed()
            onNodeWithText("Revoked").assertIsDisplayed()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun emptyList_showsTheEmptyState() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    MySubmissionsScreen(
                        labels = labels,
                        load = { emptyList() },
                    )
                }
            }
            onNodeWithText("You haven't submitted any places yet.").assertIsDisplayed()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun failedLoad_retriesIntoTheList() {
        var attempts = 0
        runComposeUiTest {
            setContent {
                AppTheme {
                    MySubmissionsScreen(
                        labels = labels,
                        load = {
                            attempts++
                            if (attempts == 1) throw RuntimeException("boom") else listOf(pending)
                        },
                    )
                }
            }
            onNodeWithTag(MY_SUBMISSIONS_RETRY_TAG).assertIsDisplayed()
            onNodeWithTag(MY_SUBMISSIONS_RETRY_TAG).performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Satoshi Cafe").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Satoshi Cafe").assertIsDisplayed()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun narrowWindow_keepsTheMapBannerOnEachCard() {
        var banners = 0
        var paneRendered = false
        runComposeUiTest {
            setContent {
                AppTheme {
                    Box(Modifier.requiredSize(400.dp, 800.dp)) {
                        MySubmissionsScreen(
                            labels = labels,
                            load = { listOf(pending, closed) },
                            map = { _, _ -> banners++ },
                            overviewMap = { _, _, _, _, _, _ -> paneRendered = true },
                        )
                    }
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Satoshi Cafe").fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals(true, banners > 0)
            assertEquals(false, paneRendered)
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun wideWindow_plotsSubmissionsAndSelectionFiltersThem() {
        var banners = 0
        var paneSubmissions: List<MySubmissionUi> = emptyList()
        var paneFit: List<MySubmissionUi> = emptyList()
        var selected: Long? = null
        var deselect: (() -> Unit)? = null
        runComposeUiTest {
            setContent {
                AppTheme {
                    Box(Modifier.requiredSize(1200.dp, 800.dp)) {
                        MySubmissionsScreen(
                            labels = labels,
                            load = { listOf(pending, closed) },
                            map = { _, _ -> banners++ },
                            overviewMap = { submissions, fitSubmissions, selectedId, _, onDeselect, _ ->
                                paneSubmissions = submissions
                                paneFit = fitSubmissions
                                selected = selectedId
                                deselect = onDeselect
                            },
                        )
                    }
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithTag(MY_SUBMISSIONS_CARD_TAG_PREFIX + pending.id)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            // The rail drops the per-card banners; the map pane shows them all.
            assertEquals(0, banners)
            assertEquals(listOf(pending, closed), paneSubmissions)
            assertEquals(listOf(pending, closed), paneFit)
            assertEquals(null, selected)

            // Picking a card leaves only that submission's pin on the map.
            onNodeWithTag(MY_SUBMISSIONS_CARD_TAG_PREFIX + pending.id).performClick()
            waitUntil(timeoutMillis = 5_000) { selected == pending.id }
            assertEquals(listOf(pending), paneSubmissions)
            assertEquals(listOf(pending, closed), paneFit)

            // A click on the map drops the selection and restores every pin.
            runOnIdle { deselect?.invoke() }
            waitUntil(timeoutMillis = 5_000) { selected == null }
            assertEquals(listOf(pending, closed), paneSubmissions)
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun wideWindow_withNoSubmissions_stillShowsTheMapPane() {
        var paneRendered = false
        runComposeUiTest {
            setContent {
                AppTheme {
                    Box(Modifier.requiredSize(1200.dp, 800.dp)) {
                        MySubmissionsScreen(
                            labels = labels,
                            load = { emptyList() },
                            overviewMap = { _, _, _, _, _, _ -> paneRendered = true },
                        )
                    }
                }
            }
            onNodeWithText("You haven't submitted any places yet.").assertIsDisplayed()
            assertEquals(true, paneRendered)
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun viewTicket_opensTheTicketUrlFromTheOverflow() {
        val ticketUrl = "https://gitea.btcmap.org/teambtcmap/btcmap-data/issues/24272"
        val withTicket = pending.copy(ticketUrl = ticketUrl)
        var opened: String? = null
        runComposeUiTest {
            setContent {
                AppTheme {
                    MySubmissionsScreen(
                        labels = labels,
                        load = { listOf(withTicket) },
                        onOpenTicket = { opened = it },
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithTag(MY_SUBMISSIONS_MENU_TAG_PREFIX + withTicket.id)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            onNodeWithTag(MY_SUBMISSIONS_MENU_TAG_PREFIX + withTicket.id).performClick()
            onNodeWithTag(MY_SUBMISSIONS_TICKET_TAG_PREFIX + withTicket.id).performClick()
        }
        assertEquals(ticketUrl, opened)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun withoutTicket_hidesTheOverflow() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    MySubmissionsScreen(
                        labels = labels,
                        load = { listOf(pending) },
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Satoshi Cafe").fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals(
                0,
                onAllNodesWithTag(MY_SUBMISSIONS_MENU_TAG_PREFIX + pending.id)
                    .fetchSemanticsNodes()
                    .size,
            )
        }
    }

    @Test
    fun status_derivesRevokedThenClosedThenPending() {
        assertEquals(
            MySubmissionStatus.Pending,
            MySubmissionStatus.fromSubmission(closedAt = null, revoked = false),
        )
        assertEquals(
            MySubmissionStatus.Closed,
            MySubmissionStatus.fromSubmission(closedAt = "2026-08-21T02:25:35.917Z", revoked = false),
        )
        assertEquals(
            MySubmissionStatus.Revoked,
            MySubmissionStatus.fromSubmission(closedAt = "2026-08-21T02:25:35.917Z", revoked = true),
        )
    }

    @Test
    fun metaTextOmitsABlankCategory() {
        val meta = submissionMetaText(
            pending.copy(category = "  "),
            labels,
        )

        assertEquals("date:2026-08-25T02:25:35.917Z", meta)
    }
}
