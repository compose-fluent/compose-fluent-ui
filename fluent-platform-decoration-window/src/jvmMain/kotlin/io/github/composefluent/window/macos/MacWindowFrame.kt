package io.github.composefluent.window.macos

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import io.github.composefluent.window.LocalMacBackdrop
import io.github.composefluent.window.MacOSBackdrop
import io.github.composefluent.window.NativeWindow
import io.github.composefluent.window.findSkiaLayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.skiko.disableTitleBar

@Composable
internal fun FrameWindowScope.MacWindowFrame(
    state: WindowState,
    icon: Painter?,
    title: String,
    leading: (@Composable () -> Unit)?,
    captionBarHeight: Dp,
    foreground: Color,
    onSystemColorsChanged: () -> Unit,
    darkMode: Boolean,
    isFullScreen: Boolean,
    macBackdrop: MacOSBackdrop,
    content: @Composable (windowInset: WindowInsets, captionBarInset: WindowInsets) -> Unit
) {
    val colorsChanged by rememberUpdatedState(onSystemColorsChanged)
    var buttonsOnRight by remember(window) { mutableStateOf(!window.componentOrientation.isLeftToRight) }
    DisposableEffect(window) {
        val pane = window.rootPane
        val properties = mapOf("apple.awt.fullWindowContent" to true,
            "apple.awt.transparentTitleBar" to true, "apple.awt.windowTitleVisible" to false)
        val previous = properties.keys.associateWith { pane.getClientProperty(it) }
        properties.forEach { (key, value) -> pane.putClientProperty(key, value) }
        onDispose { previous.forEach { (key, value) -> pane.putClientProperty(key, value) } }
    }
    LaunchedEffect(window, captionBarHeight) {
        if (NativeWindow.loaded) {
            // The native query visits the AppKit main queue. Keep AWT free while it runs.
            buttonsOnRight = withContext(Dispatchers.IO) { NativeWindow.macButtonsOnRight() }
        }
        // Skiko's custom header pins all three traffic lights to leftAnchor.
        if (buttonsOnRight) return@LaunchedEffect
        // Skiko's JNI header layout can abort on macOS 26 with non-JBR JDKs.
        val major = System.getProperty("os.version").substringBefore('.').toIntOrNull()
        if (System.getProperty("java.vendor") == "JetBrains s.r.o." || (major != null && major < 26)) {
            window.findSkiaLayer()?.disableTitleBar(captionBarHeight.value)
        }
    }
    LaunchedEffect(window) {
        if (NativeWindow.loaded) {
            var revision = NativeWindow.colorRevision()
            while (true) {
                delay(350)
                val next = NativeWindow.colorRevision()
                if (revision != next) colorsChanged()
                revision = next
            }
        }
    }
    val backdrop = if (NativeWindow.loaded && macBackdrop != MacOSBackdrop.None) {
        rememberMacBackdrop(window, macBackdrop, darkMode)
    } else MacOSBackdrop.None
    // Gallery also supplies a Windows-only F11 flag. AppKit fullscreen is independent.
    val fullscreen = isFullScreen || state.placement == WindowPlacement.Fullscreen
    CompositionLocalProvider(LocalMacBackdrop provides backdrop) {
        MacTitleBarFrame(fullscreen, leading, title, icon, captionBarHeight, foreground, buttonsOnRight, content)
    }
}
