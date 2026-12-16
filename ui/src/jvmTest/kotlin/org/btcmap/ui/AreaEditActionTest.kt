package org.btcmap.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The area screen's top-bar edit action: hidden without permission, wired otherwise. */
class AreaEditActionTest {

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun withoutEditCallback_noActionIsDrawn() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    AreaEditAction(contentDescription = "Edit area", onEdit = null)
                }
            }
            onNodeWithTag(AREA_EDIT_TAG).assertDoesNotExist()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun withEditCallback_rendersAndClicks() {
        var clicks = 0
        runComposeUiTest {
            setContent {
                AppTheme {
                    AreaEditAction(
                        contentDescription = "Edit area",
                        onEdit = { clicks++ },
                    )
                }
            }
            onNodeWithTag(AREA_EDIT_TAG).assertIsDisplayed()
            onNodeWithContentDescription("Edit area").assertIsDisplayed().performClick()
        }
        assertEquals(1, clicks)
    }
}
