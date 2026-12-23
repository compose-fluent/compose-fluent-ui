package io.github.composefluent.background

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image
import org.jetbrains.skia.impl.use

internal actual fun supportMaterial(): Boolean = true

internal actual fun decodeNoiseImage(bytes: ByteArray): ImageBitmap =
    Image.makeFromEncoded(bytes).use { it.toComposeImageBitmap() }
