package org.btcmap.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.withContext
import org.btcmap.platform.ioDispatcher
import org.jetbrains.skia.*

@Composable
actual fun PlatformSystemBarIcons(light: Boolean) = Unit

actual fun qrBitmap(text: String, size: Int): ImageBitmap = drawQrBitmap(text, size)

actual fun decodeImageBitmap(bytes: ByteArray): ImageBitmap =
    Image.makeFromEncoded(bytes).toComposeImageBitmap()

actual suspend fun encodeCroppedAvatar(
    source: ByteArray,
    crop: AvatarCrop,
    outputSize: Int,
): ByteArray = withContext(ioDispatcher) {
    Image.makeFromEncoded(source).withResource { image ->
        Surface.makeRasterN32Premul(outputSize, outputSize).withResource { surface ->
            val rect = Rect.makeXYWH(
                crop.left * image.width, crop.top * image.height,
                crop.width * image.width, crop.height * image.height,
            )
            surface.canvas.clear(Color.WHITE)
            surface.canvas.drawImageRect(image, rect, Rect.makeWH(outputSize.toFloat(), outputSize.toFloat()))
            surface.makeImageSnapshot().withResource { result ->
                checkNotNull(result.encodeToData(EncodedImageFormat.JPEG, 90)).withResource { it.bytes }
            }
        }
    }
}

private inline fun <T : org.jetbrains.skia.impl.Managed, R> T.withResource(block: (T) -> R): R =
    try { block(this) } finally { close() }
