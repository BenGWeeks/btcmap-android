package org.btcmap.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.btcmap.settings.Appearance
import org.btcmap.settings.MapColor
import org.btcmap.settings.setMapColor
import org.btcmap.settings.MapStyle
import org.btcmap.settings.Settings
import org.btcmap.settings.appearance
import org.btcmap.settings.mapStyle
import org.btcmap.ui.resources.Res
import org.btcmap.ui.resources.map_bright
import org.btcmap.ui.resources.map_dark
import org.btcmap.ui.resources.map_dark_matter
import org.btcmap.ui.resources.map_liberty
import org.btcmap.ui.resources.map_positron
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

@Composable
fun AppearancePage(
    settings: Settings,
    labels: SettingsPageLabels,
    bundledStyles: Boolean = true,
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
        PreviewGrid(Appearance.entries, selected, labels.themeName, onSelect = { option ->
            settings.appearance = option
            selected = option
            onAppearanceChange(option)
        }) { ThemePreview(it) }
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
                supportingContent = { Text(labels.mapStyleValue(style.previewStyle(bundledStyles))) },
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
        val dismiss = { picking = false }
        Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(
                modifier = Modifier.padding(16.dp).widthIn(max = 520.dp).fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = colors.surfaceContainer,
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                        Text(labels.mapStyleDialogTitle, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        IconButton(onClick = dismiss) { MaterialSymbol("close", labels.close) }
                    }
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        PreviewGrid(
                            options = MapStyle.entries.map { it.previewStyle(bundledStyles) }.distinct(),
                            selected = style.previewStyle(bundledStyles),
                            label = { it.previewLabel(labels) },
                            onSelect = {
                                style = it
                                settings.mapStyle = it
                                dismiss()
                            },
                        ) { option ->
                            Row(Modifier.fillMaxWidth().aspectRatio(456f / 264f)) {
                                option.previews(bundledStyles).forEach { image ->
                                    Image(
                                        painterResource(image),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.weight(1f).fillMaxHeight(),
                                    )
                                }
                            }
                        }
                        MapCredits()
                    }
                }
            }
        }
    }
}

// A stored Dark Matter preference on a hosted map resolves to the same style
// as Dark. Show the effective choice without overwriting the user's setting.
internal fun MapStyle.previewStyle(bundledStyles: Boolean): MapStyle =
    if (!bundledStyles && this == MapStyle.DarkMatter) MapStyle.Dark else this

// Only Automatic is translated. The rest are the names of OpenFreeMap styles.
internal fun MapStyle.previewLabel(labels: SettingsPageLabels): String = when (this) {
    MapStyle.Auto -> labels.mapStyleValue(this)
    MapStyle.DarkMatter -> "Dark Matter"
    MapStyle.Bright -> "Bright"
    MapStyle.Dark -> "Dark"
    MapStyle.Positron -> "Positron"
    MapStyle.Liberty -> "Liberty"
}

// Static Cambridge snapshots keep the picker usable offline without opening six maps.
// Web and iOS resolve both dark options to the same hosted Dark style.
internal fun MapStyle.previews(bundledStyles: Boolean): List<DrawableResource> {
    val darkMatter = if (bundledStyles) Res.drawable.map_dark_matter else Res.drawable.map_dark
    return when (this) {
        MapStyle.Auto -> listOf(Res.drawable.map_liberty, darkMatter)
        MapStyle.Liberty -> listOf(Res.drawable.map_liberty)
        MapStyle.Positron -> listOf(Res.drawable.map_positron)
        MapStyle.Bright -> listOf(Res.drawable.map_bright)
        MapStyle.Dark -> listOf(Res.drawable.map_dark)
        MapStyle.DarkMatter -> listOf(darkMatter)
    }
}

@Composable
private fun MapCredits() {
    Text(
        buildAnnotatedString {
            withLink(LinkAnnotation.Url("https://openfreemap.org/")) { append("OpenFreeMap") }
            append("  © ")
            withLink(LinkAnnotation.Url("https://openmaptiles.org/")) { append("OpenMapTiles") }
            append("  © ")
            withLink(LinkAnnotation.Url("https://www.openstreetmap.org/copyright")) { append("OpenStreetMap") }
        },
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp),
    )
}

@Composable
private fun <T> PreviewGrid(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    preview: @Composable (T) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        options.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { option ->
                    val active = option == selected
                    Surface(
                        shape = shape,
                        color = colors.surfaceContainerLow,
                        modifier = Modifier.weight(1f)
                            .border(if (active) 2.dp else 1.dp, if (active) colors.primary else colors.outlineVariant, shape)
                            .selectable(active, role = Role.RadioButton) { onSelect(option) },
                    ) {
                        Column {
                            preview(option)
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(label(option), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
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
                if (pair.size == 1) androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            }
        }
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
