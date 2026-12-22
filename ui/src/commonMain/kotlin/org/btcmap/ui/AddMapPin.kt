package org.btcmap.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser

/** The artwork in website/static/logo.svg with a plus in the centre of its roundel. */
@Composable
internal fun AddMapPin(modifier: Modifier) {
    val outline = MapMenuColors.surface
    Spacer(modifier.drawWithCache {
        val pin = PathParser().parsePathString(
            "M0 133.016C0 49.881 67.6165 0 133.016 0C198.416 0 266.032 49.881 266.032 133.016" +
                "C266.032 212.826 146.318 334.757 140.775 340.3C138.558 342.517 136.342 343.625 133.016 343.625" +
                "C129.691 343.625 127.474 342.517 125.257 340.3C119.714 334.757 0 211.717 0 133.016Z",
        ).toPath()
        val blue = PathParser().parsePathString(
            "M135.349 179.688L233.361 270.699C311.77 173.621 287.812 79.3429 266.031 44.3386L135.349 179.688Z",
        ).toPath()
        val factor = minOf(size.width / 296f, size.height / 374f)
        val centre = Offset(130.682f, 140.017f)
        val road = Color(0xFF53C5D5)
        onDrawBehind {
            translate(size.width / 2 - 133f * factor, size.height / 2 - 172f * factor) {
                scale(factor, pivot = Offset.Zero) {
                    drawPath(pin, outline, style = Stroke(width = 26f))
                    drawPath(pin, Color(0xFF0B9072))
                    clipPath(pin) {
                        val base = Offset(132.177f, 171.819f)
                        rotate(45f, base) { drawRect(Color(0xFF0099AF), base, Size(131.567f, 133.678f)) }
                        drawPath(blue, Color(0xFF051173))
                        val left = Offset(36.499f, 247.691f)
                        val right = Offset(153.107f, 172.688f)
                        rotate(-45f, left) { drawRect(road, left, Size(291.246f, 38.318f)) }
                        rotate(45f, right) { drawRect(road, right, Size(120.044f, 38.318f)) }
                    }
                    drawCircle(Color(0xFFE4EBEC), 79.343f, centre)
                    val x = Offset(44f, 0f)
                    val y = Offset(0f, 44f)
                    drawLine(BtcMapBrandBlue, centre - x, centre + x, 24f, StrokeCap.Round)
                    drawLine(BtcMapBrandBlue, centre - y, centre + y, 24f, StrokeCap.Round)
                }
            }
        }
    })
}
