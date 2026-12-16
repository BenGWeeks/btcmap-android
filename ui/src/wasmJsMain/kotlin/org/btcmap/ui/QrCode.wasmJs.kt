package org.btcmap.ui

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint

/** Draws the shared QR matrix on the browser. */
actual fun qrBitmap(text: String, size: Int): ImageBitmap {
    val matrix = encodeQrCode(text.encodeToByteArray())
    val modules = matrix.size
    val cell = size.toFloat() / (modules + 2 * QR_QUIET_ZONE_MODULES)

    val bitmap = ImageBitmap(size, size)
    val canvas = Canvas(bitmap)
    canvas.drawRect(
        left = 0f,
        top = 0f,
        right = size.toFloat(),
        bottom = size.toFloat(),
        paint = Paint().apply { color = Color.White },
    )
    val black = Paint().apply { color = Color.Black }
    // Draw each row's dark modules as runs, so the browser issues far fewer
    // canvas calls than one per module.
    for (y in 0 until modules) {
        var x = 0
        while (x < modules) {
            if (!matrix[y][x]) {
                x++
                continue
            }
            val start = x
            while (x < modules && matrix[y][x]) x++
            canvas.drawRect(
                left = (start + QR_QUIET_ZONE_MODULES) * cell,
                top = (y + QR_QUIET_ZONE_MODULES) * cell,
                right = (x + QR_QUIET_ZONE_MODULES) * cell,
                bottom = (y + 1 + QR_QUIET_ZONE_MODULES) * cell,
                paint = black,
            )
        }
    }
    return bitmap
}
