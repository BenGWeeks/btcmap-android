package org.btcmap.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.btcmap.settings.Appearance
import org.btcmap.settings.MapColor
import org.btcmap.settings.setMapColor
import org.btcmap.settings.MapStyle
import org.btcmap.settings.Settings
import org.btcmap.settings.appearance
import org.btcmap.settings.mapStyle

@Composable
fun AppearancePage(
    settings: Settings,
    labels: SettingsPageLabels,
    onAppearanceChange: (Appearance) -> Unit,
) {
    var selected by remember(settings) { mutableStateOf(settings.appearance) }
    var style by remember(settings) { mutableStateOf(settings.mapStyle) }
    var hasOverrides by remember(settings) {
        mutableStateOf(MapColor.entries.any { settings.getIntOrNull(it.key) != null })
    }
    var picking by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val heading = MaterialTheme.typography.titleMedium
    ContentColumn(scroll = true, margin = true, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(labels.themeTitle, style = heading, modifier = Modifier.padding(top = 16.dp))
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Appearance.entries.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { option ->
                        val active = option == selected
                        val shape = RoundedCornerShape(18.dp)
                        Surface(
                            shape = shape,
                            color = colors.surfaceContainerLow,
                            modifier = Modifier.weight(1f)
                                .border(if (active) 2.dp else 1.dp, if (active) colors.primary else colors.outlineVariant, shape)
                                .selectable(active, role = Role.RadioButton) {
                                    settings.appearance = option
                                    selected = option
                                    onAppearanceChange(option)
                                },
                        ) {
                            Column {
                                ThemePreview(option)
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(labels.themeName(option), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                                    MaterialSymbol(
                                        if (active) "check_circle" else "radio_button_unchecked",
                                        null,
                                        tint = if (active) colors.primary else colors.outline,
                                        size = 20.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (hasOverrides) {
            androidx.compose.material3.TextButton(onClick = {
                MapColor.entries.forEach { settings.setMapColor(it, null) }
                hasOverrides = false
            }) { Text(labels.resetMapColors) }
        }
        Surface(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            ListItem(
                colors = ListItemDefaults.colors(containerColor = colors.surfaceContainerLow),
                headlineContent = { Text(labels.mapStyle) },
                supportingContent = { Text(labels.mapStyleValue(style)) },
                leadingContent = { MaterialSymbol("map", null) },
                trailingContent = { MaterialSymbol("chevron_right", null) },
                modifier = Modifier.clickable { picking = true },
            )
        }
        if (style == MapStyle.Auto) {
            Text(
                labels.automaticStyleDescription,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }
    }
    if (picking) {
        RadioPickerDialog(
            title = labels.mapStyleDialogTitle,
            options = MapStyle.entries.map { RadioOption(it.name, labels.mapStyleValue(it)) },
            selectedKey = style.name,
            close = labels.close,
            onSelect = { key ->
                style = MapStyle.valueOf(key)
                settings.mapStyle = style
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
}

@Composable
private fun ThemePreview(appearance: Appearance) {
    val light = btcmapColorScheme(false)
    val dark = btcmapColorScheme(true)
    val schemes = when (appearance) {
        Appearance.System -> listOf(light, dark)
        Appearance.Light -> listOf(light)
        Appearance.Dark -> listOf(dark)
        Appearance.Bitcoin -> listOf(BitcoinScheme)
    }
    Canvas(Modifier.fillMaxWidth().height(104.dp)) {
        val w = size.width
        val h = size.height
        val radius = CornerRadius(8.dp.toPx())
        schemes.forEachIndexed { index, scheme ->
            clipRect(left = w * index / schemes.size, right = w * (index + 1) / schemes.size) {
                drawRect(scheme.surfaceContainerHigh)
                drawRoundRect(scheme.surface, Offset(w * .12f, h * .16f), Size(w * .76f, h), radius)
                drawCircle(scheme.primary, h * .09f, Offset(w * .24f, h * .39f))
                drawRoundRect(scheme.onSurface, Offset(w * .34f, h * .35f), Size(w * .34f, h * .08f), radius)
                drawRoundRect(scheme.outline, Offset(w * .20f, h * .58f), Size(w * .56f, h * .05f), radius)
                drawRoundRect(scheme.primary, Offset(w * .20f, h * .76f), Size(w * .32f, h * .14f), radius)
            }
        }
    }
}
