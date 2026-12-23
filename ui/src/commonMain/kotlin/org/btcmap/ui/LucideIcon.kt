package org.btcmap.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser

internal fun lucidePath(glyph: String): Path? =
    lucidePathData(glyph)?.let { PathParser().parsePathString(it).toPath() }

private val lucideStroke = Stroke(width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)

/** Use the same 24-unit artwork for Compose controls and the rasterised MapLibre pins. */
internal fun DrawScope.drawLucide(path: Path, tint: Color, side: Float, at: Offset = center) {
    translate(at.x - side / 2f, at.y - side / 2f) {
        scale(side / 24f, pivot = Offset.Zero) {
            drawPath(path, color = tint, style = lucideStroke)
        }
    }
}
