package org.btcmap.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The intermediate avatar-cropping step: the chosen photo fills the preview,
 * with a semi-transparent mask around a circular crop window matching the
 * avatar. Drag to move, pinch or scroll (or use the slider) to zoom, and save
 * the framed result.
 */
@Composable
fun AvatarCropScreen(
    photo: ByteArray,
    labels: ProfileFormLabels,
    onCancel: () -> Unit,
    onConfirm: suspend (AvatarCrop) -> Unit,
) {
    val image = remember(photo) {
        runCatching { decodeImageBitmap(photo) }.getOrNull()
    }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    ContentColumn(
        maxWidth = CONTENT_MAX_WIDTH,
        scroll = true,
        margin = true,
        modifier = Modifier.padding(vertical = 16.dp),
    ) {
        Text(text = labels.cropPhotoTitle, style = MaterialTheme.typography.titleLarge)
        Text(
            text = labels.cropPhotoHint,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )

        if (image == null) {
            Text(
                text = labels.cropPhotoFailed,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 16.dp),
            )
            TextButton(
                onClick = onCancel,
                modifier = Modifier.padding(top = 8.dp),
            ) {
                Text(labels.cancel)
            }
            return@ContentColumn
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            val outerSize = minOf(maxWidth, 340.dp)
            val cropSize = outerSize * 0.8f
            val density = LocalDensity.current
            val outerPx = with(density) { outerSize.toPx() }
            val cropPx = with(density) { cropSize.toPx() }

            var zoom by remember(photo) { mutableFloatStateOf(1f) }
            var offset by remember(photo) { mutableStateOf(Offset.Zero) }

            fun changeZoom(newZoom: Float, centroid: Offset = Offset(outerPx / 2f, outerPx / 2f)) {
                val clamped = newZoom.coerceIn(1f, MAX_AVATAR_ZOOM)
                val ratio = clamped / zoom
                val fromCenter = centroid - Offset(outerPx / 2f, outerPx / 2f)
                val transformed = offset * ratio + fromCenter * (1f - ratio)
                offset = clampAvatarOffset(
                    offset = transformed,
                    zoom = clamped,
                    imageWidth = image.width,
                    imageHeight = image.height,
                    cropSize = cropPx,
                )
                zoom = clamped
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .size(outerSize)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .pointerInput(image, cropPx, outerPx) {
                            detectTransformGestures { centroid, pan, zoomChange, _ ->
                                val oldZoom = zoom
                                val newZoom = (oldZoom * zoomChange)
                                    .coerceIn(1f, MAX_AVATAR_ZOOM)
                                val ratio = newZoom / oldZoom
                                val fromCenter = centroid - Offset(outerPx / 2f, outerPx / 2f)
                                val transformed =
                                    offset * ratio + fromCenter * (1f - ratio) + pan
                                offset = clampAvatarOffset(
                                    offset = transformed,
                                    zoom = newZoom,
                                    imageWidth = image.width,
                                    imageHeight = image.height,
                                    cropSize = cropPx,
                                )
                                zoom = newZoom
                            }
                        }
                        .pointerInput(image, cropPx, outerPx) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (event.type != PointerEventType.Scroll) continue
                                    val change = event.changes.firstOrNull() ?: continue
                                    val delta = change.scrollDelta.y
                                    if (delta != 0f) {
                                        val oldZoom = zoom
                                        val newZoom = (
                                            oldZoom * if (delta < 0f) 1.1f else 1f / 1.1f
                                            ).coerceIn(1f, MAX_AVATAR_ZOOM)
                                        if (newZoom != oldZoom) {
                                            val ratio = newZoom / oldZoom
                                            val fromCenter = change.position -
                                                Offset(outerPx / 2f, outerPx / 2f)
                                            val transformed =
                                                offset * ratio + fromCenter * (1f - ratio)
                                            offset = clampAvatarOffset(
                                                offset = transformed,
                                                zoom = newZoom,
                                                imageWidth = image.width,
                                                imageHeight = image.height,
                                                cropSize = cropPx,
                                            )
                                            zoom = newZoom
                                        }
                                        change.consume()
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
                    val borderColor = MaterialTheme.colorScheme.primary
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val scale = avatarBaseScale(
                            imageWidth = image.width,
                            imageHeight = image.height,
                            cropSize = cropPx,
                        ) * zoom
                        val drawWidth = image.width * scale
                        val drawHeight = image.height * scale
                        val topLeft = Offset(
                            x = center.x - drawWidth / 2f + offset.x,
                            y = center.y - drawHeight / 2f + offset.y,
                        )

                        fun drawPhoto() {
                            drawImage(
                                image = image,
                                dstOffset = IntOffset(
                                    x = topLeft.x.roundToInt(),
                                    y = topLeft.y.roundToInt(),
                                ),
                                dstSize = IntSize(
                                    width = drawWidth.roundToInt().coerceAtLeast(1),
                                    height = drawHeight.roundToInt().coerceAtLeast(1),
                                ),
                                filterQuality = FilterQuality.Medium,
                            )
                        }

                        drawPhoto()
                        drawRect(Color.Black.copy(alpha = 0.55f))

                        val cropHalf = cropPx / 2f
                        val cropRect = Rect(
                            left = center.x - cropHalf,
                            top = center.y - cropHalf,
                            right = center.x + cropHalf,
                            bottom = center.y + cropHalf,
                        )
                        val cropPath = Path().apply {
                            addOval(cropRect)
                        }
                        clipPath(cropPath) {
                            drawRect(surfaceVariant)
                            drawPhoto()
                        }
                        drawPath(
                            path = cropPath,
                            color = borderColor,
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                ) {
                    IconButton(
                        enabled = !busy && zoom > 1f,
                        onClick = { changeZoom(zoom / 1.2f) },
                    ) {
                        MaterialSymbol(
                            glyph = "zoom_out",
                            contentDescription = labels.zoomOut,
                        )
                    }
                    Slider(
                        value = zoom,
                        enabled = !busy,
                        onValueChange = { changeZoom(it) },
                        valueRange = 1f..MAX_AVATAR_ZOOM,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        enabled = !busy && zoom < MAX_AVATAR_ZOOM,
                        onClick = { changeZoom(zoom * 1.2f) },
                    ) {
                        MaterialSymbol(
                            glyph = "zoom_in",
                            contentDescription = labels.zoomIn,
                        )
                    }
                }

                error?.let {
                    SelectionContainer(
                        modifier = Modifier.padding(top = 8.dp),
                    ) {
                        Text(
                            text = it,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 12.dp),
                ) {
                    Button(
                        enabled = !busy,
                        onClick = {
                            busy = true
                            error = null
                            scope.launch {
                                try {
                                    val crop = avatarCropRect(
                                        imageWidth = image.width,
                                        imageHeight = image.height,
                                        cropSize = cropPx,
                                        zoom = zoom,
                                        offset = offset,
                                    )
                                    onConfirm(crop)
                                } catch (t: Throwable) {
                                    error = t.message ?: t.toString()
                                } finally {
                                    busy = false
                                }
                            }
                        },
                    ) {
                        if (busy) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp),
                            )
                        } else {
                            Text(labels.save)
                        }
                    }
                    TextButton(
                        onClick = onCancel,
                        enabled = !busy,
                    ) {
                        Text(labels.cancel)
                    }
                }
            }
        }
    }
}
