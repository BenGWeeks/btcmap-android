package org.btcmap.ui

import androidx.compose.runtime.Composable

/**
 * Use light status icons when [light] is true. The status bar can overlay a map
 * with its own style. Navigation icons always sit over the app theme.
 *
 * A no-op on platforms without system bars.
 */
@Composable
expect fun PlatformSystemBarIcons(light: Boolean)
