package io.github.composefluent.background

import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.PorterDuff
import android.graphics.Shader
import android.os.Build
import kotlin.math.roundToInt

internal actual fun createNoiseShader(bytes: ByteArray, opacity: Float): Shader {
    val image = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    val tile = BitmapShader(image, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    // A constant alpha mask works on Android 12 without a RuntimeShader.
    val alpha = (opacity * 255).roundToInt() shl 24
    val mask = LinearGradient(0f, 0f, 1f, 0f, alpha, alpha, Shader.TileMode.CLAMP)
    return ComposeShader(tile, mask, PorterDuff.Mode.DST_IN)
}

internal actual fun supportMaterial(): Boolean {
    return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
}
