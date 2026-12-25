package org.btcmap.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.btcmap.i18n.Strings
import org.btcmap.settings.MapStyle
import org.btcmap.ui.map.BusinessFilterState
import org.btcmap.ui.map.BusinessType
import org.btcmap.ui.map.Cuisine
import org.btcmap.ui.map.DEFAULT_VISIBLE_MARKER_KINDS
import org.btcmap.ui.map.MARKER_FILTER_EVENTS_TAG
import org.btcmap.ui.map.MARKER_FILTER_EXCHANGES_TAG
import org.btcmap.ui.map.MARKER_FILTER_MERCHANTS_TAG
import org.btcmap.ui.map.MARKER_FILTER_NOTES_TAG
import org.btcmap.ui.map.MapFilters
import org.btcmap.ui.map.MarkerKind
import org.btcmap.ui.map.SearchOverlay

@OptIn(ExperimentalTestApi::class)
class MainNavigationTest {
    private val labels = appLabels(
        strings = Strings.forLocale("en"),
        currentStyle = MapStyle.Auto,
        formatNumber = { value, _ -> value.toString() },
        formatBytes = { "$it B" },
        formatFeedDate = { it },
    )

    @Test
    fun mapFiltersShowTheExistingLayerChoicesAndYieldToSearch() = runComposeUiTest {
        var visible by mutableStateOf(DEFAULT_VISIBLE_MARKER_KINDS)
        var searching by mutableStateOf(false)
        val filters = BusinessFilterState()
        setContent {
            AppTheme {
                SearchOverlay(
                    placeholder = "Search", emptyMessage = "No results", nominatimHeader = "OpenStreetMap",
                    query = if (searching) "Cambridge" else "",
                    onQueryChange = {},
                    results = emptyList(),
                    onResultClick = {},
                    active = searching,
                    filterAction = { MapFilters(labels.mapMenu, visible, filters, mutableStateOf(emptySet())) { visible = it } },
                    modifier = Modifier.requiredWidth(340.dp),
                )
            }
        }
        onNodeWithText(labels.mapMenu.filters).assertHeightIsAtLeast(48.dp).performClick()
        onNodeWithText("Map layers").assertHeightIsAtLeast(48.dp).performClick()
        onNodeWithTag(MARKER_FILTER_MERCHANTS_TAG).assertIsOn()
        onNodeWithTag(MARKER_FILTER_EVENTS_TAG).assertIsOn().performClick()
        onNodeWithTag(MARKER_FILTER_EXCHANGES_TAG).assertIsOff().performClick()
        onNodeWithTag(MARKER_FILTER_NOTES_TAG).assertIsOn()
        onNodeWithText("Show on map").performClick()
        runOnIdle {
            assertEquals(setOf(MarkerKind.Merchants, MarkerKind.Exchanges, MarkerKind.Notes), visible)
            searching = true
        }
        onNodeWithText(labels.mapMenu.filters).assertDoesNotExist()
        onNodeWithTag(MARKER_FILTER_MERCHANTS_TAG).assertDoesNotExist()
    }

    @Test
    fun businessFiltersStageChangesUntilApplyAndCanBeReset() = runComposeUiTest {
        val state = BusinessFilterState().apply { directory = emptyMap() }
        var visible by mutableStateOf(setOf(MarkerKind.Events))
        setContent {
            AppTheme {
                MapFilters(labels.mapMenu, visible, state, mutableStateOf(emptySet())) { visible = it }
            }
        }
        onNodeWithText("Filters").performClick()
        onNodeWithContentDescription("Business type, Show all").assertExists()
        onNodeWithContentDescription("Cuisine, Show all").assertExists()
        onNodeWithText("Restaurants").performClick()
        onNodeWithContentDescription(labels.mapMenu.close).performClick()
        runOnIdle { assertEquals(0, state.applied.size) }
        onNodeWithText("Filters").performClick()
        onNodeWithText("Restaurants").assertIsOff().performClick()
        onNodeWithText("Cafés").performClick()
        onNodeWithText("Pizza").performClick()
        onNodeWithText("Show on map").performClick()
        runOnIdle {
            assertEquals(setOf(BusinessType.Restaurant, BusinessType.Cafe), state.applied.types)
            assertEquals(setOf(Cuisine.Pizza), state.applied.cuisines)
            assertEquals(setOf(MarkerKind.Merchants, MarkerKind.Events), visible)
        }
        onNodeWithText("Filters · 3").performClick()
        onNodeWithText("Reset").performClick()
        onNodeWithText("Show on map").performClick()
        runOnIdle {
            assertEquals(0, state.applied.size)
            assertEquals(DEFAULT_VISIBLE_MARKER_KINDS, visible)
        }
    }

