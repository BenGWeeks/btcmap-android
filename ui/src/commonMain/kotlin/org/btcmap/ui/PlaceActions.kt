package org.btcmap.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The place sheet and the payment step use the same action hierarchy. */
internal object PlaceColors {
    private val dark: Boolean @Composable get() = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val surface: Color @Composable get() = if (dark) Color(0xFF192533) else Color.White
    val accent: Color @Composable get() = if (dark) Color(0xFF86DFDF) else Color(0xFF006E7E)
    val amber: Color @Composable get() = if (dark) Color(0xFFFFCF85) else Color(0xFF8A4904)
    val amberSurface: Color @Composable get() = if (dark) Color(0xFF503619) else Color(0xFFFFF2D6)
}

internal enum class ActionStyle { Primary, Secondary, Boost }

@Composable
internal fun PlaceButton(
    label: String,
    glyph: String,
    modifier: Modifier = Modifier,
    style: ActionStyle = ActionStyle.Secondary,
    onClick: () -> Unit,
) {
    val primary = style == ActionStyle.Primary
    val background = when (style) {
        ActionStyle.Primary -> PlaceColors.accent
        ActionStyle.Secondary -> Color.Transparent
        ActionStyle.Boost -> PlaceColors.amberSurface
    }
    val foreground = when (style) {
        ActionStyle.Primary -> PlaceColors.surface
        ActionStyle.Secondary -> PlaceColors.accent
        ActionStyle.Boost -> PlaceColors.amber
    }
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(15.dp),
        colors = ButtonDefaults.buttonColors(containerColor = background, contentColor = foreground),
        border = if (primary) null else BorderStroke(1.dp, foreground.copy(alpha = 0.3f)),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
    ) {
        MaterialSymbol(glyph, contentDescription = null, size = 20.sp)
        Spacer(Modifier.width(6.dp))
        Text(label, textAlign = TextAlign.Center)
    }
}
