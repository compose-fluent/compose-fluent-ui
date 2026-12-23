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
import java.awt.EventQueue
import java.util.concurrent.atomic.AtomicBoolean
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
    if (NativeWindow.loaded) DisposableEffect(window) {
        val remove = macColorNotifications.subscribe { colorsChanged() }
        onDispose { remove() }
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

// The native observer lives for the lifetime of the library. Only the EDT
// accesses window listeners, and a burst of notifications schedules one pass.
internal val macColorNotifications by lazy {
    MacColorNotifications().also { NativeWindow.observeMacColors(it) }
}

internal class MacColorNotifications : Runnable {
    private val listeners = mutableSetOf<() -> Unit>()
    private val scheduled = AtomicBoolean()

    fun subscribe(listener: () -> Unit): () -> Unit {
        listeners.add(listener)
        return { listeners.remove(listener) }
    }

    override fun run() {
        if (!scheduled.compareAndSet(false, true)) return
        EventQueue.invokeLater {
            scheduled.set(false)
            listeners.toList().forEach { it() }
        }
    }
}
