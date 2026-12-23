package io.github.composefluent.background

import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

internal actual fun decodeNoiseImage(bytes: ByteArray): ImageBitmap =
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size).asImageBitmap()

internal actual fun supportMaterial(): Boolean {
    return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
}
