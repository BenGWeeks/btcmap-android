package org.btcmap.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ActivityFeedScreenTest {
    @Test
    fun filtersKeepOriginalTargetsAndHideEmptyDates() = runComposeUiTest {
        val rows = listOf(
            ActivityFeedRow("a", "new", "Today", "add_location", "Cafe", "Added", "1h"),
            ActivityFeedRow("b", "boost", "Yesterday", "bolt", "Bakery", "Boosted", "1d"),
        )
        var opened = ""
        setContent {
            AppTheme {
                ActivityFeedScreen(
                    ActivityFeedState.Content(rows),
                    onItemClick = { opened = it },
                    onRetry = {},
                    kinds = linkedMapOf("" to "All", "new" to "New", "boost" to "Boosts"),
                )
            }
        }
        onNodeWithText("Boosts  1").performClick()
        onNodeWithText("Today").assertDoesNotExist()
        onNodeWithText("Cafe").assertDoesNotExist()
        onNodeWithText("Bakery").performClick()
        assertEquals("b", opened)
        onNodeWithText("All  2").performClick()
        onNodeWithText("Today").assertExists()
        onNodeWithText("Cafe").performClick()
        assertEquals("a", opened)
    }

    @Test
    fun errorStillOffersRetry() = runComposeUiTest {
        var retries = 0
        setContent {
            AppTheme {
                ActivityFeedScreen(ActivityFeedState.Empty("Retry", true), {}, { retries++ })
            }
        }
        onNodeWithTag(FEED_RETRY_TAG).performClick()
        assertEquals(1, retries)
    }
}
