package org.btcmap.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.btcmap.db.table.user.SavedItem
import org.btcmap.db.table.user.User

/**
 * The profile page over a cached account: opening a saved list, and logging out
 * clearing the session and telling the host.
 */
class ProfileScreenTest {

    private val db = testDatabase()
    private val settings = testSettings(db)

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun opensSavedPlacesSubPage() {
        seedUser()

        runComposeUiTest {
            setContent { TestProfile() }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("alice").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Saved places").performScrollTo().performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Cafe").fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun logsOut() {
        seedUser()

        var loggedOut = false
        runComposeUiTest {
            setContent { TestProfile(onLoggedOut = { loggedOut = true }) }
            // The account is read off the main thread, so wait for it to land.
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("alice").fetchSemanticsNodes().isNotEmpty()
            }
            // No stored token, so the log-out clears the session locally and
            // never reaches the network.
            onNodeWithText("Log out").performScrollTo().performClick()
            waitUntil(timeoutMillis = 5_000) { loggedOut }
        }

        assertTrue(loggedOut)
        assertNull(runBlocking { db.user.select() })
    }

    @Test
    fun avatarInitials_usesSeparatedPartsOrTheFirstTwoCharacters() {
        assertEquals("JO", avatarInitials("johnsmith"))
        assertEquals("FB", avatarInitials("foo-bar"))
        assertEquals("FB", avatarInitials("foo_bar"))
        assertEquals("FB", avatarInitials("foo.bar"))
        assertEquals("AB", avatarInitials("a--b"))
        assertEquals("A", avatarInitials("a"))
        assertEquals("", avatarInitials(""))
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun userProfile_opensMyComments() {
        var opened = false
        runComposeUiTest {
            setContent {
                AppTheme {
                    UserProfileScreen(
                        state = UserProfileUiState(
                            username = "alice",
                            password = "••••••••",
                            labels = TEST_PROFILE_LABELS,
                        ),
                        onEditUsername = {},
                        onEditPassword = {},
                        onOpenSavedPlaces = {},
                        onOpenSavedAreas = {},
                        onOpenUploadedImages = {},
                        onOpenMyEvents = {},
                        onOpenMySubmissions = {},
                        onOpenMyNotes = {},
                        onOpenMyComments = { opened = true },
                        onLogOut = {},
                    )
                }
            }
            onNodeWithText("My comments").performScrollTo().performClick()
        }
        assertTrue(opened)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun userProfile_opensMySubmissions() {
        var opened = false
        runComposeUiTest {
            setContent {
                AppTheme {
                    UserProfileScreen(
                        state = UserProfileUiState(
                            username = "alice",
                            password = "••••••••",
                            labels = TEST_PROFILE_LABELS,
                        ),
                        onEditUsername = {},
                        onEditPassword = {},
                        onOpenSavedPlaces = {},
                        onOpenSavedAreas = {},
                        onOpenUploadedImages = {},
                        onOpenMyEvents = {},
                        onOpenMySubmissions = { opened = true },
                        onOpenMyNotes = {},
                        onOpenMyComments = {},
                        onLogOut = {},
                    )
                }
            }
            onNodeWithText("My submissions").performScrollTo().performClick()
        }
        assertTrue(opened)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun userProfile_opensDisplayNameEditor() {
        var opened = false
        runComposeUiTest {
            setContent {
                AppTheme {
                    UserProfileScreen(
                        state = UserProfileUiState(
                            username = "alice",
                            displayName = "Alice A.",
                            password = "••••••••",
                            labels = TEST_PROFILE_LABELS,
                        ),
                        onEditUsername = {},
                        onEditPassword = {},
                        onEditDisplayName = { opened = true },
                        onOpenSavedPlaces = {},
                        onOpenSavedAreas = {},
                        onOpenUploadedImages = {},
                        onOpenMyEvents = {},
                        onOpenMySubmissions = {},
                        onOpenMyNotes = {},
                        onOpenMyComments = {},
                        onLogOut = {},
                    )
                }
            }
            // Both the header and the edit row prefer the display name.
            onAllNodesWithText("Alice A.").assertCountEquals(2)
            onNodeWithText("Display name").assertExists()
            onNodeWithText("Change display name").performScrollTo().performClick()
        }
        assertTrue(opened)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun profileScreen_opensDisplayNameForm() {
        seedUser(displayName = "Alice A.")
        runComposeUiTest {
            setContent { TestProfile() }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("Alice A.").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Change display name").performScrollTo().performClick()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithTag(PROFILE_DISPLAY_NAME_FIELD_TAG)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun profileScreen_linksOpenStreetMapAccount() {
        seedUser()
        var linkStarted = false
        runComposeUiTest {
            setContent { TestProfile(onLinkOpenStreetMap = { linkStarted = true }) }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("alice").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithTag(PROFILE_LINK_OSM_TAG).performScrollTo().performClick()
            waitUntil(timeoutMillis = 5_000) { linkStarted }
        }
        assertTrue(linkStarted)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun userProfile_showsLinkedOpenStreetMapAccount() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    UserProfileScreen(
                        state = UserProfileUiState(
                            username = "alice",
                            password = "••••••••",
                            labels = TEST_PROFILE_LABELS,
                            osmId = 12345L,
                            osmUsername = "Mapper",
                        ),
                        onEditUsername = {},
                        onEditPassword = {},
                        onOpenSavedPlaces = {},
                        onOpenSavedAreas = {},
                        onOpenUploadedImages = {},
                        onOpenMyEvents = {},
                        onOpenMySubmissions = {},
                        onOpenMyNotes = {},
                        onOpenMyComments = {},
                        onLogOut = {},
                    )
                }
            }
            onNodeWithText("OpenStreetMap").performScrollTo().assertExists()
            onNodeWithText("Linked as Mapper").assertExists()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun userProfile_avatarClickOpensPicker() {
        var opened = false
        runComposeUiTest {
            setContent {
                AppTheme {
                    UserProfileScreen(
                        state = UserProfileUiState(
                            username = "alice",
                            password = "••••••••",
                            labels = TEST_PROFILE_LABELS,
                        ),
                        onEditUsername = {},
                        onEditPassword = {},
                        onEditAvatar = { opened = true },
                        onOpenSavedPlaces = {},
                        onOpenSavedAreas = {},
                        onOpenUploadedImages = {},
                        onOpenMyEvents = {},
                        onOpenMySubmissions = {},
                        onOpenMyNotes = {},
                        onOpenMyComments = {},
                        onLogOut = {},
                    )
                }
            }
            onNodeWithContentDescription("Profile photo").performClick()
        }
        assertTrue(opened)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun userProfile_hasNoProfilePhotoRow() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    UserProfileScreen(
                        state = UserProfileUiState(
                            username = "alice",
                            password = "••••••••",
                            labels = TEST_PROFILE_LABELS,
                        ),
                        onEditUsername = {},
                        onEditPassword = {},
                        onOpenSavedPlaces = {},
                        onOpenSavedAreas = {},
                        onOpenUploadedImages = {},
                        onOpenMyEvents = {},
                        onOpenMySubmissions = {},
                        onOpenMyNotes = {},
                        onOpenMyComments = {},
                        onLogOut = {},
                    )
                }
            }
            onNodeWithText("Profile photo").assertDoesNotExist()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun profileScreen_avatarClickCallsPickerDirectly() {
        seedUser()
        var picked = false
        runComposeUiTest {
            setContent {
                TestProfile(pickAvatar = {
                    picked = true
                    null
                })
            }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithContentDescription("Profile photo")
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            onNodeWithContentDescription("Profile photo").performClick()
            waitUntil(timeoutMillis = 5_000) { picked }
        }
        assertTrue(picked)
    }

    private fun seedUser(displayName: String? = null) {
        runBlocking {
            db.user.insert(
                User(
                    id = 1L,
                    name = "alice",
                    roles = emptyList(),
                    savedPlaces = listOf(SavedItem(10L, "Cafe")),
                    savedAreas = listOf(SavedItem(20L, "Warsaw")),
                    displayName = displayName,
                ),
            )
        }
    }

    @Composable
    private fun TestProfile(
        onLoggedOut: () -> Unit = {},
        pickAvatar: suspend () -> ByteArray? = { null },
        onLinkOpenStreetMap: (() -> Unit)? = null,
    ) {
        var showUploadedImages by remember { mutableStateOf(false) }
        var showMyEvents by remember { mutableStateOf(false) }
        var showMySubmissions by remember { mutableStateOf(false) }
        var showMyNotes by remember { mutableStateOf(false) }
        var showMyComments by remember { mutableStateOf(false) }
        var showSavedPlaces by remember { mutableStateOf(false) }
        var showSavedAreas by remember { mutableStateOf(false) }
        AppTheme {
            ProfileScreen(
                api = testApi(),
                db = db,
                settings = settings,
                profileLabels = TEST_PROFILE_LABELS,
                formLabels = TEST_PROFILE_FORM_LABELS,
                imagesLabels = TEST_UPLOADED_IMAGES_LABELS,
                eventsLabels = TEST_MY_EVENTS_LABELS,
                submissionsLabels = TEST_MY_SUBMISSIONS_LABELS,
                notesLabels = TEST_MY_NOTES_LABELS,
                commentsLabels = TEST_MY_COMMENTS_LABELS,
                savedPlacesLabels = TEST_SAVED_PLACES_LABELS,
                savedAreasLabels = TEST_SAVED_AREAS_LABELS,
                mapStyleUrl = "",
                mapStyleJson = null,
                showUploadedImages = showUploadedImages,
                onShowUploadedImagesChange = { showUploadedImages = it },
                showMyEvents = showMyEvents,
                onShowMyEventsChange = { showMyEvents = it },
                showMySubmissions = showMySubmissions,
                onShowMySubmissionsChange = { showMySubmissions = it },
                showMyNotes = showMyNotes,
                onShowMyNotesChange = { showMyNotes = it },
                showMyComments = showMyComments,
                onShowMyCommentsChange = { showMyComments = it },
                showSavedPlaces = showSavedPlaces,
                onShowSavedPlacesChange = { showSavedPlaces = it },
                showSavedAreas = showSavedAreas,
                onShowSavedAreasChange = { showSavedAreas = it },
                pickAvatar = pickAvatar,
                onLinkOpenStreetMap = onLinkOpenStreetMap,
                onLoggedOut = onLoggedOut,
            )
        }
    }
}
