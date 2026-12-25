package org.btcmap.ui.map

import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** The shadow every floating map control casts over the map. */
internal val MAP_OVERLAY_SHADOW = 3.dp

/** The hairline outline that separates every floating map control from the map. */
internal val MAP_OVERLAY_OUTLINE = 1.dp

/**
 * Circular controls use a slightly heavier outline centred on the visual edge,
 * so it fully covers the button or image edge instead of letting it show
 * through the outline's antialiased outer pixels.
 */
internal val MAP_CIRCLE_OUTLINE = 1.5.dp

/**
 * Gives a floating map control the same shadow and hairline outline as the
 * search bar, so pale surfaces and configurable button colours still separate
 * from both light and dark map tiles.
 */
@Composable
internal fun Modifier.mapControlChrome(shape: Shape = CircleShape): Modifier {
    val outline = MaterialTheme.colorScheme.outlineVariant
    return this
        .shadow(MAP_OVERLAY_SHADOW, shape, clip = false)
        .border(MAP_OVERLAY_OUTLINE, outline, shape)
}

/**
 * The circular form of [mapControlChrome]. The outline is drawn as a stroked
 * circle rather than a shape border so it stays smooth on the curved edge,
 * and [inset] matches the visual circle of an icon button whose touch target is
 * larger than the button itself.
 */
@Composable
internal fun Modifier.mapCircleControlChrome(inset: Dp = 0.dp): Modifier {
    val outline = MaterialTheme.colorScheme.outlineVariant
    val shadowShape = if (inset > 0.dp) InsetCircleShape(inset) else CircleShape
    return this
        .shadow(MAP_OVERLAY_SHADOW, shadowShape, clip = false)
        .drawWithContent {
            drawContent()
            val strokePx = MAP_CIRCLE_OUTLINE.toPx()
            val insetPx = inset.toPx()
            drawCircle(
                color = outline,
                radius = (size.minDimension / 2f - insetPx).coerceAtLeast(0f),
                style = Stroke(width = strokePx),
            )
        }
}

/**
 * Masks content to a circle, optionally inset from the layout bounds. Drawn as
 * a direct path clip rather than an offscreen layer, so the image stays at the
 * canvas's full resolution on the desktop's scaled windows instead of being
 * rasterised at a lower scale.
 */
internal fun Modifier.circleMask(inset: Dp = 0.dp): Modifier = drawWithContent {
    val radius = (size.minDimension / 2f - inset.toPx()).coerceAtLeast(0f)
    val centerX = size.width / 2f
    val centerY = size.height / 2f
    val circle = Path().apply {
        addOval(
            Rect(
                centerX - radius,
                centerY - radius,
                centerX + radius,
                centerY + radius,
            ),
        )
    }
    clipPath(circle) {
        this@drawWithContent.drawContent()
    }
}

/** A circle inset from the layout bounds, for icon buttons with a wider touch target. */
private class InsetCircleShape(private val inset: Dp) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val insetPx = with(density) { inset.toPx() }
        val left = insetPx
        val top = insetPx
        val right = (size.width - insetPx).coerceAtLeast(left)
        val bottom = (size.height - insetPx).coerceAtLeast(top)
        val path = Path().apply {
            addOval(Rect(left, top, right, bottom))
        }
        return Outline.Generic(path)
    }
}
