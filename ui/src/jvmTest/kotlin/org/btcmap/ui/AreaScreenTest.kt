package org.btcmap.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.btcmap.api.AreaActivityChange
import org.btcmap.api.AreaActivityItem
import org.btcmap.api.GetEventsItem
import org.btcmap.api.PublicUser
import org.btcmap.area.AreaIssues
import org.btcmap.area.AreaPlaceIssue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

/**
 * The area body caps and centres on a wide window, splits into two panes at the
 * expanded breakpoint, and shows maintainers or the claim panel when there are
 * none.
 */
@OptIn(ExperimentalTestApi::class)
class AreaScreenTest {

    private val event = GetEventsItem(
        id = 10L,
        lat = 48.85,
        lon = 2.35,
        name = "Paris Meetup",
        website = null,
        type = "meetup",
        description = null,
        startsAt = Instant.parse("2999-01-01T18:00:00Z"),
        endsAt = null,
        placeOsmId = null,
    )

    @Test
    fun mediumWindow_capsAndCentresTheBody() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    Box(Modifier.requiredSize(700.dp, 800.dp)) {
                        AreaScreen(
                            areaName = "Grand Paris",
                            description = "A place to spend sats.",
                            websiteText = null,
                            boostedMerchants = emptyList(),
                            events = emptyList(),
                            issues = null,
                            offlineState = null,
                            offlineStyleMatches = { true },
                            strings = strings(),
                            onOpenPlace = {},
                            onOpenEvent = {},
                            onOpenIssues = {},
                            onDownload = {},
                            onDelete = {},
                            iconUrl = "file:///nonexistent.png",
                            maintainers = emptyList(),
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                        )
                    }
                }
            }
            val bounds = onNodeWithTag(AREA_HEADER_TAG).getBoundsInRoot()
            // The round icon lines up with the body's content edge, while the
            // description sits beside it in the capped and centred body.
            val description = onNodeWithTag(AREA_DESCRIPTION_TAG).getBoundsInRoot()
            val claimPanel = onNodeWithTag(AREA_CLAIM_PANEL_TAG).getBoundsInRoot()
            assertEquals(96f, bounds.right.value - bounds.left.value, 2f)
            assertEquals(96f, bounds.bottom.value - bounds.top.value, 2f)
            assertEquals(claimPanel.left.value, bounds.left.value, 2f)
            assertTrue(description.left > bounds.right, "description should sit beside the icon")
        }
    }

    @Test
    fun expandedWindow_splitsIntoTwoPanes() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    Box(Modifier.requiredSize(1024.dp, 800.dp)) {
                        AreaScreen(
                            areaName = "Grand Paris",
                            description = "A place to spend sats.",
                            websiteText = null,
                            boostedMerchants = emptyList(),
                            events = listOf(event),
                            issues = null,
                            offlineState = null,
                            offlineStyleMatches = { true },
                            strings = strings(),
                            onOpenPlace = {},
                            onOpenEvent = {},
                            onOpenIssues = {},
                            onDownload = {},
                            onDelete = {},
                            iconUrl = "file:///nonexistent.png",
                            maintainers = emptyList(),
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                        )
                    }
                }
            }
            // The wide body grows to AREA_WIDE_MAX_WIDTH (1000dp) and centres
            // in the 1024dp canvas; the round icon lines up with that body's
            // content edge.
            val header = onNodeWithTag(AREA_HEADER_TAG).getBoundsInRoot()
            assertEquals(72f, header.right.value - header.left.value, 2f)
            assertEquals(72f, header.bottom.value - header.top.value, 2f)
            val claimPanel = onNodeWithTag(AREA_CLAIM_PANEL_TAG).getBoundsInRoot()
            assertEquals(claimPanel.left.value, header.left.value, 2f)

            // Description sits beside the round icon instead of leaving empty
            // space to its right; events move to the right pane.
            val description = onNodeWithTag(AREA_DESCRIPTION_TAG).getBoundsInRoot()
            assertTrue(
                description.left > header.right,
                "description should start to the right of the icon",
            )
            val eventCard = onNodeWithTag(AREA_EVENT_CARD_TAG).getBoundsInRoot()
            assertTrue(
                eventCard.left > description.right,
                "event pane should sit to the right of the description",
            )
        }
    }

    @Test
    fun extraWideWindow_withMap_showsMapColumnOnTheLeft() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    Box(Modifier.requiredSize(1600.dp, 1000.dp)) {
                        AreaScreen(
                            areaName = "Grand Paris",
                            description = "A place to spend sats.",
                            websiteText = null,
                            boostedMerchants = emptyList(),
                            events = listOf(event),
                            issues = null,
                            offlineState = null,
                            offlineStyleMatches = { true },
                            strings = strings(),
                            onOpenPlace = {},
                            onOpenEvent = {},
                            onOpenIssues = {},
                            onDownload = {},
                            onDelete = {},
                            map = { modifier -> Box(modifier) },
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                        )
                    }
                }
            }
            onNodeWithTag(AREA_MAP_TAG).assertExists()
            onNodeWithTag(AREA_DESCRIPTION_TAG).assertExists()
            onNodeWithTag(AREA_EVENT_CARD_TAG).assertExists()

            // The map is a compact 4:3 preview in a fixed-width column; the
            // overview takes the lion's share and the sidebar stays narrower.
            val map = onNodeWithTag(AREA_MAP_TAG).getBoundsInRoot()
            assertEquals(300f, map.right.value - map.left.value, 2f)
            assertEquals(225f, map.bottom.value - map.top.value, 2f)
            val description = onNodeWithTag(AREA_DESCRIPTION_TAG).getBoundsInRoot()
            val eventCard = onNodeWithTag(AREA_EVENT_CARD_TAG).getBoundsInRoot()
            assertTrue(description.left > map.right, "description should sit beside the map")
            assertTrue(eventCard.left > description.right, "event pane should sit right of the overview")
        }
    }

    @Test
    fun extraWideWindow_withoutMap_keepsTwoColumns() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    Box(Modifier.requiredSize(1600.dp, 1000.dp)) {
                        AreaScreen(
                            areaName = "Grand Paris",
                            description = "A place to spend sats.",
                            websiteText = null,
                            boostedMerchants = emptyList(),
                            events = listOf(event),
                            issues = null,
                            offlineState = null,
                            offlineStyleMatches = { true },
                            strings = strings(),
                            onOpenPlace = {},
                            onOpenEvent = {},
                            onOpenIssues = {},
                            onDownload = {},
                            onDelete = {},
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                        )
                    }
                }
            }
            onNodeWithTag(AREA_MAP_TAG).assertDoesNotExist()
            onNodeWithTag(AREA_EVENT_CARD_TAG).assertExists()
        }
    }

    @Test
    fun activityGlyph_usesTheSummaryVerb() {
        fun item(summary: String, changes: List<AreaActivityChange> = emptyList()) = AreaActivityItem(
            placeId = 1,
            placeName = "Cafe",
            osmType = "node",
            osmId = 1,
            version = 1,
            changesetId = null,
            osmUserId = null,
            osmUserName = "alice",
            osmUrl = "https://www.openstreetmap.org/node/1",
            summary = summary,
            changes = changes,
            date = "2026-04-20T12:00:00Z",
        )

        assertEquals("edit", item("alice updated 3 tags for Cafe").activityGlyph())
        assertEquals("add_location", item("alice added Cafe").activityGlyph())
        assertEquals(
            "add_location",
            item("alice added website = https://cafe.example for Cafe").activityGlyph(),
        )
        assertEquals("history", item("alice changed website for Cafe").activityGlyph())
        assertEquals(
            "verified",
            item(
                "alice verified Cafe",
                listOf(
                    AreaActivityChange(
                        AreaActivityChange.TYPE_TAG_CHANGED,
                        "check_date",
                        "2025-01-01",
                        "2026-01-01",
                        "Changed check_date",
                    ),
                ),
            ).activityGlyph(),
        )
    }

    @Test
    fun activity_showsRecentEditsAndOpensOsm() {
        val item = AreaActivityItem(
            placeId = 38625,
            placeName = "Example Cafe",
            osmType = "node",
            osmId = 123456789,
            version = 3,
            changesetId = 987654,
            osmUserId = 12345,
            osmUserName = "alice",
            osmUrl = "https://www.openstreetmap.org/node/123456789",
            summary = "alice changed website for Example Cafe",
            changes = listOf(
                AreaActivityChange(
                    type = AreaActivityChange.TYPE_TAG_CHANGED,
                    key = "website",
                    oldValue = "https://old.example",
                    newValue = "https://new.example",
                    description = "Changed website",
                ),
            ),
            date = "2026-04-20T12:00:00Z",
        )
        var opened: AreaActivityItem? = null
        runComposeUiTest {
            setContent {
                AppTheme {
                    AreaScreen(
                        areaName = "Grand Paris",
                        description = "A place to spend sats.",
                        websiteText = null,
                        boostedMerchants = emptyList(),
                        events = emptyList(),
                        activity = listOf(item),
                        onOpenActivity = { opened = it },
                        issues = null,
                        offlineState = null,
                        offlineStyleMatches = { true },
                        strings = strings(),
                        onOpenPlace = {},
                        onOpenEvent = {},
                        onOpenIssues = {},
                        onDownload = {},
                        onDelete = {},
                    )
                }
            }
            onNodeWithTag(AREA_ACTIVITY_TITLE_TAG).assertIsDisplayed()
            onNodeWithTag(AREA_ACTIVITY_CARD_TAG).assertIsDisplayed()
            onNodeWithText("alice changed website for Example Cafe").assertIsDisplayed()
            onNodeWithText("2 hours ago").assertIsDisplayed()
            onNodeWithTag(AREA_ACTIVITY_ROW_TAG).performClick()
        }
        assertEquals(item, opened)
    }

    @Test
    fun activity_showsFiveByDefaultAndExpandsToAll() {
        val items = (1..7).map { index ->
            AreaActivityItem(
                placeId = index.toLong(),
                placeName = "Place $index",
                osmType = "node",
                osmId = index.toLong(),
                version = 1,
                changesetId = null,
                osmUserId = null,
                osmUserName = "alice",
                osmUrl = "https://www.openstreetmap.org/node/$index",
                summary = "alice updated Place $index",
                changes = emptyList(),
                date = "2026-04-20T12:00:00Z",
            )
        }
        runComposeUiTest {
            setContent {
                AppTheme {
                    AreaScreen(
                        areaName = "Grand Paris",
                        description = "A place to spend sats.",
                        websiteText = null,
                        boostedMerchants = emptyList(),
                        events = emptyList(),
                        activity = items,
                        issues = null,
                        offlineState = null,
                        offlineStyleMatches = { true },
                        strings = strings(),
                        onOpenPlace = {},
                        onOpenEvent = {},
                        onOpenIssues = {},
                        onDownload = {},
                        onDelete = {},
                    )
                }
            }
            onAllNodesWithTag(AREA_ACTIVITY_ROW_TAG).assertCountEquals(5)
            onNodeWithText("alice updated Place 6").assertDoesNotExist()
            onNodeWithTag(AREA_ACTIVITY_EXPAND_TAG).performClick()
            onAllNodesWithTag(AREA_ACTIVITY_ROW_TAG).assertCountEquals(7)
            onNodeWithText("alice updated Place 6").assertIsDisplayed()
            onNodeWithText("alice updated Place 7").assertIsDisplayed()
            onNodeWithText("Show less").assertIsDisplayed()
            onNodeWithTag(AREA_ACTIVITY_EXPAND_TAG).performClick()
            onAllNodesWithTag(AREA_ACTIVITY_ROW_TAG).assertCountEquals(5)
        }
    }

    @Test
    fun maintainers_areListedWithHelpButton() {
        var helpClicks = 0
        runComposeUiTest {
            setContent {
                AppTheme {
                    AreaScreen(
                        areaName = "Grand Paris",
                        description = "A place to spend sats.",
                        websiteText = null,
                        boostedMerchants = emptyList(),
                        events = emptyList(),
                        issues = null,
                        offlineState = null,
                        offlineStyleMatches = { true },
                        strings = strings(),
                        onOpenPlace = {},
                        onOpenEvent = {},
                        onOpenIssues = {},
                        onDownload = {},
                        onDelete = {},
                        maintainers = listOf(
                            PublicUser(id = 1L, name = "alice", displayName = "Alice"),
                            PublicUser(id = 2L, name = "bob"),
                        ),
                        verifiedAt = "2025-06-30",
                        onClaimArea = { helpClicks++ },
                    )
                }
            }
            onNodeWithTag(AREA_MAINTENANCE_TITLE_TAG).assertIsDisplayed()
            onNodeWithTag(AREA_MAINTAINERS_TITLE_TAG).assertIsDisplayed()
            onNodeWithText("Admins").assertIsDisplayed()
            onNodeWithText("Last verified 2025-06-30").assertIsDisplayed()
            val adminsLabel = onNodeWithTag(AREA_MAINTAINERS_TITLE_TAG).getBoundsInRoot()
            val verification = onNodeWithTag(AREA_VERIFICATION_TAG).getBoundsInRoot()
            assertTrue(
                adminsLabel.top < verification.top,
                "admins should appear above the verification row",
            )
            // Maintainers are shown as avatars only, with the full name kept
            // for accessibility.
            onNodeWithContentDescription("Alice").assertIsDisplayed()
            onNodeWithContentDescription("bob").assertIsDisplayed()
            onNodeWithText("Alice").assertDoesNotExist()
            onNodeWithText("@alice").assertDoesNotExist()
            onNodeWithText("bob").assertDoesNotExist()
            onAllNodesWithTag(AREA_MAINTAINER_ROW_TAG).assertCountEquals(2)
            onNodeWithTag(AREA_CLAIM_PANEL_TAG).assertDoesNotExist()
            onNodeWithText("I want to help").assertIsDisplayed()
            val card = onNodeWithTag(AREA_ISSUES_PANEL_TAG).getBoundsInRoot()
            val help = onNodeWithTag(AREA_HELP_BUTTON_TAG).getBoundsInRoot()
            val firstMaintainer = onAllNodesWithTag(AREA_MAINTAINER_ROW_TAG)[0].getBoundsInRoot()
            assertTrue(
                firstMaintainer.top >= card.top && firstMaintainer.bottom <= card.bottom,
                "maintainer avatars should sit inside the maintenance card",
            )
            assertTrue(
                help.top >= card.top && help.bottom <= card.bottom,
                "help action should sit inside the maintenance card",
            )
            onNodeWithTag(AREA_HELP_BUTTON_TAG).performClick()
        }
        assertEquals(1, helpClicks)
    }

    @Test
    fun noMaintainers_showsClaimCallToAction() {
        var claimClicks = 0
        runComposeUiTest {
            setContent {
                AppTheme {
                    AreaScreen(
                        areaName = "Grand Paris",
                        description = "A place to spend sats.",
                        websiteText = null,
                        boostedMerchants = emptyList(),
                        events = emptyList(),
                        issues = null,
                        offlineState = null,
                        offlineStyleMatches = { true },
                        strings = strings(),
                        onOpenPlace = {},
                        onOpenEvent = {},
                        onOpenIssues = {},
                        onDownload = {},
                        onDelete = {},
                        maintainers = emptyList(),
                        onClaimArea = { claimClicks++ },
                    )
                }
            }
            onNodeWithTag(AREA_CLAIM_PANEL_TAG).assertIsDisplayed()
            onNodeWithText("No maintainers yet").assertIsDisplayed()
            onNodeWithText("No one is maintaining Grand Paris yet.").assertIsDisplayed()
            onNodeWithText("Claim Grand Paris").assertIsDisplayed()
            onNodeWithTag(AREA_MAINTENANCE_TITLE_TAG).assertDoesNotExist()
            onNodeWithTag(AREA_CLAIM_BUTTON_TAG).performClick()
        }
        assertEquals(1, claimClicks)
    }

    @Test
    fun issues_showSummaryPanelAndOpenIssuesScreen() {
        var clicks = 0
        runComposeUiTest {
            setContent {
                AppTheme {
                    AreaScreen(
                        areaName = "Grand Paris",
                        description = "A place to spend sats.",
                        websiteText = null,
                        boostedMerchants = emptyList(),
                        events = emptyList(),
                        issues = AreaIssues(
                            rows = listOf(
                                AreaPlaceIssue("node", 1L, "Shop", "missing_icon", null),
                            ),
                            totalIssues = 385,
                        ),
                        offlineState = null,
                        offlineStyleMatches = { true },
                        strings = strings(),
                        onOpenPlace = {},
                        onOpenEvent = {},
                        onOpenIssues = { clicks++ },
                        onDownload = {},
                        onDelete = {},
                        verifiedAt = "2025-06-30",
                    )
                }
            }
            onNodeWithTag(AREA_MAINTENANCE_TITLE_TAG).assertIsDisplayed()
            onNodeWithText("Last verified 2025-06-30").assertIsDisplayed()
            val title = onNodeWithTag(AREA_MAINTENANCE_TITLE_TAG).getBoundsInRoot()
            val verification = onNodeWithTag(AREA_VERIFICATION_TAG, useUnmergedTree = true)
                .getBoundsInRoot()
            val card = onNodeWithTag(AREA_ISSUES_PANEL_TAG).getBoundsInRoot()
            assertTrue(title.top < card.top, "the heading should precede the maintenance card")
            assertTrue(
                verification.top >= card.top && verification.bottom <= card.bottom,
                "the verification date should sit inside the maintenance card",
            )
            onNodeWithTag(AREA_ISSUES_PANEL_TAG).assertIsDisplayed()
            onNodeWithTag(AREA_ISSUES_TITLE_TAG, useUnmergedTree = true)
                .assertTextContains("Issues (385)")
            onNodeWithText("See issues").assertIsDisplayed()
            onNodeWithTag(AREA_ISSUE_CARD_TAG).assertDoesNotExist()
            onNodeWithTag(AREA_ISSUES_ROW_TAG).performClick()
            onNodeWithTag(AREA_SEE_ISSUES_BUTTON_TAG).performClick()
        }
        assertEquals(2, clicks)
    }

    @Test
    fun maintenance_showsNotVerifiedWhenAreaNeverVerified() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    AreaScreen(
                        areaName = "Grand Paris",
                        description = "A place to spend sats.",
                        websiteText = null,
                        boostedMerchants = emptyList(),
                        events = emptyList(),
                        issues = AreaIssues(rows = emptyList(), totalIssues = 3),
                        offlineState = null,
                        offlineStyleMatches = { true },
                        strings = strings(),
                        onOpenPlace = {},
                        onOpenEvent = {},
                        onOpenIssues = {},
                        onDownload = {},
                        onDelete = {},
                        verifiedAt = null,
                    )
                }
            }
            onNodeWithTag(AREA_MAINTENANCE_TITLE_TAG).assertIsDisplayed()
            onNodeWithText("Not verified").assertIsDisplayed()
            onNodeWithTag(AREA_ISSUES_PANEL_TAG).assertIsDisplayed()
        }
    }

    @Test
    fun unloadedMaintainers_hideTheSectionAndCallToAction() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    AreaScreen(
                        areaName = "Grand Paris",
                        description = "A place to spend sats.",
                        websiteText = null,
                        boostedMerchants = emptyList(),
                        events = emptyList(),
                        issues = null,
                        offlineState = null,
                        offlineStyleMatches = { true },
                        strings = strings(),
                        onOpenPlace = {},
                        onOpenEvent = {},
                        onOpenIssues = {},
                        onDownload = {},
                        onDelete = {},
                        maintainers = null,
                    )
                }
            }
            onNodeWithTag(AREA_MAINTENANCE_TITLE_TAG).assertDoesNotExist()
            onNodeWithTag(AREA_CLAIM_PANEL_TAG).assertDoesNotExist()
        }
    }

    private fun strings() = AreaStrings(
        readMore = "Read more",
        collapse = "Collapse",
        boostedMerchants = "Boosted merchants",
        events = "Events",
        activity = "Activity",
        activityTime = { "2 hours ago" },
        activityShowAll = "Show all",
        activityShowLess = "Show less",
        admins = "Admins",
        maintenance = "Maintenance",
        noMaintainersTitle = "No maintainers yet",
        noMaintainersBody = { "No one is maintaining $it yet." },
        claimArea = { "Claim $it" },
        wantToHelp = "I want to help",
        verifiedAt = { "Last verified $it" },
        notVerified = "Not verified",
        seeIssues = "See issues",
        offlineMap = "Offline map",
        offlineDownload = "Download",
        offlineDownloadAgain = "Download again",
        offlineDelete = "Delete",
        cancel = "Cancel",
        boosted = "Boosted",
        boostedUntil = { "Boosted until $it" },
        issues = { shown, total -> if (shown < total) "$shown of $total issues" else "Issues ($total)" },
        issueDescription = { it },
        offlineStatusDownloading = { "Downloading $it" },
        offlineStatusProgress = { percent, size -> "$percent% of $size" },
        offlineStatusDownloaded = { size, min, max -> "$size ($min-$max)" },
        offlineStyleMismatch = "Style mismatch",
        offlineStatusFailed = { it },
        offlineDialogDescription = { it },
        offlineDialogStyle = { it },
        offlineDialogMaxZoom = { "Zoom $it" },
        offlineDialogEstimatedSize = { it },
        offlineDialogTooLarge = { it },
        offlineDialogEstimateNote = "Estimate",
        formatBytes = { it.toString() },
    )
}
