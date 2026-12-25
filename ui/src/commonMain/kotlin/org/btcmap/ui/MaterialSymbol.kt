package org.btcmap.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * Renders a Lucide icon by its existing Material Symbols key. Unmapped user notes
 * and place categories still use the full symbol font supplied by [AppTheme].
 *
 * [contentDescription] is null for decorative icons; the ligature name is never
 * announced.
 */
@Composable
fun MaterialSymbol(
    glyph: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: TextUnit = 24.sp,
) {
    val semantics = if (contentDescription != null) {
        Modifier.semantics { this.contentDescription = contentDescription }
    } else {
        Modifier.clearAndSetSemantics {}
    }

    val path = remember(glyph) { lucidePath(glyph) }
    if (path != null) {
        val side = with(LocalDensity.current) { size.toDp() }
        Canvas(modifier.then(semantics).size(side)) {
            drawLucide(path, tint, this.size.minDimension)
        }
        return
    }

    val font = LocalIconFont.current
    if (font == null) {
        // Keep the accessible name and layout without rendering a raw ligature.
        androidx.compose.foundation.layout.Box(modifier.then(semantics).size(with(LocalDensity.current) { size.toDp() }))
        return
    }
    Text(
        text = glyph,
        fontFamily = font,
        fontSize = size,
        color = tint,
        modifier = modifier.then(semantics),
    )
}
