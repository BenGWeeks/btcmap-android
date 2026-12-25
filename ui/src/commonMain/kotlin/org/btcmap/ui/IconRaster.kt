package org.btcmap.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Renders [painter] into a [targetPx]-square bitmap using a proper box-like
 * downscale. Compose's bitmap filtering samples only a small neighbourhood when
 * minifying a large image in one step, which makes small icons alias badly;
 * halving the image first averages the source pixels and keeps edges smooth.
 */
internal fun rasterizeIcon(painter: Painter, targetPx: Int): ImageBitmap {
    require(targetPx > 0)
    val intrinsic = painter.intrinsicSize
    val intrinsicWidth = if (intrinsic.width.isFinite() && intrinsic.width > 0f) {
        intrinsic.width.roundToInt()
    } else {
        targetPx
    }
    val intrinsicHeight = if (intrinsic.height.isFinite() && intrinsic.height > 0f) {
        intrinsic.height.roundToInt()
    } else {
        targetPx
    }
    val longest = max(intrinsicWidth, intrinsicHeight)
    val sourceScale = if (longest > MAX_ICON_SOURCE_PX) {
        MAX_ICON_SOURCE_PX.toFloat() / longest
    } else {
        1f
    }
    val sourceWidth = max(1, (intrinsicWidth * sourceScale).roundToInt())
    val sourceHeight = max(1, (intrinsicHeight * sourceScale).roundToInt())

    val source = drawBitmap(sourceWidth, sourceHeight) {
        with(painter) {
            draw(size = Size(sourceWidth.toFloat(), sourceHeight.toFloat()))
        }
    }

    var current = source
    while (current.width / 2 >= targetPx && current.height / 2 >= targetPx) {
        val nextWidth = current.width / 2
        val nextHeight = current.height / 2
        current = resize(current, nextWidth, nextHeight, FilterQuality.Low)
    }
    return cropToSquare(current, targetPx)
}

private fun resize(
    source: ImageBitmap,
    width: Int,
    height: Int,
    filterQuality: FilterQuality,
): ImageBitmap = drawBitmap(width, height) {
    drawImage(
        image = source,
        dstSize = IntSize(width, height),
        filterQuality = filterQuality,
    )
}

private fun cropToSquare(source: ImageBitmap, size: Int): ImageBitmap {
    if (source.width == size && source.height == size) return source
    val scale = max(size.toFloat() / source.width, size.toFloat() / source.height)
    val drawWidth = (source.width * scale).roundToInt()
    val drawHeight = (source.height * scale).roundToInt()
    return drawBitmap(size, size) {
        drawImage(
            image = source,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(source.width, source.height),
            dstOffset = IntOffset(
                ((size - drawWidth) / 2f).roundToInt(),
                ((size - drawHeight) / 2f).roundToInt(),
            ),
            dstSize = IntSize(drawWidth, drawHeight),
            filterQuality = FilterQuality.High,
        )
    }
}

private inline fun drawBitmap(
    width: Int,
    height: Int,
    block: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit,
): ImageBitmap {
    val bitmap = ImageBitmap(width, height)
    CanvasDrawScope().draw(
        density = Density(1f),
        layoutDirection = LayoutDirection.Ltr,
        canvas = Canvas(bitmap),
        size = Size(width.toFloat(), height.toFloat()),
        block = block,
    )
    return bitmap
}

private const val MAX_ICON_SOURCE_PX = 512
