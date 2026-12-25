package org.btcmap.ui

import org.btcmap.settings.Appearance
import org.btcmap.settings.appearance
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.runComposeUiTest
import kotlinx.coroutines.runBlocking
import org.btcmap.db.table.user.User
import org.btcmap.platform.languageOverride
import org.btcmap.settings.MapStyle
import org.btcmap.settings.globeMode
import org.btcmap.settings.language
import org.btcmap.settings.mapBearing
import org.btcmap.settings.mapStyle
import org.btcmap.settings.mapTilt
import org.btcmap.settings.showAttribution
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The settings page: it renders the shared row list Android does, so these tests
 * pin the rows and the wiring of the ones that open another screen or a dialog.
 */
class SettingsPageTest {

    private val db = testDatabase()
    private val settings = testSettings(db)

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun rows_renderTheSameSettingsAsAndroid() {
        runComposeUiTest {
            setContent { SettingsPage(settings, db, TEST_SETTINGS_PAGE_LABELS, onOpenAccount = {}, onOpenAppearance = {}, onOpenDbStats = {}) }
            onNodeWithText("Map style").assertDoesNotExist()
            onNodeWithText("Appearance").assertIsDisplayed()
            onNodeWithText("Only show places").assertIsDisplayed()
            onNodeWithText("Show attribution").assertIsDisplayed()
            onNodeWithText("Allow map rotation").assertIsDisplayed()
            onNodeWithText("Allow map tilt").assertIsDisplayed()
            onNodeWithText("Account").assertIsDisplayed()
            onNode(hasScrollAction()).performScrollToNode(hasText("Globe mode"))
            onNodeWithText("Globe mode").assertIsDisplayed()
            onNode(hasScrollAction()).performScrollToNode(hasText("Database"))
            onNodeWithText("Database").assertIsDisplayed()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun accountRow_opensTheAccountPage() {
        var opened = false
        runComposeUiTest {
            setContent { SettingsPage(settings, db, TEST_SETTINGS_PAGE_LABELS, onOpenAccount = { opened = true }, onOpenAppearance = {}, onOpenDbStats = {}) }
            onNodeWithText("Account").performClick()
        }
        assertTrue(opened)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun appearanceRow_opensAppearance() {
        var opened = false
        runComposeUiTest {
            setContent { SettingsPage(settings, db, TEST_SETTINGS_PAGE_LABELS, onOpenAccount = {}, onOpenAppearance = { opened = true }, onOpenDbStats = {}) }
            onNodeWithText("Appearance").performClick()
        }
        assertTrue(opened)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun databaseRow_opensTheDatabasePage() {
        var opened = false
        runComposeUiTest {
            setContent { SettingsPage(settings, db, TEST_SETTINGS_PAGE_LABELS, onOpenAccount = {}, onOpenAppearance = {}, onOpenDbStats = { opened = true }) }
            onNode(hasScrollAction()).performScrollToNode(hasText("Database"))
            onNodeWithText("Database").performClick()
        }
        assertTrue(opened)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun legacyOverridesCanBeRemovedWithoutChangingTheTheme() {
        settings.putInt("markerIconColor", 0)
        settings.appearance = Appearance.Dark
        runComposeUiTest {
            setContent { AppTheme { AppearancePage(settings, TEST_SETTINGS_PAGE_LABELS) {} } }
            onNodeWithText("Reset map colours").performClick().assertDoesNotExist()
        }
        assertEquals(null, settings.getIntOrNull("markerIconColor"))
        assertEquals(Appearance.Dark, settings.appearance)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun mapStyleRow_picksAStyleAndStoresIt() {
        runComposeUiTest {
            setContent { AppTheme { AppearancePage(settings, TEST_SETTINGS_PAGE_LABELS) {} } }
            onNodeWithText("Marker background").assertDoesNotExist()
            onNodeWithText("Bitcoin").performClick()
            assertEquals(Appearance.Bitcoin, settings.appearance)
            onNodeWithText("Map style").performClick()
            for (option in MapStyle.entries) {
                val name = TEST_SETTINGS_PAGE_LABELS.mapStyleValue(option).removePrefix("OpenFreeMap ")
                onNode(hasText(name) and isSelectable() and hasAnyAncestor(isDialog())).assertExists()
            }
            onNode(hasText("Auto (system)") and isSelectable()).assertIsSelected()
            onNodeWithText("Bright").performClick()
            onNodeWithText("OpenFreeMap Bright").assertExists()
            onNodeWithText("Map style").performClick()
            onNodeWithText("Bright").assertIsSelected()
            onNodeWithContentDescription("Close").performClick()
            onNodeWithText("OpenFreeMap Bright").assertExists()
            onNodeWithText("Follows the theme").assertDoesNotExist()
        }
        assertEquals(MapStyle.Bright, settings.mapStyle)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun togglingAttribution_writesItThrough() {
        assertTrue(settings.showAttribution)
        runComposeUiTest {
            setContent { SettingsPage(settings, db, TEST_SETTINGS_PAGE_LABELS, onOpenAccount = {}, onOpenAppearance = {}, onOpenDbStats = {}) }
            // The first toggle is Show attribution, the second Map rotation.
            onAllNodes(isToggleable())[0].performClick()
        }
        assertFalse(settings.showAttribution)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun togglingAttribution_fromTheLabel_writesItThrough() {
        assertTrue(settings.showAttribution)
        runComposeUiTest {
            setContent { SettingsPage(settings, db, TEST_SETTINGS_PAGE_LABELS, onOpenAccount = {}, onOpenAppearance = {}, onOpenDbStats = {}) }
            // The whole row is the toggle, so the label is a target too.
            onNodeWithText("Show attribution").performClick()
        }
        assertFalse(settings.showAttribution)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun togglingMapRotation_resetsTheBearing() {
        settings.mapBearing = 45.0
        runComposeUiTest {
            setContent { SettingsPage(settings, db, TEST_SETTINGS_PAGE_LABELS, onOpenAccount = {}, onOpenAppearance = {}, onOpenDbStats = {}) }
            // The first toggle is Show attribution, the second Map rotation.
            onAllNodes(isToggleable())[1].performClick()
        }
        assertEquals(0.0, settings.mapBearing)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun togglingMapTilt_resetsTheTilt() {
        settings.mapTilt = 45.0
        runComposeUiTest {
            setContent { SettingsPage(settings, db, TEST_SETTINGS_PAGE_LABELS, onOpenAccount = {}, onOpenAppearance = {}, onOpenDbStats = {}) }
            // Show attribution, Map rotation, then Map tilt.
            onAllNodes(isToggleable())[2].performClick()
        }
        assertEquals(0.0, settings.mapTilt)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun togglingGlobeMode_writesItThrough() {
        assertTrue(settings.globeMode)
        runComposeUiTest {
            setContent { SettingsPage(settings, db, TEST_SETTINGS_PAGE_LABELS, onOpenAccount = {}, onOpenAppearance = {}, onOpenDbStats = {}) }
            // Show attribution, Map rotation, Map tilt, then Globe mode.
            onAllNodes(isToggleable())[3].performClick()
        }
        assertFalse(settings.globeMode)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun rows_areGroupedUnderHeaders() {
        runComposeUiTest {
            setContent { SettingsPage(settings, db, TEST_SETTINGS_PAGE_LABELS, onOpenAccount = {}, onOpenAppearance = {}, onOpenDbStats = {}) }
            onNodeWithText("Map").assertIsDisplayed()
            onNodeWithText("Data").assertIsDisplayed()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun accountRow_prefersTheDisplayName() {
        signIn(roles = listOf("user"), displayName = "Alice A.")
        runComposeUiTest {
            setContent { SettingsPage(settings, db, TEST_SETTINGS_PAGE_LABELS, onOpenAccount = {}, onOpenAppearance = {}, onOpenDbStats = {}) }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Click to see your profile").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Logged in as Alice A.").assertExists()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun manageAreasRow_isShownToAreaManagers() {
        signIn(roles = listOf("area_manager"))
        runComposeUiTest {
            setContent { SettingsPage(settings, db, TEST_SETTINGS_PAGE_LABELS, onOpenAccount = {}, onOpenAppearance = {}, onOpenDbStats = {}) }
            // The account row names the signed-in user once the page has read
            // the cached account, which is also when the admin row is included.
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Click to see your profile").fetchSemanticsNodes().isNotEmpty()
            }
            // The list is lazy, so the admin-only rows at the bottom are only
            // composed once scrolled into view.
            onNode(hasScrollAction()).performScrollToNode(hasText("Image cache"))
            onNode(hasScrollAction()).performScrollToNode(hasText("Manage areas"))
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun manageAreasRow_isHiddenFromRegularUsers() {
        signIn(roles = listOf("user"))
        runComposeUiTest {
            setContent { SettingsPage(settings, db, TEST_SETTINGS_PAGE_LABELS, onOpenAccount = {}, onOpenAppearance = {}, onOpenDbStats = {}) }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Click to see your profile").fetchSemanticsNodes().isNotEmpty()
            }
            // Scroll to the last row a regular user has, so an absent admin row
            // is proven absent rather than merely uncomposed.
            onNode(hasScrollAction()).performScrollToNode(hasText("Image cache"))
            onAllNodesWithText("Manage areas").assertCountEquals(0)
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun manageUsersRow_isShownToAdminsAndOpensTheScreen() {
        signIn(roles = listOf("admin"))
        var opened = false
        runComposeUiTest {
            setContent {
                SettingsPage(
                    settings,
                    db,
                    TEST_SETTINGS_PAGE_LABELS,
                    onOpenAccount = {},
                    onOpenAppearance = {},
                    onOpenDbStats = {},
                    onOpenManageUsers = { opened = true },
                )
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Click to see your profile").fetchSemanticsNodes().isNotEmpty()
            }
            onNode(hasScrollAction()).performScrollToNode(hasText("Manage users"))
            onNodeWithText("Manage users").performClick()
        }
        assertTrue(opened)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun manageUsersRow_isHiddenFromRegularUsers() {
        signIn(roles = listOf("user"))
        runComposeUiTest {
            setContent { SettingsPage(settings, db, TEST_SETTINGS_PAGE_LABELS, onOpenAccount = {}, onOpenAppearance = {}, onOpenDbStats = {}) }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Click to see your profile").fetchSemanticsNodes().isNotEmpty()
            }
            onNode(hasScrollAction()).performScrollToNode(hasText("Image cache"))
            onAllNodesWithText("Manage users").assertCountEquals(0)
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun manageCommentsRow_isShownToAreaManagersAndOpensTheScreen() {
        signIn(roles = listOf("area_manager"))
        var opened = false
        runComposeUiTest {
            setContent {
                SettingsPage(
                    settings,
                    db,
                    TEST_SETTINGS_PAGE_LABELS,
                    onOpenAccount = {},
                    onOpenAppearance = {},
                    onOpenDbStats = {},
                    onOpenManageComments = { opened = true },
                )
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Click to see your profile").fetchSemanticsNodes().isNotEmpty()
            }
            onNode(hasScrollAction()).performScrollToNode(hasText("Manage comments"))
            onNodeWithText("Manage comments").performClick()
        }
        assertTrue(opened)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun manageCommentsRow_isHiddenFromRegularUsers() {
        signIn(roles = listOf("user"))
        runComposeUiTest {
            setContent { SettingsPage(settings, db, TEST_SETTINGS_PAGE_LABELS, onOpenAccount = {}, onOpenAppearance = {}, onOpenDbStats = {}) }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Click to see your profile").fetchSemanticsNodes().isNotEmpty()
            }
            onNode(hasScrollAction()).performScrollToNode(hasText("Image cache"))
            onAllNodesWithText("Manage comments").assertCountEquals(0)
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun managePlaceImagesRow_isShownToAdminsAndOpensTheScreen() {
        signIn(roles = listOf("admin"))
        var opened = false
        runComposeUiTest {
            setContent {
                SettingsPage(
                    settings,
                    db,
                    TEST_SETTINGS_PAGE_LABELS,
                    onOpenAccount = {},
                    onOpenAppearance = {},
                    onOpenDbStats = {},
                    onOpenManagePlaceImages = { opened = true },
                )
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Click to see your profile").fetchSemanticsNodes().isNotEmpty()
            }
            onNode(hasScrollAction()).performScrollToNode(hasText("Manage place images"))
            onNodeWithText("Manage place images").performClick()
        }
        assertTrue(opened)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun managePlaceImagesRow_isHiddenFromAreaManagersWithoutAnAdminRole() {
        signIn(roles = listOf("area_manager"))
        runComposeUiTest {
            setContent { SettingsPage(settings, db, TEST_SETTINGS_PAGE_LABELS, onOpenAccount = {}, onOpenAppearance = {}, onOpenDbStats = {}) }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Click to see your profile").fetchSemanticsNodes().isNotEmpty()
            }
            // Scroll to the last row this user has, so the absent admin row is
            // proven absent rather than merely uncomposed.
            onNode(hasScrollAction()).performScrollToNode(hasText("Manage areas"))
            onAllNodesWithText("Manage place images").assertCountEquals(0)
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun manageSubmissionsRow_isShownToAdminsAndOpensTheScreen() {
        signIn(roles = listOf("admin"))
        var opened = false
        runComposeUiTest {
            setContent {
                SettingsPage(
                    settings,
                    db,
                    TEST_SETTINGS_PAGE_LABELS,
                    onOpenAccount = {},
                    onOpenAppearance = {},
                    onOpenDbStats = {},
                    onOpenManageSubmissions = { opened = true },
                )
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Click to see your profile").fetchSemanticsNodes().isNotEmpty()
            }
            onNode(hasScrollAction()).performScrollToNode(hasText("Manage submissions"))
            onNodeWithText("Manage submissions").performClick()
        }
        assertTrue(opened)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun manageSubmissionsRow_isHiddenFromAreaManagersWithoutAnAdminRole() {
        signIn(roles = listOf("area_manager"))
        runComposeUiTest {
            setContent { SettingsPage(settings, db, TEST_SETTINGS_PAGE_LABELS, onOpenAccount = {}, onOpenAppearance = {}, onOpenDbStats = {}) }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Click to see your profile").fetchSemanticsNodes().isNotEmpty()
            }
            onNode(hasScrollAction()).performScrollToNode(hasText("Manage areas"))
            onAllNodesWithText("Manage submissions").assertCountEquals(0)
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun aboutGroup_isHiddenWithoutAVersionLabel() {
        runComposeUiTest {
            setContent { SettingsPage(settings, db, TEST_SETTINGS_PAGE_LABELS, onOpenAccount = {}, onOpenAppearance = {}, onOpenDbStats = {}) }
            // Scroll to the last row a build without an update channel has, so
            // the absent About rows are proven absent, not merely uncomposed.
            onNode(hasScrollAction()).performScrollToNode(hasText("Image cache"))
            onAllNodesWithText("Check for updates").assertCountEquals(0)
            onAllNodesWithText("Version").assertCountEquals(0)
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun aboutGroup_showsTheVersionAndReportsTheManualCheck() {
        runComposeUiTest {
            setContent {
                SettingsPage(
                    settings,
                    db,
                    TEST_SETTINGS_PAGE_LABELS,
                    onOpenAccount = {},
                    onOpenAppearance = {},
                    onOpenDbStats = {},
                    versionLabel = "1.2.0-beta (311)",
                    onCheckForUpdates = { onResult -> onResult("This is the latest build.") },
                )
            }
            // The list is lazy, so the About group at the bottom is only
            // composed once scrolled into view.
            onNode(hasScrollAction()).performScrollToNode(hasText("Check for updates"))
            onNodeWithText("1.2.0-beta (311)").assertIsDisplayed()
            onNodeWithText("Check for updates").performClick()
            onNodeWithText("This is the latest build.").assertIsDisplayed()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun languageRow_picksALanguageAndStoresIt() {
        var changed = false
        try {
            runComposeUiTest {
                setContent {
                    SettingsPage(
                        settings,
                        db,
                        TEST_SETTINGS_PAGE_LABELS,
                        onOpenAccount = {},
                        onOpenAppearance = {},
                        onOpenDbStats = {},
                        onLanguageChanged = { changed = true },
                    )
                }
                onNodeWithText("Language").performClick()
                onNodeWithText("Deutsch").performClick()
            }
            assertEquals("de", settings.language)
            assertTrue(changed)
        } finally {
            languageOverride = null
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun languageRow_canFollowTheSystemAgain() {
        settings.language = "de"
        try {
            runComposeUiTest {
                setContent { SettingsPage(settings, db, TEST_SETTINGS_PAGE_LABELS, onOpenAccount = {}, onOpenAppearance = {}, onOpenDbStats = {}) }
                // The row shows the stored language, so this opens the picker.
                onNodeWithText("Deutsch").performClick()
                onNodeWithText("System default").performClick()
            }
            assertNull(settings.language)
        } finally {
            languageOverride = null
        }
    }

    private fun signIn(roles: List<String>, displayName: String? = null) = runBlocking {
        settings.setAuthTokenForTesting("token")
        db.user.insert(
            User(
                id = 1L,
                name = "tester",
                roles = roles,
                savedPlaces = emptyList(),
                savedAreas = emptyList(),
                displayName = displayName,
            ),
        )
    }
}
