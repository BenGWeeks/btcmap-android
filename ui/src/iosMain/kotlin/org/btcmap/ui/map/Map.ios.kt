package org.btcmap.ui.map

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import org.maplibre.compose.location.LocationProvider
import org.maplibre.compose.location.LocationRequest
import org.maplibre.compose.location.rememberDefaultLocationProvider
import org.maplibre.compose.map.MapUiOptions

internal actual fun platformMapUiOptions(): MapUiOptions = MapUiOptions.Standard
internal actual val mapSearchBarMargin = 16.dp

@Composable
internal actual fun rememberLocationProvider(): LocationProvider = rememberDefaultLocationProvider()

internal actual fun platformLocationRequest(): LocationRequest = LocationRequest.Standard

// As on the web, fall back to the original name when jpinyin isn't available.
internal actual fun hanPinyin(text: String): List<String?> = List(text.length) { null }
