package org.btcmap.ui

import androidx.compose.ui.geometry.Offset
import kotlin.math.max

/** The maximum avatar zoom, as a multiple of the image filling the crop square. */
internal const val MAX_AVATAR_ZOOM = 5f

/** The edge length of the square avatar image uploaded after cropping. */
internal const val AVATAR_UPLOAD_SIZE = 512

/**
 * A crop rectangle in source-image coordinates, with every field expressed as a
 * fraction (0..1) of the image's width or height.
 */
data class AvatarCrop(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
)

/** The scale at which the source image just covers a [cropSize]-sided square. */
internal fun avatarBaseScale(
    imageWidth: Int,
    imageHeight: Int,
    cropSize: Float,
): Float = max(cropSize / imageWidth, cropSize / imageHeight)

/**
 * Keeps the image covering the square crop window: [offset] is the image
 * centre's displacement from the crop window centre, in pixels.
 */
internal fun clampAvatarOffset(
    offset: Offset,
    zoom: Float,
    imageWidth: Int,
    imageHeight: Int,
    cropSize: Float,
): Offset {
    val scale = avatarBaseScale(imageWidth, imageHeight, cropSize) * zoom
    val maxX = ((imageWidth * scale - cropSize) / 2f).coerceAtLeast(0f)
    val maxY = ((imageHeight * scale - cropSize) / 2f).coerceAtLeast(0f)
    return Offset(
        x = offset.x.coerceIn(-maxX, maxX),
        y = offset.y.coerceIn(-maxY, maxY),
    )
}

/** The part of the source image remaining inside the crop window. */
internal fun avatarCropRect(
    imageWidth: Int,
    imageHeight: Int,
    cropSize: Float,
    zoom: Float,
    offset: Offset,
): AvatarCrop {
    val scale = avatarBaseScale(imageWidth, imageHeight, cropSize) * zoom
    val sourceWidth = cropSize / scale
    val sourceHeight = cropSize / scale
    val left = imageWidth / 2f + (-cropSize / 2f - offset.x) / scale
    val top = imageHeight / 2f + (-cropSize / 2f - offset.y) / scale

    val leftFraction = (left / imageWidth).coerceIn(0f, 1f)
    val topFraction = (top / imageHeight).coerceIn(0f, 1f)
    return AvatarCrop(
        left = leftFraction,
        top = topFraction,
        width = (sourceWidth / imageWidth).coerceIn(0f, 1f - leftFraction),
        height = (sourceHeight / imageHeight).coerceIn(0f, 1f - topFraction),
    )
}

/**
 * Crops [source] to [crop], scales it to [outputSize] square pixels and encodes
 * it as an uploadable JPEG.
 */
expect suspend fun encodeCroppedAvatar(
    source: ByteArray,
    crop: AvatarCrop,
    outputSize: Int = AVATAR_UPLOAD_SIZE,
): ByteArray
