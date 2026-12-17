package org.btcmap.ui.map

import androidx.compose.ui.unit.dp
import org.maplibre.compose.map.AndroidRenderMode
import org.maplibre.compose.map.MapUiOptions

internal actual fun platformMapUiOptions(): MapUiOptions =
    MapUiOptions { renderMode = AndroidRenderMode.Texture }

internal actual val mapSearchBarMargin = 16.dp
