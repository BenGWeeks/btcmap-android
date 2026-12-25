package org.btcmap.ui.map

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import org.btcmap.ui.AppTheme

/** The map's add FAB expands its chooser and runs the chosen action. */
@OptIn(ExperimentalTestApi::class)
class AddLocationActionTest {

    @Test
    fun opensMenuAndRunsChosenAction() {
        var picked = ""
        runComposeUiTest {
            setContent {
                AppTheme {
                    AddLocationAction(
                        menuLabel = "Add", closeLabel = "Close",
                        onAddPlace = { picked = "place" },
                        onAddEvent = { picked = "event" },
                        onAddNote = { picked = "note" },
                        labels = AddLocationLabels(
                            addPlace = "Add place",
                            addEvent = "Add event",
                            addNote = "Add note",
                        ),
                        containerColor = Color.DarkGray,
                        contentColor = Color.White,
                    )
                }
            }

            onNodeWithText("Add place").assertDoesNotExist()
            onNodeWithTag(ADD_LOCATION_FAB_TAG).performClick()
            waitForIdle()
            onNodeWithText("Add place").assertExists()
            onNodeWithText("Add event").assertExists()
            onNodeWithText("Add note").assertExists()

            onNodeWithText("Add event").performClick()
            waitForIdle()
            assertEquals("event", picked)
            onNodeWithText("Add event").assertDoesNotExist()
        }
    }
}
