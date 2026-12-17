@file:OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)

package org.btcmap.ui

import kotlin.io.encoding.Base64
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@JsFun(
    """(sourceBase64, mime, left, top, width, height, outputSize, onDone) => {
        const img = new Image();
        img.onload = () => {
            try {
                const canvas = document.createElement('canvas');
                canvas.width = outputSize;
                canvas.height = outputSize;
                const context = canvas.getContext('2d');
                context.fillStyle = '#ffffff';
                context.fillRect(0, 0, outputSize, outputSize);
                context.drawImage(
                    img,
                    left * img.naturalWidth,
                    top * img.naturalHeight,
                    width * img.naturalWidth,
                    height * img.naturalHeight,
                    0,
                    0,
                    outputSize,
                    outputSize,
                );
                const dataUrl = canvas.toDataURL('image/jpeg', 0.9);
                onDone(dataUrl.substring(dataUrl.indexOf(',') + 1));
            } catch (e) {
                onDone(null);
            }
        };
        img.onerror = () => onDone(null);
        img.src = 'data:' + mime + ';base64,' + sourceBase64;
    }""",
)
private external fun jsCropAvatar(
    sourceBase64: String,
    mime: String,
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    outputSize: Int,
    onDone: (String?) -> Unit,
)

private fun avatarMimeType(source: ByteArray): String = when {
    source.size >= 8 &&
        source[0] == 0x89.toByte() &&
        source[1] == 0x50.toByte() &&
        source[2] == 0x4E.toByte() &&
        source[3] == 0x47.toByte() -> "image/png"

    source.size >= 12 &&
        source[0] == 0x52.toByte() &&
        source[1] == 0x49.toByte() &&
        source[2] == 0x46.toByte() &&
        source[3] == 0x46.toByte() &&
        source[8] == 0x57.toByte() &&
        source[9] == 0x45.toByte() &&
        source[10] == 0x42.toByte() &&
        source[11] == 0x50.toByte() -> "image/webp"

    else -> "image/jpeg"
}

actual suspend fun encodeCroppedAvatar(
    source: ByteArray,
    crop: AvatarCrop,
    outputSize: Int,
): ByteArray = suspendCancellableCoroutine { cont ->
    jsCropAvatar(
        sourceBase64 = Base64.encode(source),
        mime = avatarMimeType(source),
        left = crop.left,
        top = crop.top,
        width = crop.width,
        height = crop.height,
        outputSize = outputSize,
    ) { encoded ->
        val bytes = encoded?.let {
            try {
                Base64.decode(it)
            } catch (_: Throwable) {
                null
            }
        }
        if (!cont.isActive) return@jsCropAvatar
        if (bytes == null) {
            cont.resumeWithException(IllegalStateException("Could not crop image"))
        } else {
            cont.resume(bytes)
        }
    }
}
