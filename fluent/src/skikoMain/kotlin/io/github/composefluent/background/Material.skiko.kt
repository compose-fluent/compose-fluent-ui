package io.github.composefluent.background

import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.asComposeShader
import org.jetbrains.skia.ColorFilter
import org.jetbrains.skia.ColorMatrix
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.impl.use

internal actual fun supportMaterial(): Boolean = true

internal actual fun createNoiseShader(bytes: ByteArray, opacity: Float): Shader {
    val matrix = ColorMatrix(
        1f, 0f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f, 0f,
        0f, 0f, 1f, 0f, 0f,
        0f, 0f, 0f, opacity, 0f
    )
    return Image.makeFromEncoded(bytes).use { image ->
        image.makeShader(FilterTileMode.REPEAT, FilterTileMode.REPEAT).use { tile ->
            ColorFilter.makeMatrix(matrix).use { tile.makeWithColorFilter(it).asComposeShader() }
        }
    }
}
