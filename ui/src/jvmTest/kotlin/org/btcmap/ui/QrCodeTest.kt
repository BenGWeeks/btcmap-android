package org.btcmap.ui

import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import kotlin.test.Test
import kotlin.test.assertEquals

/** The QR the shared encoder builds for a Lightning invoice must scan back to it. */
class QrCodeTest {

    private val invoice = "lnbc1u1p3exampleinvoice"

    @Test
    fun encodesScannableQr() {
        assertDecodes(invoice)
    }

    @Test
    fun encodesLongInvoiceWithVersionInfo() {
        assertDecodes("lnbc" + "a".repeat(600))
    }

    @Test
    fun encodesNonAsciiText() {
        assertDecodes("café ☕ bitcoin")
    }

    private fun assertDecodes(text: String) {
        val matrix = encodeQrCode(text.encodeToByteArray())
        val border = 4
        val scale = 4
        val size = (matrix.size + border * 2) * scale
        val pixels = IntArray(size * size) { index ->
            val pixelX = index % size
            val pixelY = index / size
            val x = pixelX / scale - border
            val y = pixelY / scale - border
            val dark = x in matrix.indices && y in matrix.indices && matrix[y][x]
            if (dark) 0x000000 else 0xFFFFFF
        }

        val result = MultiFormatReader().decode(
            BinaryBitmap(HybridBinarizer(RGBLuminanceSource(size, size, pixels))),
        )

        assertEquals(text, result.text)
    }
}
