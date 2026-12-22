package io.github.composefluent.window

import androidx.compose.runtime.compositionLocalOf

/**
 * Windows DWM materials for [WindowFrame]. [None] disables the effect.
 *
 * Start the JVM with `-Dcompose.interop.blending=true` and `-Dsun.java2d.d3d=false`.
 * Keep the AWT window decorated and opaque. The effect requires a transparent
 * Skiko layer using Direct3D. Check [LocalWindowsBackdrop] inside the frame
 * before leaving the Compose background transparent.
 */
@ExperimentalWindowApi
enum class WindowsBackdrop(internal val nativeType: Int) {
    None(1), Mica(2), Acrylic(3), MicaAlt(4)
}

/**
 * The material accepted by DWM inside [WindowFrame].
 *
 * [WindowsBackdrop.None] means that the effect is disabled or unavailable.
 * Windows may display a solid color even when it accepts the requested material.
 */
@ExperimentalWindowApi
val LocalWindowsBackdrop = compositionLocalOf { WindowsBackdrop.None }
