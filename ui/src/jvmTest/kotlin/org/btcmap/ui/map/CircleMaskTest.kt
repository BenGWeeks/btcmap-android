package org.btcmap.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertTrue

/** The circular mask leaves an anti-aliased edge rather than a hard cut. */
@OptIn(ExperimentalTestApi::class)
class CircleMaskTest {

    @Test
    fun circularMaskHasAntiAliasedEdge() = runComposeUiTest {
        setContent {
            Box(modifier = Modifier.size(32.dp).background(Color.Black)) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .circleMask()
                        .background(Color.White),
                )
            }
        }

        val pixels = onRoot().captureToImage().toPixelMap()
        val edge = (0 until 16).map { i -> pixels[i, i] }
        val mixed = edge.filter { it.red > 0.05f && it.red < 0.95f }
        assertTrue(
            mixed.isNotEmpty(),
            "expected anti-aliased edge pixels, got ${edge.map { it.red }} " +
                "corner=${pixels[0, 0]} centre=${pixels[16, 16]}",
        )
    }
}
