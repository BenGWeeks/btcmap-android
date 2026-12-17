package org.btcmap.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.withContext
import org.btcmap.platform.ioDispatcher
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

actual suspend fun encodeCroppedAvatar(
    source: ByteArray,
    crop: AvatarCrop,
    outputSize: Int,
): ByteArray = withContext(ioDispatcher) {
    val bitmap = BitmapFactory.decodeByteArray(source, 0, source.size)
        ?: error("Could not decode image")

    try {
        val left = (crop.left * bitmap.width).roundToInt().coerceIn(0, bitmap.width - 1)
        val top = (crop.top * bitmap.height).roundToInt().coerceIn(0, bitmap.height - 1)
        val width = (crop.width * bitmap.width).roundToInt()
            .coerceIn(1, bitmap.width - left)
        val height = (crop.height * bitmap.height).roundToInt()
            .coerceIn(1, bitmap.height - top)

        val cropped = Bitmap.createBitmap(bitmap, left, top, width, height)
        val scaled = Bitmap.createScaledBitmap(cropped, outputSize, outputSize, true)
        try {
            ByteArrayOutputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 90, out)
                out.toByteArray()
            }
        } finally {
            if (scaled !== bitmap) scaled.recycle()
            if (cropped !== bitmap && cropped !== scaled) cropped.recycle()
        }
    } finally {
        bitmap.recycle()
    }
}
