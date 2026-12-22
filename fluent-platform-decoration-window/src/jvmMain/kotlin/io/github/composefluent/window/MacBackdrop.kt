package io.github.composefluent.window

import androidx.compose.runtime.*
import androidx.compose.ui.awt.ComposeWindow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.awt.Color

/** The active AppKit material, or None when the caller should paint a fallback. */
val LocalMacBackdrop = compositionLocalOf { MacOSBackdrop.None }

@Composable
internal fun rememberMacBackdrop(
    window: ComposeWindow,
    material: MacOSBackdrop,
    dark: Boolean
): MacOSBackdrop {
    var active by remember(window) { mutableStateOf(MacOSBackdrop.None) }
    val requested by rememberUpdatedState(material to dark)
    LaunchedEffect(window) {
        val layer = window.findSkiaLayer() ?: return@LaunchedEffect
        val handle = window.windowHandle
        val background = layer.background
        val transparent = layer.transparency
        try {
            snapshotFlow { requested }.collect { (backdrop, isDark) ->
                active = withContext(Dispatchers.IO) {
                    if (NativeWindow.setMacBackdrop(handle, backdrop.nativeValue, isDark)) backdrop
                    else MacOSBackdrop.None
                }
                if (active != MacOSBackdrop.None) {
                    layer.background = Color(0, 0, 0, 0)
                    layer.transparency = true
                    window.repaint()
                }
            }
        } finally {
            layer.background = background
            layer.transparency = transparent
            withContext(NonCancellable + Dispatchers.IO) {
                NativeWindow.setMacBackdrop(handle, MacOSBackdrop.None.nativeValue, false)
            }
        }
    }
    return active
}