    @Test
    fun savedRequiresSignInAndOpensTheRightKindOfItemAfterTabChanges() = runComposeUiTest {
        var areas by mutableStateOf(false)
        var signedIn by mutableStateOf(false)
        val opened = mutableListOf<AppRoute>()
        setContent {
            AppTheme {
                SavedScreen(
                    labels = labels,
                    signedIn = signedIn,
                    areas = areas,
                    onSelectAreas = { areas = it },
                    onBack = {},
                    onShowAuth = { signedIn = true },
                    load = {
                        check(signedIn)
                        listOf(if (areas) SavedItemUi(1, "Cambridge") else SavedItemUi(2, "Cafe"))
                    },
                    delete = { error("Unexpected delete") },
                    onOpen = { opened += it },
                )
            }
        }
        onNodeWithText(labels.savedAreasTitle).performClick()
        onNodeWithText("Cambridge").assertDoesNotExist()
        onNodeWithText(labels.settings.logIn).performClick()
        onNodeWithText("Cambridge").performClick()
        onNodeWithText(labels.savedPlacesTitle).performClick()
        onNodeWithText("Cambridge").assertDoesNotExist()
        onNodeWithText("Cafe").performClick()
        assertEquals(listOf(AppRoute.Area(1, "Cambridge"), AppRoute.Place(2, "Cafe")), opened)
    }

    @Test
    fun noteSubmissionReturnsToMapOrExitsAStandaloneEditor() {
        val note = AppRoute.AddNote(52.1, 0.1)
        val nav = NavController<AppRoute>(AppRoute.Map)
        nav.push(AppRoute.Settings)
        nav.push(note)
        nav.returnFromSubmission { error("Unexpected exit") }
        assertEquals(listOf(AppRoute.Map), nav.routes.toList())
        var exited = false
        NavController<AppRoute>(note).returnFromSubmission { exited = true }
        assertTrue(exited)
    }

    @Test
    fun standaloneProfileHasNoMapNavigation() = runComposeUiTest {
        val map = MapNavigationState()
        val nav = NavController<AppRoute>(AppRoute.UserProfile)
        setContent {
            AppTheme {
                MainNavigation(
                    nav = nav,
                    labels = labels,
                    map = map,
                    lastCenter = { 0.0 to 0.0 },
                    onAdd = {},
                ) {}
            }
        }
        onNodeWithText(labels.mapMenu.saved).assertDoesNotExist()
        onNodeWithText(labels.mapMenu.add).assertDoesNotExist()
        assertFalse(nav.canGoBack)
    }

    @Test
    fun switchesTabsWithoutStacking() = runComposeUiTest {
        val nav = NavController<AppRoute>(AppRoute.Map)
        val map = MapNavigationState()
        setContent {
            AppTheme {
                MainNavigation(
                    nav = nav,
                    labels = labels,
                    map = map,
                    lastCenter = { 0.0 to 0.0 },
                    onAdd = { error("Unexpected add") },
                    modifier = Modifier.requiredWidth(360.dp),
                ) {}
            }
        }
        onNodeWithText(labels.settings.sectionMap).assertIsSelected()
        onNodeWithText(labels.mapMenu.saved).performClick().assertIsSelected()
        onNodeWithText(labels.settingsTitle).performClick().assertIsSelected()
        onNodeWithText(labels.mapMenu.profile).performClick().assertIsSelected()
        onNodeWithText(labels.mapMenu.profile).performClick()
        runOnIdle {
            assertEquals(
                listOf(AppRoute.Map, AppRoute.UserProfile),
                nav.routes.toList(),
            )
            assertTrue(nav.pop())
            assertFalse(nav.canGoBack)
        }
        onNodeWithText(labels.settings.sectionMap).assertIsSelected()
        onNodeWithText(labels.mapMenu.saved).performClick()
        onNodeWithText(labels.settings.sectionMap).performClick().assertIsSelected()
        runOnIdle { assertFalse(nav.canGoBack) }
    }

