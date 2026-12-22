package io.github.composefluent.window

import androidx.compose.runtime.*
import androidx.compose.ui.awt.ComposeWindow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.awt.Color

/** True when the window has an active AppKit sidebar material behind Compose. */
val LocalMacBackdrop = compositionLocalOf { false }

@Composable
internal fun rememberMacBackdrop(window: ComposeWindow, dark: Boolean): Boolean {
    var active by remember(window) { mutableStateOf(false) }
    val darkMode by rememberUpdatedState(dark)
    LaunchedEffect(window) {
        val layer = window.findSkiaLayer() ?: return@LaunchedEffect
        val handle = window.windowHandle
        val background = layer.background
        val transparent = layer.transparency
        try {
            snapshotFlow { darkMode }.collect { isDark ->
                active = withContext(Dispatchers.IO) {
                    NativeWindow.setMacBackdrop(handle, true, isDark)
                }
                if (active) {
                    layer.background = Color(0, 0, 0, 0)
                    layer.transparency = true
                    window.repaint()
                }
            }
        } finally {
            layer.background = background
            layer.transparency = transparent
            withContext(NonCancellable + Dispatchers.IO) {
                NativeWindow.setMacBackdrop(handle, false, false)
            }
        }
    }
    return active
}
