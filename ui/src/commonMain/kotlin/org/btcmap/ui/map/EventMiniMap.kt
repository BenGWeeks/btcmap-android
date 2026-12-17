package org.btcmap.ui.map

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.btcmap.db.table.event.DEFAULT_TYPE

/**
 * A quiet, non-interactive map thumbnail centred on the event, with the pin for
 * its category over it. See [MiniMap] for what it drops and why.
 */
@Composable
fun EventMiniMap(
    lat: Double,
    lon: Double,
    styleUrl: String,
    styleJson: String?,
    palette: MarkerPalette,
    modifier: Modifier = Modifier,
    eventType: String = DEFAULT_TYPE,
) {
    MiniMap(
        lat = lat,
        lon = lon,
        styleUrl = styleUrl,
        styleJson = styleJson,
        palette = palette,
        pin = { it.eventPin(eventType) },
        modifier = modifier,
    )
}
