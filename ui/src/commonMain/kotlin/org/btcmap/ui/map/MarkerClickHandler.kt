package org.btcmap.ui.map

import kotlinx.serialization.json.JsonObject
import org.maplibre.compose.interaction.ClickResult
import org.maplibre.compose.interaction.FeatureClickEvent
import org.maplibre.spatialk.geojson.Feature
import org.maplibre.spatialk.geojson.Geometry

/**
 * Called with the features of a marker layer that a tap hit. Since 0.22 the
 * layer click handler receives a `FeatureClickEvent`; the handler here uses
 * the layer's hit features.
 */
typealias MarkerClickHandler = FeatureClickEvent.(List<Feature<Geometry, JsonObject?>>) -> ClickResult
