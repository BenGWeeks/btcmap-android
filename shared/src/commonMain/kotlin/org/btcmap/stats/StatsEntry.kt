package org.btcmap.stats

/**
 * A label and its value inside a [StatsSection] card.
 *
 * [icon] is an optional Material Symbols ligature drawn before the label, for a
 * row that benefits from its own glyph (for example a per-platform breakdown).
 *
 * [details] are extra label/value rows hidden behind the row: when non-empty the
 * row becomes tappable and reveals them beneath itself, drawn like any other
 * row, for a compact summary that still has the full breakdown one tap away.
 *
 * [onClick] makes the row tappable and draws a trailing external-link glyph, for
 * a leaf row that opens something outside the app. A row with [details] spends
 * its tap on expanding, so [onClick] is ignored there; the details themselves
 * may carry their own [onClick].
 *
 * [isError] draws the value in the theme's error colour, for a reading that has
 * crossed a threshold and needs attention.
 */
data class StatsEntry(
    val label: String,
    val value: String,
    val icon: String? = null,
    val details: List<StatsEntry> = emptyList(),
    val onClick: (() -> Unit)? = null,
    val isError: Boolean = false,
)
