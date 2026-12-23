package io.github.composefluent.background

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeShader
import dev.chrisbanes.haze.blur.HazeColorEffect
import org.jetbrains.skia.ColorFilter
import org.jetbrains.skia.ColorMatrix
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Surface
import org.jetbrains.skia.impl.use
import kotlin.concurrent.Volatile
import kotlin.math.ceil
import org.jetbrains.skia.Shader as SkiaShader

internal actual fun supportMaterial(): Boolean = true

internal actual fun acrylicNoise(): HazeColorEffect? = noiseEffect

// Haze 2.0.1 blends Skia fractal noise before the tint and luminosity passes.
// Only the noise is independent of the source, theme and animated clip.
private val noiseEffect = HazeColorEffect.tint(AcrylicNoise, BlendMode.Softlight)

private object AcrylicNoise : ShaderBrush() {
    private val noise by lazy { SkiaShader.makeFractalNoise(0.45f, 0.45f, 4, 2f) }
    private val opacity by lazy {
        ColorFilter.makeMatrix(ColorMatrix(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, MaterialDefaults.acrylicNoiseFactor, 0f
        ))
    }

    private class Texture(val width: Int, val height: Int, val shader: Shader)

    @Volatile
    private var cached: Texture? = null

    override fun createShader(size: Size): Shader {
        // Keep a single origin-aligned texture, at most 1 MiB. Large surfaces
        // retain the procedural shader instead of stretching or tiling the grain.
        if (size.isEmpty() || size.width > 512 || size.height > 512) {
            return noise.makeWithColorFilter(opacity).asComposeShader()
        }
        val previous = cached
        if (previous != null && previous.width >= size.width && previous.height >= size.height) {
            return previous.shader
        }
        val width = maxOf(previous?.width ?: 0, ceil(size.width).toInt())
        val height = maxOf(previous?.height ?: 0, ceil(size.height).toInt())
        val shader = Surface.makeRasterN32Premul(width, height).use { surface ->
            Paint().use { paint ->
                paint.shader = noise
                surface.canvas.drawPaint(paint)
            }
            surface.makeImageSnapshot().use { image ->
                image.makeShader().use { it.makeWithColorFilter(opacity).asComposeShader() }
            }
        }
        cached = Texture(width, height, shader)
        return shader
    }
}
