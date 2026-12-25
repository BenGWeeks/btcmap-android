package org.btcmap.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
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
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import org.btcmap.db.table.area.AreaGeometry

/**
 * The manage-submissions screen: open submissions render with their category,
 * origin and date, the ticket action opens the review issue, revoking removes
 * the row after confirmation, and the empty and failure states are shown.
 */
class ManageSubmissionsScreenTest {

    private val labels = ManageSubmissionsLabels(
        empty = "No open submissions",
        failed = "Couldn't load the submissions",
        retry = "Retry",
        date = { "date:$it" },
        viewTicket = "View ticket",
        filterTitle = "Filters",
        filterDate = "Date",
        filterArea = "Area",
        filterOrigin = "Origin",
        filterOff = "Off",
        filterOneDay = "1 day",
        filterSevenDays = "7 days",
        filterThirtyDays = "30 days",
        filterClear = "Clear",
        filterDone = "Done",
        areaSearch = "Search areas",
        areaNoMatches = "No matching areas",
        add = "Add",
        removeArea = { "Remove $it" },
        earth = "Earth",
    )

    private fun submission(
        id: Long,
        name: String,
        origin: String = "user",
        category: String = "cafe",
        ticketUrl: String? = null,
        createdAt: String = "2026-08-25T02:25:35.917Z",
        lat: Double = 18.2649,
        lon: Double = 98.5013,
    ) = ManageSubmissionUi(
        id = id,
        origin = origin,
        name = name,
        category = category,
        lat = lat,
        lon = lon,
        createdAt = createdAt,
        ticketUrl = ticketUrl,
    )

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun listsOpenSubmissionsWithCategoryOriginAndDate() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    ManageSubmissionsScreen(
                        labels = labels,
                        load = {
                            listOf(
                                submission(1, "Satoshi Cafe", origin = "square", category = "cafe"),
                                submission(2, "Barber Shop", origin = "user", category = "beauty_and_barber_shops"),
                            )
                        },
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Barber Shop").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Satoshi Cafe").assertIsDisplayed()
            onNodeWithText("cafe · square · date:2026-08-25T02:25:35.917Z")
                .assertIsDisplayed()
            onNodeWithText("Barber Shop").assertIsDisplayed()
            onNodeWithText("beauty and barber shops · user · date:2026-08-25T02:25:35.917Z")
                .assertIsDisplayed()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun viewTicket_opensTheTicketUrl() {
        val ticketUrl = "https://gitea.btcmap.org/teambtcmap/btcmap-data/issues/24272"
        val withTicket = submission(1, "Satoshi Cafe", ticketUrl = ticketUrl)
        var opened: String? = null
        runComposeUiTest {
            setContent {
                AppTheme {
                    ManageSubmissionsScreen(
                        labels = labels,
                        load = { listOf(withTicket) },
                        onOpenTicket = { opened = it },
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Satoshi Cafe").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithTag(MANAGE_SUBMISSIONS_TICKET_TAG_PREFIX + withTicket.id).performClick()
        }
        assertEquals(ticketUrl, opened)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun dateFilter_hidesSubmissionsOlderThanTheWindow() {
        val now = Clock.System.now()
        val recent = submission(
            1,
            "Recent Cafe",
            createdAt = (now - 12.hours).toString(),
        )
        val old = submission(
            2,
            "Old Cafe",
            createdAt = (now - 10.days).toString(),
        )
        runComposeUiTest {
            setContent {
                AppTheme {
                    FilterableManageSubmissions(
                        labels = labels,
                        load = { listOf(recent, old) },
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Old Cafe").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithTag(MANAGE_SUBMISSIONS_FILTER_TAG).performClick()
            onNodeWithTag(
                MANAGE_SUBMISSIONS_DATE_OPTION_TAG_PREFIX +
                    ManageSubmissionDateFilter.OneDay.name,
            ).performClick()
            onNodeWithText("Done").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Old Cafe").fetchSemanticsNodes().isEmpty()
            }
            onNodeWithText("Recent Cafe").assertIsDisplayed()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun originFilter_showsOnlyTheChosenOriginAndCanBeCleared() {
        val userSubmission = submission(1, "User Cafe", origin = "user")
        val squareSubmission = submission(2, "Square Cafe", origin = "square")
        runComposeUiTest {
            setContent {
                AppTheme {
                    FilterableManageSubmissions(
                        labels = labels,
                        load = { listOf(userSubmission, squareSubmission) },
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Square Cafe").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithTag(MANAGE_SUBMISSIONS_FILTER_TAG).performClick()
            onNodeWithTag(MANAGE_SUBMISSIONS_ORIGIN_OPTION_TAG_PREFIX + "square")
                .performClick()
            onNodeWithText("Done").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("User Cafe").fetchSemanticsNodes().isEmpty()
            }
            onNodeWithText("Square Cafe").assertIsDisplayed()

            onNodeWithTag(MANAGE_SUBMISSIONS_FILTER_TAG).performClick()
            onNodeWithTag(MANAGE_SUBMISSIONS_ORIGIN_OPTION_TAG_PREFIX + "off")
                .performClick()
            onNodeWithText("Done").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("User Cafe").fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun areaFilter_keepsSubmissionsInsideTheChosenAreas() {
        val inside = submission(1, "Inside Cafe", lat = 5.0, lon = 5.0)
        val outside = submission(2, "Outside Cafe", lat = 20.0, lon = 20.0)
        val area = ManageSubmissionAreaUi(
            id = 10L,
            name = "Test Area",
            geometry = AreaGeometry.parse(
                """{"type":"Polygon","coordinates":[[[0,0],[10,0],[10,10],[0,10],[0,0]]]}""",
            ),
        )
        runComposeUiTest {
            setContent {
                AppTheme {
                    FilterableManageSubmissions(
                        labels = labels,
                        load = { listOf(inside, outside) },
                        loadAreas = { listOf(area) },
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Outside Cafe").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithTag(MANAGE_SUBMISSIONS_FILTER_TAG).performClick()
            onNodeWithTag(MANAGE_SUBMISSIONS_AREA_ADD_TAG).performClick()
            onNodeWithTag(MANAGE_SUBMISSIONS_AREA_OPTION_TAG_PREFIX + area.id).performClick()
            onNodeWithText("Done").performClick()
            onNodeWithTag(MANAGE_SUBMISSIONS_AREA_CHIP_TAG_PREFIX + area.id)
                .assertIsDisplayed()
            onNodeWithText("Done").performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Outside Cafe").fetchSemanticsNodes().isEmpty()
            }
            onNodeWithText("Inside Cafe").assertIsDisplayed()
        }
    }

    @Test
    fun actionBarTitle_listsActiveFiltersAfterTheTitle() {
        val state = ManageSubmissionsFilterState()
        val area = ManageSubmissionAreaUi(
            id = 10L,
            name = "France",
            geometry = AreaGeometry.parse(
                """{"type":"Polygon","coordinates":[[[0,0],[10,0],[10,10],[0,10],[0,0]]]}""",
            ),
        )
        assertEquals(
            "Manage submissions",
            manageSubmissionsActionBarTitle("Manage submissions", labels, state),
        )

        state.areas = listOf(area)
        state.filters = ManageSubmissionFilters(
            date = ManageSubmissionDateFilter.OneDay,
            areaIds = setOf(area.id),
            origin = "square",
        )

        assertEquals(
            "Manage submissions (1 day, square, France)",
            manageSubmissionsActionBarTitle("Manage submissions", labels, state),
        )
    }

    @Test
    fun filterManageSubmissions_combinesAllThreeFilters() {
        val now = Instant.parse("2026-12-25T12:00:00Z")
        val areaOne = ManageSubmissionAreaUi(
            id = 1L,
            name = "Area One",
            geometry = AreaGeometry.parse(
                """{"type":"Polygon","coordinates":[[[0,0],[10,0],[10,10],[0,10],[0,0]]]}""",
            ),
        )
        val areaTwo = ManageSubmissionAreaUi(
            id = 2L,
            name = "Area Two",
            geometry = AreaGeometry.parse(
                """{"type":"Polygon","coordinates":[[[20,20],[30,20],[30,30],[20,30],[20,20]]]}""",
            ),
        )
        val inOne = submission(1, "One", origin = "square", createdAt = now.toString()).copy(
            lat = 5.0,
            lon = 5.0,
        )
        val inTwo = submission(2, "Two", origin = "user", createdAt = now.toString()).copy(
            lat = 25.0,
            lon = 25.0,
        )
        val old = submission(
            3,
            "Old",
            origin = "square",
            createdAt = (now - 20.days).toString(),
        ).copy(lat = 5.0, lon = 5.0)
        val otherOrigin = submission(
            4,
            "Other",
            origin = "btcmap-website",
            createdAt = now.toString(),
        ).copy(lat = 5.0, lon = 5.0)

        val all = listOf(inOne, inTwo, old, otherOrigin)
        val areas = listOf(areaOne, areaTwo)

        assertEquals(
            all,
            filterManageSubmissions(
                all,
                areas,
                ManageSubmissionFilters(
                    date = ManageSubmissionDateFilter.ThirtyDays,
                    areaIds = setOf(1L, 2L),
                ),
                now = now,
            ),
        )
        assertEquals(
            listOf(inTwo),
            filterManageSubmissions(
                all,
                areas,
                ManageSubmissionFilters(areaIds = setOf(2L)),
                now = now,
            ),
        )
        assertEquals(
            listOf(inOne, old),
            filterManageSubmissions(
                all,
                areas,
                ManageSubmissionFilters(origin = "square"),
                now = now,
            ),
        )
        assertEquals(
            listOf(inOne),
            filterManageSubmissions(
                all,
                areas,
                ManageSubmissionFilters(
                    date = ManageSubmissionDateFilter.SevenDays,
                    areaIds = setOf(1L),
                    origin = "square",
                ),
                now = now,
            ),
        )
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
                        ManageSubmissionsScreen(
                            labels = labels,
                            load = { listOf(submission(1, "Satoshi Cafe")) },
                            map = { _, _ -> banners++ },
                            overviewMap = { _, _, _, _, _, _ -> paneRendered = true },
                        )
                    }
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Satoshi Cafe").fetchSemanticsNodes().isNotEmpty()
            }
            assertTrue(banners > 0)
            assertTrue(!paneRendered)
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun wideWindow_plotsSubmissionsAndSelectionFiltersThem() {
        var banners = 0
        var paneSubmissions: List<ManageSubmissionUi> = emptyList()
        var paneFit: List<ManageSubmissionUi> = emptyList()
        var selected: Long? = null
        var deselect: (() -> Unit)? = null
        val first = submission(1, "Satoshi Cafe")
        val second = submission(2, "Barber Shop")
        runComposeUiTest {
            setContent {
                AppTheme {
                    Box(Modifier.requiredSize(1200.dp, 800.dp)) {
                        ManageSubmissionsScreen(
                            labels = labels,
                            load = { listOf(first, second) },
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
                onAllNodesWithTag(MANAGE_SUBMISSIONS_CARD_TAG_PREFIX + first.id)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            assertEquals(0, banners)
            assertEquals(listOf(first, second), paneSubmissions)
            assertEquals(listOf(first, second), paneFit)
            assertEquals(null, selected)

            onNodeWithTag(MANAGE_SUBMISSIONS_CARD_TAG_PREFIX + first.id).performClick()
            waitUntil(timeoutMillis = 5_000) { selected == first.id }
            assertEquals(listOf(first), paneSubmissions)
            assertEquals(listOf(first, second), paneFit)

            runOnIdle { deselect?.invoke() }
            waitUntil(timeoutMillis = 5_000) { selected == null }
            assertEquals(listOf(first, second), paneSubmissions)
        }
    }

    @Composable
    private fun FilterableManageSubmissions(
        labels: ManageSubmissionsLabels,
        load: suspend () -> List<ManageSubmissionUi>,
        loadAreas: suspend () -> List<ManageSubmissionAreaUi> = { emptyList() },
    ) {
        val state = rememberManageSubmissionsFilterState(loadAreas = loadAreas)
        Column(modifier = Modifier.fillMaxSize()) {
            ManageSubmissionsFilterActions(state = state, labels = labels)
            Box(modifier = Modifier.weight(1f)) {
                ManageSubmissionsScreen(
                    labels = labels,
                    load = load,
                    filterState = state,
                )
            }
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun showsTheEmptyState() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    ManageSubmissionsScreen(
                        labels = labels,
                        load = { emptyList() },
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("No open submissions").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("No open submissions").assertIsDisplayed()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun loadFailure_showsTheRetryAction() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    ManageSubmissionsScreen(
                        labels = labels,
                        load = { error("offline") },
                    )
                }
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Couldn't load the submissions")
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            onNodeWithText("Retry").assertIsDisplayed()
        }
    }
}
