package io.github.composefluent.window

import androidx.compose.runtime.*
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.graphics.toArgb
import org.jetbrains.skiko.GraphicsApi
import java.awt.Canvas
import java.awt.Color
import javax.swing.JComponent

/** DWM materials. Start with -Dcompose.interop.blending=true -Dsun.java2d.d3d=false. */
enum class WindowsBackdrop(internal val nativeType: Int) {
    None(1), Mica(2), Acrylic(3), MicaAlt(4)
}

/** The material accepted by DWM, or None when the caller should paint an opaque fallback. */
val LocalWindowsBackdrop = compositionLocalOf { WindowsBackdrop.None }

@Composable
internal fun rememberWindowsBackdrop(
    window: ComposeWindow, installed: Boolean, handle: Long, requested: WindowsBackdrop, darkMode: Boolean,
    fallbackColor: androidx.compose.ui.graphics.Color
): WindowsBackdrop {
    var active by remember(window, handle, requested, installed) { mutableStateOf(WindowsBackdrop.None) }
    LaunchedEffect(installed, handle, requested, darkMode) {
        if (!installed) return@LaunchedEffect
        val layer = window.findSkiaLayer()
        val gdi = System.getProperty("sun.java2d.d3d").equals("false", ignoreCase = true)
        val material = if (gdi && layer?.transparency == true && layer.renderApi == GraphicsApi.DIRECT3D) {
            requested
        } else WindowsBackdrop.None
        active = if (NativeWindow.setBackdrop(handle, material.nativeType, darkMode)) {
            material
        } else WindowsBackdrop.None
    }
    if (installed && requested != WindowsBackdrop.None) DisposableEffect(window, handle, active, fallbackColor) {
        // AWT can expose its backing surface while Skiko prepares the first frame at a
        // larger size. Use the theme's base color when DWM cannot supply a material.
        val fill = if (active != WindowsBackdrop.None) Color.BLACK else Color(fallbackColor.toArgb())
        val root = window.rootPane
        val pane = window.contentPane as? JComponent
        val canvas = window.findSkiaLayer()?.components?.filterIsInstance<Canvas>()?.firstOrNull()
        val canvasBackground = canvas?.background
        val background = root.background
        val opaque = pane?.isOpaque == true
        pane?.isOpaque = false
        val frameBackground = window.background
        window.background = fill
        root.background = fill
        canvas?.background = fill
        window.repaint()
        onDispose {
            canvas?.background = canvasBackground
            root.background = background
            window.background = frameBackground
            pane?.isOpaque = opaque
        }
    }
    return active
}
