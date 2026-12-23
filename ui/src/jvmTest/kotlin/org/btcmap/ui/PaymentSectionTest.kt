package org.btcmap.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.btcmap.payment.PaymentInvoice

/**
 * The shared invoice block with the host's actions. The QR is generated
 * locally from the invoice, so no network takes part.
 */
class PaymentSectionTest {

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun invoice_showsThePayCopyAndStartOverActions() {
        val actions = mutableListOf<String>()
        runComposeUiTest {
            setContent {
                AppTheme {
                    InvoicePaymentSection(
                        summary = "3 months · 10,000 sat",
                        invoice = PaymentInvoice("id", BOLT11),
                        labels = TEST_INVOICE_SECTION_LABELS,
                        onPay = { actions += "pay $it" },
                        onCopy = { actions += "copy $it" },
                        onStartOver = {},
                    )
                }
            }
            onNodeWithText("3 months · 10,000 sat").assertIsDisplayed()
            onNodeWithText("Pay in wallet").assertIsDisplayed().performClick()
            onNodeWithText("Copy Lightning invoice").assertIsDisplayed().performClick()
            assertEquals(listOf("pay $BOLT11", "copy $BOLT11"), actions)
            onNodeWithText("Start over").assertIsDisplayed()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun startOver_asksBeforeDiscarding() {
        var discarded = false
        runComposeUiTest {
            setContent {
                AppTheme {
                    InvoicePaymentSection(
                        summary = "3 months · 10,000 sat",
                        invoice = PaymentInvoice("id", BOLT11),
                        labels = TEST_INVOICE_SECTION_LABELS,
                        onPay = {},
                        onCopy = {},
                        onStartOver = { discarded = true },
                    )
                }
            }
            onNodeWithText("Start over").performClick()
            onNodeWithText("Cancel").performClick()
            onNodeWithText("Pay in wallet").assertIsDisplayed()
            onNodeWithText("Start over").performClick()
            // The invoice is not dropped until the confirmation is accepted.
            assertFalse(discarded)
            onNodeWithTag(PAYMENT_DISCARD_TAG).performClick()
        }
        assertTrue(discarded)
    }

    private companion object {
        const val BOLT11 = "lnbc1u1p3exampleinvoice"
    }
}