    @Test
    fun draggingTheAddSheetKeepsTheNavigationBarFixed() = runComposeUiTest {
        val nav = NavController<AppRoute>(AppRoute.Map)
        val map = MapNavigationState()
        setContent {
            AppTheme {
                MainNavigation(
                    nav = nav,
                    labels = labels,
                    map = map,
                    lastCenter = { 0.0 to 0.0 },
                    onAdd = { error("Unexpected add") },
                    modifier = Modifier.fillMaxSize(),
                ) {}
            }
        }
        val add = onNodeWithText(labels.mapMenu.add)
        val saved = onNodeWithText(labels.mapMenu.saved)
        val originalAdd = add.fetchSemanticsNode().boundsInRoot
        val originalSaved = saved.fetchSemanticsNode().boundsInRoot
        add.performClick()
        val heading = onNodeWithText(labels.mapMenu.heading)
        val top = heading.fetchSemanticsNode().boundsInRoot.top
        heading.performTouchInput {
            down(center)
            moveBy(Offset(0f, 35f))
            moveBy(Offset(0f, 50f))
        }
        waitForIdle()
        assertTrue(heading.fetchSemanticsNode().boundsInRoot.top > top)
        assertEquals(originalAdd, add.fetchSemanticsNode().boundsInRoot)
        assertEquals(originalSaved, saved.fetchSemanticsNode().boundsInRoot)
        heading.performTouchInput {
            moveBy(Offset(0f, 170f))
            up()
        }
        heading.assertDoesNotExist()
        onNodeWithText(labels.settings.sectionMap).assertIsSelected()
        add.performClick()
        add.performClick()
        heading.assertDoesNotExist()
        add.performClick()
        heading.assertIsDisplayed()
        // A physical tap above the sheet must reach the scrim through the scaffold.
        onRoot().performTouchInput { click(Offset(center.x, 40f)) }
        heading.assertDoesNotExist()
        onNodeWithText(labels.settings.sectionMap).assertIsSelected()
    }

    @Test
    fun addUsesTheCenterAtTapAndKeepsTheSelectedTab() = runComposeUiTest {
        val map = MapNavigationState()
        map.center = { 52.1 to 0.1 }
        val added = mutableListOf<AppRoute>()
        val nav = NavController<AppRoute>(AppRoute.Map)
        setContent {
            AppTheme {
                MainNavigation(
                    nav = nav,
                    labels = labels,
                    map = map,
                    lastCenter = { 51.5 to -0.1 },
                    onAdd = { added += it },
                    modifier = Modifier.fillMaxSize(),
                ) {}
            }
        }
        onNodeWithText(labels.mapMenu.add).performClick()
        onNodeWithText(labels.addLocation.addPlace).assertIsDisplayed()
        map.detach()
        onNodeWithText(labels.addLocation.addPlace).performClick()
        onNodeWithText(labels.addLocation.addPlace).assertDoesNotExist()
        onNodeWithText(labels.settingsTitle).performClick()
        onNodeWithText(labels.mapMenu.add).performClick()
        onNodeWithText(labels.addLocation.addEvent).performClick()
        onNodeWithText(labels.mapMenu.add).performClick()
        onNodeWithText(labels.addLocation.addNote).performClick()
        onNodeWithText(labels.settingsTitle).assertIsSelected()
        assertEquals(
            listOf(AppRoute.AddPlace(52.1, 0.1), AppRoute.AddEvent(52.1, 0.1), AppRoute.AddNote(52.1, 0.1)),
            added,
        )
        runOnIdle { nav.push(AppRoute.Place(123)) }
        onNodeWithText(labels.mapMenu.add).assertDoesNotExist()
    }
}
