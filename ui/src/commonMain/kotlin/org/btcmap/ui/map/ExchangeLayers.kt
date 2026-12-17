package org.btcmap.ui.map

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.btcmap.map.EXCHANGE_MARKER_ICON_PREFIX
import org.btcmap.map.ICON_OFFSET_Y
import org.btcmap.map.MAP_OBJECT_KIND_EXCHANGE
import org.maplibre.compose.expression.dsl.all
import org.maplibre.compose.expression.dsl.branch
import org.maplibre.compose.expression.dsl.case
import org.maplibre.compose.expression.dsl.const
import org.maplibre.compose.expression.dsl.convertToBoolean
import org.maplibre.compose.expression.dsl.convertToNumber
import org.maplibre.compose.expression.dsl.convertToString
import org.maplibre.compose.expression.dsl.eq
import org.maplibre.compose.expression.dsl.feature
import org.maplibre.compose.expression.dsl.gt
import org.maplibre.compose.expression.dsl.gte
import org.maplibre.compose.expression.dsl.image
import org.maplibre.compose.expression.dsl.neq
import org.maplibre.compose.expression.dsl.plus
import org.maplibre.compose.expression.value.SymbolAnchor
import org.maplibre.compose.expression.value.TranslateAnchor
import org.maplibre.compose.layer.CircleLayer
import org.maplibre.compose.layer.LayerDefaults
import org.maplibre.compose.layer.SymbolLayer
import org.maplibre.compose.source.GeoJsonData
import org.maplibre.compose.source.GeoJsonSource
import org.maplibre.compose.source.rememberGeoJsonSource

const val EXCHANGE_CLUSTER_BACKGROUND_LAYER_ID = "exchange_cluster_background"
const val EXCHANGE_CLUSTER_TEXT_LAYER_ID = "exchange_cluster_text"
const val EXCHANGE_MARKER_LAYER_ID = "exchange_marker"
const val EXCHANGE_MARKER_ICON_LAYER_ID = "exchange_marker_icon"
const val EXCHANGE_COMMENT_COUNT_BACKGROUND_LAYER_ID = "exchange_comment_count_background"
const val EXCHANGE_COMMENT_COUNT_TEXT_LAYER_ID = "exchange_comment_count_text"

/**
 * The exchange layer pipeline, ported from
 * `org.btcmap.map.layer.createExchangeLayers`. Its markers share the plain pin
 * and draw the service glyph from the name
 * `org.btcmap.map.exchangeMarkerIconImageName` builds.
 */
@Composable
fun ExchangeLayers(
    geoJson: String,
    clusterBackgroundColor: Color,
    clusterTextColor: Color,
    badgeBackgroundColor: Color,
    badgeTextColor: Color,
    usingOpenFreeMap: Boolean,
    showMarkers: Boolean,
    onMarkerClick: MarkerClickHandler,
) {
    val source = rememberGeoJsonSource(data = GeoJsonData.JsonString(geoJson)) {
        cluster = true
        clusterMaxZoom = 14
        clusterRadius = 50
    }

    CircleLayer(
        id = EXCHANGE_CLUSTER_BACKGROUND_LAYER_ID,
        source = source,
    ) {
        filter = feature.has("point_count")
        color = const(clusterBackgroundColor)
        radius = const(23.dp)
    }

    SymbolLayer(
        id = EXCHANGE_CLUSTER_TEXT_LAYER_ID,
        source = source,
    ) {
        textField = feature["point_count"].convertToString().cast()
        textSize = const(18.sp)
        textColor = const(clusterTextColor)
        textFont = if (usingOpenFreeMap) {
            const(listOf("Noto Sans Bold"))
        } else {
            LayerDefaults.FontNames
        }
        textAllowOverlap = const(true)
        textIgnorePlacement = const(true)
    }

    if (showMarkers) {
        ExchangeMarkerLayers(
            source = source,
            badgeBackgroundColor = badgeBackgroundColor,
            badgeTextColor = badgeTextColor,
            onMarkerClick = onMarkerClick,
        )
    }
}

/**
 * The exchange markers alone, drawn from a source that may also carry other map
 * object kinds. The `kind` filter keeps a shared clustered source from drawing
 * another kind's features with the exchange pin, glyph or comment badge.
 */
@Composable
internal fun ExchangeMarkerLayers(
    source: GeoJsonSource,
    badgeBackgroundColor: Color,
    badgeTextColor: Color,
    onMarkerClick: MarkerClickHandler,
) {
    val isNotCluster = feature["cluster"].neq(const(true))
    val isExchange =
        feature["kind"].convertToString().eq(const(MAP_OBJECT_KIND_EXCHANGE))

    SymbolLayer(
        id = EXCHANGE_MARKER_LAYER_ID,
        source = source,
    ) {
        filter = all(isNotCluster, isExchange)
        iconImage = image(MARKER_PIN_IMAGE_ID)
        iconAnchor = const(SymbolAnchor.Bottom)
        iconAllowOverlap = const(true)
        iconIgnorePlacement = const(true)
        interactions {
            onClick { event -> event.onMarkerClick(event.hits.map { it.feature }) }
        }
    }

    SymbolLayer(
        id = EXCHANGE_MARKER_ICON_LAYER_ID,
        source = source,
    ) {
        filter = all(isNotCluster, isExchange)
        iconImage = image(const(EXCHANGE_MARKER_ICON_PREFIX) + feature["iconId"].convertToString())
        iconAnchor = const(SymbolAnchor.Center)
        iconOffset = const(DpOffset(0.dp, ICON_OFFSET_Y.dp))
        iconOpacity = case(
            branch(
                test = feature["outdated"].convertToBoolean(),
                output = const(OUTDATED_ICON_ALPHA),
            ),
            fallback = const(1f),
        )
        iconAllowOverlap = const(true)
        iconIgnorePlacement = const(true)
    }

    val hasComments = feature["comments"].convertToNumber().gt(const(0f))

    CircleLayer(
        id = EXCHANGE_COMMENT_COUNT_BACKGROUND_LAYER_ID,
        source = source,
    ) {
        filter = all(isNotCluster, isExchange, hasComments)
        color = const(badgeBackgroundColor)
        radius = const(9.dp)
        opacity = const(1f)
        translate = const(DpOffset(13.dp, -43.dp))
        translateAnchor = const(TranslateAnchor.Viewport)
    }

    SymbolLayer(
        id = EXCHANGE_COMMENT_COUNT_TEXT_LAYER_ID,
        source = source,
    ) {
        filter = all(isNotCluster, isExchange, hasComments)
        textField = case(
            branch(
                test = feature["comments"].convertToNumber().gte(const(10f)),
                output = const("9+"),
            ),
            fallback = feature["comments"].convertToString(),
        ).cast()
        textSize = const(11.sp)
        textColor = const(badgeTextColor)
        textTranslate = const(DpOffset(13.dp, -43.dp))
        textTranslateAnchor = const(TranslateAnchor.Viewport)
        textAllowOverlap = const(true)
    }
}
