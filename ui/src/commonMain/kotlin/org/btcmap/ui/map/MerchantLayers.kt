package org.btcmap.ui.map

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.btcmap.map.MAX_COMMENT_BADGE
import org.btcmap.map.MAP_OBJECT_KIND_MERCHANT
import org.maplibre.compose.expression.Expression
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
import org.maplibre.compose.expression.value.StringValue
import org.maplibre.compose.expression.value.SymbolAnchor
import org.maplibre.compose.layer.CircleLayer
import org.maplibre.compose.layer.LayerDefaults
import org.maplibre.compose.layer.SymbolLayer
import org.maplibre.compose.source.GeoJsonData
import org.maplibre.compose.source.GeoJsonSource
import org.maplibre.compose.source.rememberGeoJsonSource

const val MERCHANT_CLUSTER_BACKGROUND_LAYER_ID = "merchant_cluster_background"
const val MERCHANT_CLUSTER_COUNT_LAYER_ID = "merchant_cluster_count"
const val MERCHANT_MARKER_LAYER_ID = "merchant_marker"

/**
 * The merchant layer pipeline, ported from the Android SDK builder in
 * `org.btcmap.map.layer.createMerchantLayers` to the MapLibre Compose style DSL.
 *
 * The marker image names it builds match `org.btcmap.map.merchantMarkerImageName`
 * so [MarkerBitmapFactory] can register the matching bitmap (see `MapScreen`).
 */
@Composable
fun MerchantLayers(
    geoJson: String,
    clusterBackgroundColor: Color,
    clusterTextColor: Color,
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
        id = MERCHANT_CLUSTER_BACKGROUND_LAYER_ID,
        source = source,
    ) {
        filter = feature.has("point_count")
        color = const(clusterBackgroundColor)
        radius = const(23.dp)
    }

    SymbolLayer(
        id = MERCHANT_CLUSTER_COUNT_LAYER_ID,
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
        MerchantMarkerLayers(source = source, onMarkerClick = onMarkerClick)
    }
}

/**
 * The merchant markers alone, drawn from a source that may also carry other map
 * object kinds. The `kind` filter keeps a shared clustered source from drawing
 * another kind's features with the merchant image.
 */
@Composable
internal fun MerchantMarkerLayers(
    source: GeoJsonSource,
    onMarkerClick: MarkerClickHandler,
) {
    SymbolLayer(
        id = MERCHANT_MARKER_LAYER_ID,
        source = source,
    ) {
        filter = all(
            feature["cluster"].neq(const(true)),
            feature["kind"].convertToString().eq(const(MAP_OBJECT_KIND_MERCHANT)),
        )
        sortKey = feature["sortKey"].convertToNumber().cast()
        iconImage = image(markerImageName())
        iconAnchor = const(SymbolAnchor.Bottom)
        iconAllowOverlap = const(true)
        iconIgnorePlacement = const(true)
        iconOpacity = case(
            branch(
                test = feature["outdated"].convertToBoolean(),
                output = const(0.85f),
            ),
            fallback = const(1f),
        )
        interactions {
            onClick { event -> event.onMarkerClick(event.hits.map { it.feature }) }
        }
    }
}

/**
 * The merchant marker image name: `merchant-marker-<icon>[-outdated][-boosted][-bN|-b9p]`,
 * the same shape `org.btcmap.map.merchantMarkerImageName` produces.
 */
private fun markerImageName(): Expression<StringValue> {
    val comments = feature["comments"].convertToNumber()

    val variant = case(
        branch(test = feature["outdated"].convertToBoolean(), output = const("-outdated")),
        fallback = const(""),
    ) + case(
        branch(test = feature["boosted"].convertToBoolean(), output = const("-boosted")),
        fallback = const(""),
    )

    val badge = case(
        branch(
            test = comments.gt(const(0f)),
            output = const("-b") + case(
                branch(
                    test = comments.gte(const((MAX_COMMENT_BADGE.toInt() + 1).toFloat())),
                    output = const("9p"),
                ),
                fallback = feature["comments"].convertToString(),
            ),
        ),
        fallback = const(""),
    )

    return const("merchant-marker-") + feature["iconId"].convertToString() + variant + badge
}
