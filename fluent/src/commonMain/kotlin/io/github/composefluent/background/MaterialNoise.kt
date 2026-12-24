package io.github.composefluent.background

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import dev.chrisbanes.haze.blur.HazeColorEffect
import io.github.composefluent.resources.Res
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class MaterialNoise(bytes: ByteArray) {
    // Keep the tile at full precision until the final SrcOver pass.
    val brush = ShaderBrush(createNoiseShader(bytes, opacity = 0.02f))
    val effect = HazeColorEffect.tint(brush, BlendMode.SrcOver)
}

internal suspend fun loadMaterialNoise(): MaterialNoise =
    MaterialNoise(Res.readBytes("files/material_noise.png"))

internal expect val materialNoise: MaterialNoise?
internal expect val loadedMaterialNoise: MaterialNoise?
internal expect fun createNoiseShader(bytes: ByteArray, opacity: Float): Shader

internal val LocalWindowMaterialNoise = staticCompositionLocalOf<WindowMaterialNoise?> { null }

// Mica and the popup host share a warm-up. Direct Material calls still resolve
// the resource synchronously on platforms supporting first-frame grain.
internal class WindowMaterialNoise(
    private val cached: () -> MaterialNoise? = { loadedMaterialNoise },
    private val load: suspend () -> MaterialNoise? = { withContext(Dispatchers.Default) { materialNoise } }
) {
    private val result = mutableStateOf<MaterialNoise?>(null)
    private val mutex = Mutex()
    val current: MaterialNoise? get() = result.value ?: cached()

    @Composable
    fun Preload() {
        LaunchedEffect(this) {
            mutex.withLock {
                if (result.value != null) return@withLock
                try {
                    result.value = cached() ?: load()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // A later request can retry the lazy resource.
                }
            }
        }
    }
}
