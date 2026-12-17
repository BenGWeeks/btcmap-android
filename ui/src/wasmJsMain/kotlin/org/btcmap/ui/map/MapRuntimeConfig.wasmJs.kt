package org.btcmap.ui.map

import org.maplibre.compose.location.LocationPuckPlugin
import org.maplibre.compose.map.DefaultMapRuntime

/** Configures the browser's default map runtime before the first map is created. */
fun configureWebMapRuntime() {
    DefaultMapRuntime.configure {
        plugins = listOf(LocationPuckPlugin)
    }
}
