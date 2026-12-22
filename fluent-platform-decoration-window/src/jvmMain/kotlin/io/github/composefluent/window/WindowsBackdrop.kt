package io.github.composefluent.window

import androidx.compose.runtime.compositionLocalOf

/** DWM materials. Start with -Dcompose.interop.blending=true -Dsun.java2d.d3d=false. */
enum class WindowsBackdrop(internal val nativeType: Int) {
    None(1), Mica(2), Acrylic(3), MicaAlt(4)
}

/** The material accepted by DWM, or None when the caller should paint an opaque fallback. */
val LocalWindowsBackdrop = compositionLocalOf { WindowsBackdrop.None }
