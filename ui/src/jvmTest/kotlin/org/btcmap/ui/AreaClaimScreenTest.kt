package org.btcmap.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The claim-area screen: its steps, sign-in action and contact actions. */
@OptIn(ExperimentalTestApi::class)
class AreaClaimScreenTest {

    @Test
    fun signedOut_showsStepsAndSignInAction() {
        var signInClicks = 0
        runComposeUiTest {
            setContent {
                AppTheme {
                    AreaClaimScreen(
                        areaName = "Grand Paris",
                        signedInName = null,
                        labels = labels(),
                        onSignIn = { signInClicks++ },
                        onMatrix = {},
                        onTwitter = {},
                        onEmail = {},
                    )
                }
            }
            onNodeWithTag(AREA_CLAIM_SCREEN_TAG).assertIsDisplayed()
            onNodeWithText("Claim Grand Paris").assertIsDisplayed()
            onNodeWithText("Claim Grand Paris by following these steps:").assertIsDisplayed()
            onNodeWithText("Reach us on Matrix, X, or by email and tell us your username and that you would like to maintain Grand Paris.")
                .assertIsDisplayed()
            onNodeWithText("We'll give you area manager access and onboarding instructions.")
                .assertIsDisplayed()
            onNodeWithText("Join our Matrix Space").assertIsDisplayed()
            onNodeWithTag(AREA_CLAIM_SIGNED_IN_TAG).assertDoesNotExist()
            onNodeWithTag(AREA_CLAIM_SIGN_IN_TAG).performClick()
        }
        assertEquals(1, signInClicks)
    }

    @Test
    fun signedIn_showsUsernameInsteadOfSignInAction() {
        runComposeUiTest {
            setContent {
                AppTheme {
                    AreaClaimScreen(
                        areaName = "Grand Paris",
                        signedInName = "Satoshi Nakamoto",
                        labels = labels(),
                        onSignIn = {},
                        onMatrix = {},
                        onTwitter = {},
                        onEmail = {},
                        iconUrl = "file:///nonexistent.png",
                    )
                }
            }
            onNodeWithTag(AREA_CLAIM_ICON_TAG).assertIsDisplayed()
            onNodeWithTag(AREA_CLAIM_SIGNED_IN_TAG).assertIsDisplayed()
            onNodeWithText("Signed in as Satoshi Nakamoto").assertIsDisplayed()
            onNodeWithTag(AREA_CLAIM_SIGN_IN_TAG).assertDoesNotExist()
            // The scroll viewport can clip the contact button on hosts with different fonts.
            // Compare both controls at their full layout height.
            val status = onNodeWithTag(AREA_CLAIM_SIGNED_IN_TAG).getUnclippedBoundsInRoot()
            val contact = onNodeWithTag(AREA_CLAIM_CONTACT_TAG).getUnclippedBoundsInRoot()
            assertEquals(
                contact.bottom.value - contact.top.value,
                status.bottom.value - status.top.value,
                1f,
            )
        }
    }

    @Test
    fun contactActions_callBack() {
        var matrixClicks = 0
        var twitterClicks = 0
        var emailClicks = 0
        runComposeUiTest {
            setContent {
                AppTheme {
                    AreaClaimScreen(
                        areaName = "Grand Paris",
                        signedInName = null,
                        labels = labels(),
                        onSignIn = {},
                        onMatrix = { matrixClicks++ },
                        onTwitter = { twitterClicks++ },
                        onEmail = { emailClicks++ },
                    )
                }
            }
            onNodeWithTag(AREA_CLAIM_CONTACT_TAG).performClick()
            onNodeWithTag(AREA_CLAIM_TWITTER_TAG).performClick()
            onNodeWithTag(AREA_CLAIM_EMAIL_TAG).performClick()
        }
        assertEquals(1, matrixClicks)
        assertEquals(1, twitterClicks)
        assertEquals(1, emailClicks)
    }

    private fun labels() = AreaClaimLabels(
        title = { "Claim $it" },
        intro = { "Claim $it by following these steps:" },
        stepSignUpTitle = "Create an account",
        stepSignUpBody = "Sign up or sign in.",
        signIn = "Sign up or sign in",
        signedInAs = { "Signed in as $it" },
        stepContactTitle = "Contact us",
        stepContactBody = { "Reach us on Matrix, X, or by email and tell us your username and that you would like to maintain $it." },
        contactMatrix = "Join our Matrix Space",
        contactTwitter = "Message on X",
        contactEmail = "Email us",
        stepAccessTitle = "Get maintainer access",
        stepAccessBody = "We'll give you area manager access and onboarding instructions.",
    )
}
