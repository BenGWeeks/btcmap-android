package org.btcmap.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The change-display-name form: optional, saved trimmed, blank clears. */
class ChangeDisplayNameFormTest {

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun filledDisplayName_savesTrimmed() {
        var saved: String? = ""
        runComposeUiTest {
            setContent {
                AppTheme {
                    ChangeDisplayNameForm(
                        currentDisplayName = null,
                        labels = TEST_PROFILE_FORM_LABELS,
                        onCancel = {},
                        save = { saved = it },
                    )
                }
            }
            onNodeWithTag(PROFILE_DISPLAY_NAME_FIELD_TAG).performTextInput(" Alice A. ")
            onNodeWithTag(PROFILE_DISPLAY_NAME_SAVE_TAG).performClick()
        }
        assertEquals("Alice A.", saved)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun blankDisplayName_clearsIt() {
        var saved: String? = "unchanged"
        runComposeUiTest {
            setContent {
                AppTheme {
                    ChangeDisplayNameForm(
                        currentDisplayName = "Alice A.",
                        labels = TEST_PROFILE_FORM_LABELS,
                        onCancel = {},
                        save = { saved = it },
                    )
                }
            }
            onNodeWithTag(PROFILE_DISPLAY_NAME_FIELD_TAG).performTextClearance()
            onNodeWithTag(PROFILE_DISPLAY_NAME_SAVE_TAG).performClick()
        }
        assertNull(saved)
    }
}
