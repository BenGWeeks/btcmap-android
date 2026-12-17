package org.btcmap.ui

import kotlinx.coroutines.withContext
import org.btcmap.platform.ioDispatcher
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import kotlin.math.roundToInt

actual suspend fun encodeCroppedAvatar(
    source: ByteArray,
    crop: AvatarCrop,
    outputSize: Int,
): ByteArray = withContext(ioDispatcher) {
    val image = ImageIO.read(ByteArrayInputStream(source))
        ?: error("Could not decode image")

    val left = (crop.left * image.width).roundToInt().coerceIn(0, image.width - 1)
    val top = (crop.top * image.height).roundToInt().coerceIn(0, image.height - 1)
    val width = (crop.width * image.width).roundToInt().coerceIn(1, image.width - left)
    val height = (crop.height * image.height).roundToInt().coerceIn(1, image.height - top)

    val cropped = image.getSubimage(left, top, width, height)
    val scaled = BufferedImage(outputSize, outputSize, BufferedImage.TYPE_INT_RGB)
    val graphics = scaled.createGraphics()
    try {
        graphics.drawImage(cropped, 0, 0, outputSize, outputSize, Color.WHITE, null)
    } finally {
        graphics.dispose()
    }

    ByteArrayOutputStream().use { out ->
        val writer = ImageIO.getImageWritersByFormatName("jpg").next()
        try {
            ImageIO.createImageOutputStream(out).use { stream ->
                writer.output = stream
                val params = writer.defaultWriteParam.apply {
                    if (canWriteCompressed()) {
                        compressionMode = ImageWriteParam.MODE_EXPLICIT
                        compressionQuality = 0.9f
                    }
                }
                writer.write(null, IIOImage(scaled, null, null), params)
            }
        } finally {
            writer.dispose()
        }
        out.toByteArray()
    }
}
