package org.btcmap.ui.map

/**
 * The map search field's action: open the settings. A host offers it or not; a
 * null callback's icon is not shown.
 */
data class SearchActions(
    val onSettings: (() -> Unit)? = null,
)

/** The labels of the add-location chooser the map's add FAB and right-click menu open. */
data class AddLocationLabels(
    val addPlace: String,
    val addEvent: String,
    val addNote: String,
)
