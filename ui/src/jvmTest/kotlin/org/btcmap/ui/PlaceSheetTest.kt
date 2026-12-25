package org.btcmap.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import org.btcmap.db.table.place.Place
import kotlin.time.Instant

/** Shared sheet actions, gallery and standalone details. */
@OptIn(ExperimentalTestApi::class)
class PlaceSheetTest {

    @Test
    fun withoutPhotos_showsLabelledAddPhotoAction() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    PlaceDetails(
                        place = place(),
                        comments = emptyList(),
                        photos = emptyList(),
                        bookmarked = false,
                        strings = strings(),
                        onAction = {},
                    )
                }
            }
            onNodeWithText("Add photo").assertExists()
            onNodeWithTag(PLACE_ADD_PHOTO_TAG).assertExists()
            onNodeWithTag(PLACE_PHOTO_PLACEHOLDER_TAG).assertDoesNotExist()
            onAllNodesWithTag(PLACE_PHOTO_TAG_PREFIX + 0).assertCountEquals(0)
        }
    }

    @Test
    fun withPhotos_showsTheStripAndAddTile() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    PlaceDetails(
                        place = place(),
                        comments = emptyList(),
                        photos = listOf(photo(0)),
                        bookmarked = false,
                        strings = strings(),
                        onAction = {},
                    )
                }
            }
            onNodeWithTag(PLACE_PHOTO_TAG_PREFIX + 0).assertExists()
            // The add affordance stays as the strip's trailing tile.
            onNodeWithTag(PLACE_ADD_PHOTO_TAG).assertExists()
            onNodeWithText("Add photo").assertDoesNotExist()
        }
    }

    @Test
    fun addingPhoto_disablesTheAddTileAndShowsALoader() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    PlaceDetails(
                        place = place(),
                        comments = emptyList(),
                        photos = emptyList(),
                        bookmarked = false,
                        strings = strings(),
                        onAction = {},
                        addingPhoto = true,
                    )
                }
            }
            onNodeWithTag(PLACE_ADD_PHOTO_TAG).assertIsNotEnabled()
            // The spinner replaces the add glyph while the upload runs.
            onNodeWithContentDescription("Add photo").assertDoesNotExist()
        }
    }

    @Test
    fun photosArriving_appearBeforeTheAddTile() {
        val photos = mutableStateOf(emptyList<PlacePhoto>())
        runComposeUiTest {
            setContent {
                AppTheme {
                    PlaceDetails(
                        place = place(),
                        comments = emptyList(),
                        photos = photos.value,
                        bookmarked = false,
                        strings = strings(),
                        onAction = {},
                    )
                }
            }
            onNodeWithTag(PLACE_PHOTO_TAG_PREFIX + 0).assertDoesNotExist()
            onNodeWithText("Add photo").assertExists()
            onNodeWithTag(PLACE_ADD_PHOTO_TAG).assertExists()

            runOnIdle { photos.value = listOf(photo(0)) }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithTag(PLACE_PHOTO_TAG_PREFIX + 0).fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Add photo").assertDoesNotExist()
            onNodeWithTag(PLACE_PHOTO_TAG_PREFIX + 0).assertExists()
            onNodeWithTag(PLACE_ADD_PHOTO_TAG).assertExists()
        }
    }

    @Test
    fun headerExpand_opensFullScreen() {
        var expanded = false
        runComposeUiTest {
            setContent {
                AppTheme {
                    PlaceDetails(
                        place = place(),
                        comments = emptyList(),
                        photos = emptyList(),
                        bookmarked = false,
                        strings = strings(),
                        onAction = {},
                        onOpenFullScreen = { expanded = true },
                    )
                }
            }
            onNodeWithTag(PLACE_FULL_SCREEN_TAG).assertDoesNotExist()
            onNodeWithContentDescription("More actions").performClick()
            onNodeWithTag(PLACE_FULL_SCREEN_TAG).performClick()
        }
        assertEquals(true, expanded)
    }

    @Test
    fun headerActions_offerDirectionsSaveAndShare() {
        val saved = mutableStateOf(false)
        val actions = mutableListOf<PlaceAction>()
        runComposeUiTest {
            setContent {
                AppTheme {
                    PlaceDetails(
                        place = place(),
                        comments = emptyList(),
                        photos = emptyList(),
                        bookmarked = saved.value,
                        strings = strings(),
                        onAction = { actions += it },
                    )
                }
            }
            onNodeWithText("Directions").assertIsDisplayed()
            onNodeWithText("Save").assertIsDisplayed()
            onNodeWithText("Share").assertIsDisplayed()
            onNodeWithTag(PLACE_DIRECTIONS_TAG).performClick()
            onNodeWithTag(PLACE_WATCH_TAG).performClick()
            // Reflect the confirmed result, not a tap that might still require sign-in.
            onNodeWithText("Save").assertIsDisplayed()
            runOnIdle { saved.value = true }
            onNodeWithText("Saved").assertIsDisplayed()
            onNodeWithText("Save").assertDoesNotExist()
            onNodeWithTag(PLACE_SHARE_TAG).performClick()
        }
        assertEquals(
            listOf(PlaceAction.Directions, PlaceAction.ToggleBookmark, PlaceAction.Share),
            actions,
        )
    }

    @Test
    fun commentAction_isTheBoostRowAction() {
        val actions = mutableListOf<PlaceAction>()
        runComposeUiTest {
            setContent {
                AppTheme {
                    PlaceDetails(
                        place = place(),
                        comments = emptyList(),
                        photos = emptyList(),
                        bookmarked = false,
                        strings = strings(),
                        onAction = { actions += it },
                    )
                }
            }
            onAllNodesWithTag(PLACE_ADD_COMMENT_TAG).assertCountEquals(1)
            onNodeWithTag(PLACE_ADD_COMMENT_TAG).performClick()
            onNodeWithTag(PLACE_BOOST_TAG).performClick()
            onNodeWithTag(PLACE_REPORT_TAG).assertDoesNotExist()
            onNodeWithTag(PLACE_OVERFLOW_TAG).performClick()
            onNodeWithTag(PLACE_REPORT_TAG).performClick()
        }
        assertEquals(listOf(PlaceAction.AddComment, PlaceAction.Boost, PlaceAction.Report), actions)
    }

    @Test
    fun comments_showPublicAuthorNames() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    PlaceDetails(
                        place = place(),
                        comments = listOf(
                            org.btcmap.comment.CommentsAdapterItem(
                                id = 1L,
                                comment = "Named comment",
                                localizedDate = "Jan 1, 2026",
                                authorName = "satoshi",
                            ),
                            org.btcmap.comment.CommentsAdapterItem(
                                id = 2L,
                                comment = "Anonymous comment",
                                localizedDate = "Jan 2, 2026",
                            ),
                        ),
                        photos = emptyList(),
                        bookmarked = false,
                        strings = strings(),
                        onAction = {},
                    )
                }
            }
            onNodeWithText("Named comment").assertExists()
            onNodeWithText("satoshi").assertExists()
            onNodeWithText("Anonymous comment").assertExists()
            onNodeWithText("Jan 1, 2026").assertExists()
            onNodeWithText("Jan 2, 2026").assertExists()
        }
    }

    @Test
    fun tabsPanel_switchesBetweenCommentsAndActivity() {
        val openedUrls = mutableListOf<String>()
        runComposeUiTest {
            setContent {
                AppTheme {
                    PlaceTabsPanel(
                        comments = listOf(
                            org.btcmap.comment.CommentsAdapterItem(
                                id = 1L,
                                comment = "Named comment",
                                localizedDate = "Jan 1, 2026",
                                authorName = "satoshi",
                            ),
                        ),
                        history = listOf(
                            org.btcmap.api.PlaceHistoryItem(
                                type = org.btcmap.api.PlaceHistoryItem.TYPE_OSM,
                                placeId = PLACE_ID,
                                placeName = "Kart Cafe",
                                osmType = "node",
                                osmId = 123L,
                                version = 1L,
                                changesetId = null,
                                userId = null,
                                osmUserId = 12345L,
                                osmUserName = "alice",
                                osmUrl = "https://www.openstreetmap.org/node/123",
                                summary = null,
                                changes = listOf(
                                    org.btcmap.api.AreaActivityChange(
                                        type = org.btcmap.api.AreaActivityChange.TYPE_TAG_ADDED,
                                        key = "website",
                                        oldValue = null,
                                        newValue = "https://new.example",
                                        description = "",
                                    ),
                                ),
                                commentId = null,
                                comment = null,
                                anonymous = null,
                                durationDays = null,
                                date = "2026-04-20T12:00:00Z",
                            ),
                            org.btcmap.api.PlaceHistoryItem(
                                type = org.btcmap.api.PlaceHistoryItem.TYPE_COMMENT,
                                placeId = PLACE_ID,
                                placeName = "Kart Cafe",
                                osmType = null,
                                osmId = null,
                                version = null,
                                changesetId = null,
                                userId = 42L,
                                osmUserId = null,
                                osmUserName = null,
                                osmUrl = null,
                                summary = null,
                                changes = emptyList(),
                                commentId = 7L,
                                comment = "Great coffee",
                                anonymous = false,
                                durationDays = null,
                                date = "2026-04-19T12:00:00Z",
                            ),
                            org.btcmap.api.PlaceHistoryItem(
                                type = org.btcmap.api.PlaceHistoryItem.TYPE_BOOST,
                                placeId = PLACE_ID,
                                placeName = "Kart Cafe",
                                osmType = null,
                                osmId = null,
                                version = null,
                                changesetId = null,
                                userId = null,
                                osmUserId = null,
                                osmUserName = null,
                                osmUrl = null,
                                summary = null,
                                changes = emptyList(),
                                commentId = null,
                                comment = null,
                                anonymous = null,
                                durationDays = 30L,
                                date = "2026-04-18T12:00:00Z",
                            ),
                        ),
                        historyFailed = false,
                        onRetryHistory = {},
                        strings = strings(),
                        onOpenUrl = { openedUrls += it },
                        scrollable = false,
                    )
                }
            }
            onNodeWithText("Comments (1)").assertExists()
            onNodeWithText("Activity (3)").assertExists()
            onNodeWithText("Named comment").assertExists()
            onNodeWithText("Great coffee").assertDoesNotExist()

            onNodeWithTag(PLACE_ACTIVITY_TAB_TAG).performClick()
            onNodeWithText("alice added Kart Cafe").assertExists()
            onNodeWithText("Great coffee").assertExists()
            onNodeWithText("Boosted for 30 days").assertExists()
            onNodeWithText("Named comment").assertDoesNotExist()

            onNodeWithText("alice added Kart Cafe").performClick()
            assertEquals(listOf("https://www.openstreetmap.org/node/123"), openedUrls)
        }
    }

    @Test
    fun overflowMenu_revealsTheSiteLinks() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    PlaceDetails(
                        place = place(),
                        comments = emptyList(),
                        photos = emptyList(),
                        bookmarked = false,
                        strings = strings(),
                        onAction = {},
                    )
                }
            }
            onNodeWithText("Open in browser").assertDoesNotExist()
            onNodeWithTag(PLACE_OVERFLOW_TAG).performClick()
            onNodeWithText("Open in browser").assertIsDisplayed()
        }
    }

    @Test
    fun narrowHeader_keepsTheActionsOnTheirOwnRow() {
        val actions = mutableListOf<PlaceAction>()
        var expanded = false
        runComposeUiTest {
            setContent {
                AppTheme {
                    Box(modifier = Modifier.size(200.dp, 600.dp)) {
                        PlaceDetails(
                            place = place(name = "Cooling Solutions"),
                            comments = emptyList(),
                            photos = emptyList(),
                            bookmarked = false,
                            strings = strings(),
                            onAction = { actions += it },
                            onOpenFullScreen = { expanded = true },
                        )
                    }
                }
            }
            onNodeWithTag(PLACE_FULL_SCREEN_TAG).assertDoesNotExist()
            onNodeWithTag(PLACE_DIRECTIONS_TAG).assertExists()
            onNodeWithTag(PLACE_WATCH_TAG).assertExists()
            onNodeWithTag(PLACE_SHARE_TAG).assertExists()
            onNodeWithTag(PLACE_OVERFLOW_TAG).performClick()
            onNodeWithText("Open full screen").performClick()
            onNodeWithTag(PLACE_DIRECTIONS_TAG).performClick()
            onNodeWithTag(PLACE_SHARE_TAG).performClick()
        }
        assertEquals(true, expanded)
        assertEquals(listOf(PlaceAction.Directions, PlaceAction.Share), actions)
    }

    @Test
    fun header_preservesRoomForLongTitles() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    Box(modifier = Modifier.size(360.dp, 600.dp)) {
                        PlaceDetails(
                            place = place(name = "Cooling Solutions"),
                            comments = emptyList(),
                            photos = emptyList(),
                            bookmarked = false,
                            strings = strings(),
                            onAction = {},
                            onOpenFullScreen = {},
                        )
                    }
                }
            }
            onNodeWithTag(PLACE_DIRECTIONS_TAG).assertExists()
            onNodeWithTag(PLACE_FULL_SCREEN_TAG).assertDoesNotExist()
            onNodeWithTag(PLACE_OVERFLOW_TAG).performClick()
            onNodeWithText("Open full screen").assertIsDisplayed()
        }
    }

    @Test
    fun share_showsTheConfirmationUnderTheHeader() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    PlaceDetails(
                        place = place(),
                        comments = emptyList(),
                        photos = emptyList(),
                        bookmarked = false,
                        strings = strings(),
                        onAction = {},
                        shareConfirmation = "Place link copied to clipboard",
                    )
                }
            }
            onNodeWithTag(PLACE_SHARE_CONFIRMATION_TAG).assertDoesNotExist()
            onNodeWithTag(PLACE_SHARE_TAG).performClick()
            onNodeWithTag(PLACE_SHARE_CONFIRMATION_TAG).assertIsDisplayed()
        }
    }

    private fun photo(index: Long) = PlacePhoto(
        imageId = index,
        placeId = PLACE_ID,
        thumbnailUrl = "https://example.invalid/$index.jpg",
        fullUrl = "https://example.invalid/$index-full.jpg",
    )

    private fun place(name: String = "Kart Cafe") = Place(
        id = PLACE_ID,
        updatedAt = Instant.parse("2024-01-01T00:00:00Z"),
        lat = 0.0,
        lon = 0.0,
        icon = "storefront",
        name = name,
        localizedName = null,
        verifiedAt = null,
        address = null,
        openingHours = null,
        phone = null,
        website = null,
        email = null,
        twitter = null,
        facebook = null,
        instagram = null,
        line = null,
        requiredAppUrl = null,
        boostedUntil = null,
        comments = null,
        telegram = null,
        osmId = null,
    )

    private fun strings() = PlaceSheetStrings(
        directions = "Directions",
        openFullScreen = "Open full screen",
        share = "Share",
        viewOnBtcmap = "Open in browser",
        viewOnOsm = "View on OSM",
        editOnOsm = "Edit on OSM",
        notVerified = "Not verified",
        verificationWarningTitle = "Verification",
        verificationWarningOutdated = "Outdated",
        verificationWarningNotVerified = "Not verified",
        ok = "OK",
        companionWarning = { "Requires $it" },
        verify = "Verify",
        report = "Report",
        boost = "Boost",
        commentsTitle = { "Comments ($it)" },
        comment = "Comment",
        save = "Save",
        saved = "Saved",
        removeSaved = "Remove from saved places",
        close = "Close",
        moreActions = "More actions",
        collapse = "Collapse",
        lastVerified = { "Last verified $it" },
        addPhoto = "Add photo",
        uploadedBy = { "Uploaded by $it" },
        deletePhoto = "Delete photo",
        openingHoursClosed = "Closed",
        openingHoursOpen24_7 = "24/7",
        commentsTab = "Comments",
        activityTab = "Activity",
        activityTitle = { "Activity ($it)" },
        commentsEmpty = "No comments yet",
        activityEmpty = "No activity yet",
        activityError = "Couldn't load. Tap to retry.",
        activityTime = { it },
        boostLabel = { "Boosted for $it days" },
    )

    private companion object {
        const val PLACE_ID = 7L
    }
}
