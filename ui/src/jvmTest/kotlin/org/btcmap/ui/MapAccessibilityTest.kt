package org.btcmap.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import org.btcmap.i18n.Strings
import org.btcmap.map.MapArea
import org.btcmap.settings.MapStyle
import org.btcmap.ui.map.AreaChipPalette
import org.btcmap.ui.map.AreaChips
import org.btcmap.ui.map.SearchOverlay

@OptIn(ExperimentalTestApi::class)
class MapAccessibilityTest {
    private val labels = appLabels(
        strings = Strings.forLocale("en"),
        currentStyle = MapStyle.Auto,
        formatNumber = { value, _ -> value.toString() },
        formatBytes = { "$it B" },
        formatFeedDate = { it },
    )

    @Test
    fun identicalInitialsHaveDifferentNamesAndTheirOwnEventCounts() = runComposeUiTest {
        val areas = listOf(
            MapArea(1, "Cambridge Bitcoin", "community", "cambridge", 1, null),
            MapArea(2, "Cambridgeshire Bitcoin", "community", "cambridgeshire", 3, null),
        )
        var opened: MapArea? = null
        setContent {
            AppTheme {
                AreaChips(
                    areas = areas,
                    upcomingEvents = labels.mapControls.upcomingEvents,
                    apiUrl = "https://api.example",
                    palette = AreaChipPalette(Color.White, Color.Black, Color.Blue, Color.Blue, Color.White),
                    onAreaClick = { opened = it },
                )
            }
        }
        onNodeWithText("CB").assertDoesNotExist()
        onNodeWithContentDescription("Cambridge Bitcoin").assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "1 upcoming event"))
        onNodeWithContentDescription("Cambridgeshire Bitcoin")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "3 upcoming events"))
            .performClick()
        runOnIdle { assertEquals(areas[1], opened) }
    }

    @Test
    fun searchButtonNameFollowsItsAction() = runComposeUiTest {
        var query by mutableStateOf("")
        setContent {
            AppTheme {
                SearchOverlay(
                    controlLabels = labels.mapControls,
                    placeholder = "Search", emptyMessage = "No results", nominatimHeader = "OpenStreetMap",
                    query = query,
                    onQueryChange = { query = it },
                    results = emptyList(),
                    onResultClick = {},
                )
            }
        }
        onNode(hasSetTextAction()).performClick().performTextInput("Cambridge")
        onNodeWithContentDescription("Clear search").performClick()
        runOnIdle { assertEquals("", query) }
        // Desktop mouse clicks can move focus away from the editor.
        onNode(hasSetTextAction()).performClick()
        onNodeWithContentDescription("Cancel search").performClick()
        onNodeWithContentDescription("Cancel search").assertDoesNotExist()
    }

    @Test
    fun signedOutDialogHasAnExplicitDismissAction() = runComposeUiTest {
        val db = testDatabase()
        val settings = testSettings(db)
        val api = testApi()
        var showing by mutableStateOf(true)
        setContent {
            AppTheme {
                if (showing) AuthDialog(
                    api = api,
                    db = db,
                    settings = settings,
                    tokenLabel = "test",
                    labels = labels.account,
                    closeLabel = labels.mapMenu.close,
                    onDismiss = { showing = false },
                    onAuthenticated = { error("Unexpected sign-in") },
                )
            }
        }
        onNodeWithContentDescription("Close").assertIsDisplayed().performClick()
        onNodeWithContentDescription("Close").assertDoesNotExist()
    }
}
