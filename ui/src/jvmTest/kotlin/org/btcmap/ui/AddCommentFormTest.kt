package org.btcmap.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The add-comment form: comments post publicly by default, with an opt-in anonymous switch. */
class AddCommentFormTest {

    private val labels = AddCommentLabels(
        disclosure = "Disclosure",
        currentFee = "Current fee:",
        comment = "Comment",
        placeholder = "Say something",
        anonymous = "Anonymous",
        anonymousDescription = "Hide your username from this comment",
        continueLabel = "Continue",
        emptyComment = "Comment cannot be empty",
        failedToLoad = "Failed to load",
        tapToRetry = "Tap to retry",
    )

    private val state = AddCommentUiState(
        quote = "500 sats",
        loadingQuote = false,
        quoteFailed = false,
        inputEnabled = true,
        actionsEnabled = true,
        ordering = false,
        showContinue = true,
        labels = labels,
    )

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun defaultSwitchOff_postsPublicComment() {
        var posted: Pair<String, Boolean>? = null
        runComposeUiTest {
            setContent {
                AppTheme {
                    AddCommentForm(
                        state = state,
                        onRetry = {},
                        onContinue = { comment, anonymous -> posted = comment to anonymous },
                    )
                }
            }
            onNodeWithTag(COMMENT_ANONYMOUS_TAG).assertIsOff()
            onNodeWithTag(COMMENT_FIELD_TAG).performTextInput("Great coffee")
            onNodeWithTag(COMMENT_CONTINUE_TAG).performClick()
            waitUntil(timeoutMillis = 5_000) { posted != null }
        }
        assertEquals("Great coffee" to false, posted)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun togglingSwitchOn_postsAnonymously() {
        var posted: Pair<String, Boolean>? = null
        runComposeUiTest {
            setContent {
                AppTheme {
                    AddCommentForm(
                        state = state,
                        onRetry = {},
                        onContinue = { comment, anonymous -> posted = comment to anonymous },
                    )
                }
            }
            onNodeWithTag(COMMENT_ANONYMOUS_TAG).assertIsOff().performClick()
            onNodeWithTag(COMMENT_ANONYMOUS_TAG).assertIsOn()
            onNodeWithTag(COMMENT_FIELD_TAG).performTextInput("Anonymous tip")
            onNodeWithTag(COMMENT_CONTINUE_TAG).performClick()
            waitUntil(timeoutMillis = 5_000) { posted != null }
        }
        assertEquals("Anonymous tip" to true, posted)
    }
}
