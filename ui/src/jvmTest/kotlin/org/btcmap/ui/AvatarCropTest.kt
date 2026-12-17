package org.btcmap.ui

import androidx.compose.ui.geometry.Offset
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class AvatarCropTest {
    @Test
    fun avatarCropRect_centresAndCropsAWideImage() {
        val crop = avatarCropRect(
            imageWidth = 200,
            imageHeight = 100,
            cropSize = 100f,
            zoom = 1f,
            offset = Offset.Zero,
        )

        assertEquals(0.25f, crop.left, 0.001f)
        assertEquals(0f, crop.top, 0.001f)
        assertEquals(0.5f, crop.width, 0.001f)
        assertEquals(1f, crop.height, 0.001f)
    }

    @Test
    fun avatarCropRect_zoomsAroundTheCentre() {
        val crop = avatarCropRect(
            imageWidth = 200,
            imageHeight = 100,
            cropSize = 100f,
            zoom = 2f,
            offset = Offset.Zero,
        )

        assertEquals(0.375f, crop.left, 0.001f)
        assertEquals(0.25f, crop.width, 0.001f)
        assertEquals(0.5f, crop.height, 0.001f)
    }

    @Test
    fun clampAvatarOffset_keepsTheCropWindowCovered() {
        val offset = clampAvatarOffset(
            offset = Offset(999f, -999f),
            zoom = 1f,
            imageWidth = 200,
            imageHeight = 100,
            cropSize = 100f,
        )

        assertEquals(50f, offset.x, 0.001f)
        assertEquals(0f, offset.y, 0.001f)
    }

    @Test
    fun encodeCroppedAvatar_cropsTheChosenHalfAndScalesIt() = runBlocking {
        val source = BufferedImage(200, 100, BufferedImage.TYPE_INT_RGB)
        val graphics = source.createGraphics()
        graphics.color = Color.RED
        graphics.fillRect(0, 0, 100, 100)
        graphics.color = Color.BLUE
        graphics.fillRect(100, 0, 100, 100)
        graphics.dispose()
        val sourceBytes = ByteArrayOutputStream().use { out ->
            ImageIO.write(source, "png", out)
            out.toByteArray()
        }

        val encoded = encodeCroppedAvatar(
            source = sourceBytes,
            crop = AvatarCrop(left = 0f, top = 0f, width = 0.5f, height = 1f),
            outputSize = 64,
        )

        val result = ImageIO.read(ByteArrayInputStream(encoded))
        assertEquals(64, result.width)
        assertEquals(64, result.height)
        val pixel = result.getRGB(32, 32)
        val red = (pixel shr 16) and 0xFF
        val blue = pixel and 0xFF

        // The cropped half is the red one, so red must dominate.
        assertTrue(red > blue)
    }
}
