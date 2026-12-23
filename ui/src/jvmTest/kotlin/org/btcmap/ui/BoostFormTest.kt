package org.btcmap.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals

class BoostFormTest {
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun choosingAnotherPriceOnlyOrdersOnContinue() = runComposeUiTest {
        val plan = mutableStateOf("three")
        val ordered = mutableListOf<String>()
        setContent {
            AppTheme {
                BoostForm(
                    state = BoostFormUiState(
                        description = "Boost",
                        durationTitle = "Duration",
                        options = listOf(BoostOption("one", "1 month · 5,000 sat"), BoostOption("three", "3 months · 10,000 sat")),
                        continueLabel = "Continue",
                        selectedKey = plan.value,
                        optionsEnabled = true,
                        actionsEnabled = true,
                    ),
                    onSelect = { plan.value = it },
                    onContinue = { ordered += plan.value },
                )
            }
        }
        onNodeWithText("3 months · 10,000 sat").assertExists()
        onNodeWithTag(BOOST_PLAN_TAG).performClick()
        onNodeWithTag(BOOST_OPTION_TAG_PREFIX + "one").performClick()
        onNodeWithText("1 month · 5,000 sat").assertExists()
        assertEquals(emptyList(), ordered)
        onNodeWithTag(BOOST_CONTINUE_TAG).performClick()
        assertEquals(listOf("one"), ordered)
    }
}
