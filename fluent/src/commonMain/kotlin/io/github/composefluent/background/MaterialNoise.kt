package io.github.composefluent.background

import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import dev.chrisbanes.haze.blur.HazeColorEffect
import io.github.composefluent.resources.Res

internal class MaterialNoise(bytes: ByteArray) {
    // Keep the tile at full precision until the final SrcOver pass.
    val brush = ShaderBrush(createNoiseShader(bytes, opacity = 0.02f))
    val effect = HazeColorEffect.tint(brush, BlendMode.SrcOver)
}

internal suspend fun loadMaterialNoise(): MaterialNoise =
    MaterialNoise(Res.readBytes("files/material_noise.png"))

internal expect val materialNoise: MaterialNoise?
internal expect fun createNoiseShader(bytes: ByteArray, opacity: Float): Shader
