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
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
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
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                        )
                    }
                }
            }
            val bounds = onNodeWithTag(AREA_HEADER_TAG).getBoundsInRoot()
            // The round icon is centred between the window edge and the text,
            // while the description stays in the capped and centred body.
            val description = onNodeWithTag(AREA_DESCRIPTION_TAG).getBoundsInRoot()
            assertEquals(96f, bounds.right.value - bounds.left.value, 2f)
            assertEquals(96f, bounds.bottom.value - bounds.top.value, 2f)
            assertEquals(
                description.left.value / 2f,
                (bounds.left.value + bounds.right.value) / 2f,
                2f,
            )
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
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                        )
                    }
                }
            }
            // The wide body grows to AREA_WIDE_MAX_WIDTH (1000dp) and centres
            // in the 1024dp canvas; the round icon shifts into the centring
            // margin so it stays centred between the window edge and the text.
            val header = onNodeWithTag(AREA_HEADER_TAG).getBoundsInRoot()
            assertEquals(96f, header.right.value - header.left.value, 2f)
            assertEquals(96f, header.bottom.value - header.top.value, 2f)

            // Description sits beside the round icon instead of leaving empty
            // space to its right; events move to the right pane.
            val description = onNodeWithTag(AREA_DESCRIPTION_TAG).getBoundsInRoot()
            assertTrue(
                description.left > header.right,
                "description should start to the right of the icon",
            )
            val iconCentre = (header.left.value + header.right.value) / 2f
            assertEquals(
                description.left.value / 2f,
                iconCentre,
                2f,
                "icon should be centred between the screen edge and the description",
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
                        onClaimArea = { helpClicks++ },
                    )
                }
            }
            onNodeWithTag(AREA_MAINTAINERS_TITLE_TAG).assertIsDisplayed()
            onNodeWithText("Alice").assertIsDisplayed()
            onNodeWithText("@alice").assertIsDisplayed()
            onNodeWithText("bob").assertIsDisplayed()
            onAllNodesWithTag(AREA_MAINTAINER_ROW_TAG).assertCountEquals(2)
            onNodeWithTag(AREA_CLAIM_PANEL_TAG).assertDoesNotExist()
            onNodeWithText("I want to help").assertIsDisplayed()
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
            onNodeWithTag(AREA_MAINTAINERS_TITLE_TAG).assertDoesNotExist()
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
                    )
                }
            }
            onNodeWithTag(AREA_ISSUES_PANEL_TAG).assertIsDisplayed()
            onNodeWithTag(AREA_ISSUES_TITLE_TAG, useUnmergedTree = true)
                .assertTextContains("Issues (385)")
            onNodeWithText("See issues").assertIsDisplayed()
            onNodeWithTag(AREA_ISSUE_CARD_TAG).assertDoesNotExist()
            onNodeWithTag(AREA_ISSUES_PANEL_TAG).performClick()
            onNodeWithTag(AREA_SEE_ISSUES_BUTTON_TAG).performClick()
        }
        assertEquals(2, clicks)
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
            onNodeWithTag(AREA_MAINTAINERS_TITLE_TAG).assertDoesNotExist()
            onNodeWithTag(AREA_CLAIM_PANEL_TAG).assertDoesNotExist()
        }
    }

    private fun strings() = AreaStrings(
        readMore = "Read more",
        collapse = "Collapse",
        boostedMerchants = "Boosted merchants",
        events = "Events",
        maintainers = "Maintainers",
        noMaintainersTitle = "No maintainers yet",
        noMaintainersBody = { "No one is maintaining $it yet." },
        claimArea = { "Claim $it" },
        wantToHelp = "I want to help",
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
