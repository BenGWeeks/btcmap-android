package org.btcmap.ui.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.btcmap.db.table.event.TYPE_CONFERENCE
import org.btcmap.db.table.event.TYPE_MEETUP
import org.btcmap.map.EXCHANGE_MARKER_ICON_PREFIX
import org.btcmap.map.MAX_COMMENT_BADGE
import org.btcmap.map.MERCHANT_MARKER_IMAGE_PREFIX
import org.maplibre.compose.map.MapState
import org.maplibre.compose.style.MissingImageRequest
import org.maplibre.compose.style.MissingImageResolver
import org.maplibre.compose.style.ResolvedStyleImage

/**
 * Supplies the marker images the style asks for.
 *
 * Declaring a symbol layer with an image that does not exist yet makes the
 * renderer draw nothing for it until the layer is declared again, which is why
 * the screen used to drop and re-add every marker layer whenever a new icon
 * arrived. The style's own missing-image resolver avoids that: MapLibre asks
 * for an id the first time a layer needs it, and the image is registered then
 * and there.
 *
 * The id carries everything the bitmap needs, so no feature lookup is involved:
 * the pin, note pins, exchange/event glyphs and the merchant variants (icon,
 * outdated/boosted, comment badge) are all decoded from the name.
 */
@Composable
internal fun rememberMarkerImages(state: MapState, factory: MarkerBitmapFactory) {
    val images = remember(factory) { mutableMapOf<String, ResolvedStyleImage>() }

    DisposableEffect(state, factory, images) {
        val previous = state.missingImageResolver
        val resolver = MarkerImageResolver(factory, images)
        state.missingImageResolver = resolver

        onDispose {
            if (state.missingImageResolver === resolver) state.missingImageResolver = previous

            // A new factory means a new palette or density: drop what the old
            // one registered so the style asks again and the markers repaint.
            // The style may already be closed when this runs, hence runCatching.
            images.keys.toList().forEach { id ->
                runCatching { state.style.images.remove(id) }
            }
            images.clear()
        }
    }
}

private class MarkerImageResolver(
    private val factory: MarkerBitmapFactory,
    private val images: MutableMap<String, ResolvedStyleImage>,
) : MissingImageResolver {

    override suspend fun resolve(request: MissingImageRequest): ResolvedStyleImage? {
        images[request.id]?.let { return it }

        // Building a bitmap parses the pin outline, measures the glyph and
        // rasterizes it, and 0.22 copies those pixels into a prepared image on
        // the calling thread, so both run off the UI thread.
        val resolved = withContext(Dispatchers.Default) {
            bitmapFor(request.id)?.let(ResolvedStyleImage::fromBitmap)
        } ?: return null
        return resolved.also { images[request.id] = it }
    }

    private fun bitmapFor(id: String): ImageBitmap? = when {
        id == MARKER_PIN_IMAGE_ID -> factory.pin()
        id == CLUSTER_BUBBLE_IMAGE_ID -> factory.clusterBubble()
        id == EVENT_PIN_IMAGE_ID -> factory.eventPin()
        id == EVENT_MEETUP_PIN_IMAGE_ID -> factory.eventPin(TYPE_MEETUP)
        id == EVENT_CONFERENCE_PIN_IMAGE_ID -> factory.eventPin(TYPE_CONFERENCE)
        id.startsWith(NOTE_MARKER_IMAGE_PREFIX) ->
            factory.notePin(id.removePrefix(NOTE_MARKER_IMAGE_PREFIX))
        id.startsWith(EXCHANGE_MARKER_ICON_PREFIX) ->
            factory.markerIcon(id.removePrefix(EXCHANGE_MARKER_ICON_PREFIX))
        id.startsWith(MERCHANT_MARKER_IMAGE_PREFIX) -> {
            val marker = parseMerchantMarkerName(id) ?: return null
            factory.marker(
                icon = marker.icon,
                outdated = marker.outdated,
                boosted = marker.boosted,
                comments = marker.comments,
            )
        }
        else -> null
    }
}

/** The parts of a merchant marker image name. */
private data class MerchantMarkerName(
    val icon: String,
    val outdated: Boolean,
    val boosted: Boolean,
    val comments: Long?,
)

/**
 * Decodes `merchant-marker-<icon>[-outdated|-boosted][-bN|-b9p]`, the name
 * [merchantMarkerImageName] builds.
 */
private fun parseMerchantMarkerName(id: String): MerchantMarkerName? {
    var rest = id.removePrefix(MERCHANT_MARKER_IMAGE_PREFIX)

    var comments: Long? = null
    if (rest.endsWith("-b9p")) {
        comments = MAX_COMMENT_BADGE + 1
        rest = rest.removeSuffix("-b9p")
    } else {
        val badge = BADGE_SUFFIX.find(rest)
        if (badge != null) {
            comments = badge.groupValues[1].toLongOrNull()
            rest = rest.removeRange(badge.range)
        }
    }

    var outdated = false
    var boosted = false
    when {
        rest.endsWith("-outdated") -> {
            outdated = true
            rest = rest.removeSuffix("-outdated")
        }
        rest.endsWith("-boosted") -> {
            boosted = true
            rest = rest.removeSuffix("-boosted")
        }
    }

    if (rest.isEmpty()) return null
    return MerchantMarkerName(icon = rest, outdated = outdated, boosted = boosted, comments = comments)
}

private val BADGE_SUFFIX = Regex("-b(\\d)$")
