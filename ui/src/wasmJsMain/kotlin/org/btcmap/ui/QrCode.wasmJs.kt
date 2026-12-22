package org.btcmap.ui

import androidx.compose.ui.graphics.ImageBitmap

actual fun qrBitmap(text: String, size: Int): ImageBitmap = drawQrBitmap(text, size)
