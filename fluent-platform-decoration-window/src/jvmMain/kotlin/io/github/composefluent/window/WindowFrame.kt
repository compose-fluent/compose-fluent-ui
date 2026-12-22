package io.github.composefluent.window

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.FontLoadResult
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import io.github.composefluent.platform.NativeLibraryLoader
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skiko.disableTitleBar
import org.jetbrains.skiko.hostOs
import java.awt.Component
import java.awt.EventQueue
import java.awt.Graphics
import javax.swing.border.AbstractBorder
import javax.swing.border.CompoundBorder

internal object NativeWindow {
    val loaded = NativeLibraryLoader.load("window", javaClass)

    external fun install(handle: Long, callbacks: WindowCallbacks): Boolean
    external fun setBackdrop(handle: Long, type: Int, darkMode: Boolean): Boolean
    external fun setFullScreen(handle: Long, enabled: Boolean, manageBounds: Boolean)
    external fun uninstall(handle: Long)
    external fun frameAccent(): Int
    external fun windowCommand(handle: Long, index: Int)
    external fun menuInput(handle: Long, open: Boolean)
    external fun captionString(id: Int): String?
    external fun tooltipSettings(): IntArray
    external fun tooltipAnchor(handle: Long): Long
    external fun preparePopup(handle: Long, darkMode: Boolean, menu: Boolean = false): Boolean
    external fun drawPopup(handle: Long, x: Int, y: Int, width: Int, height: Int, pixels: IntArray, menu: Boolean = false)
    external fun hideTooltip(handle: Long)
    external fun popupOpacity(handle: Long, alpha: Int, menu: Boolean = false)
    external fun needsTopBorder(handle: Long): Boolean
    external fun setCanvasInset(handle: Long, canvas: Long, enabled: Boolean): Int
    external fun clearFrameRow(handle: Long)
    external fun hideCaptionFill(handle: Long)
    external fun colorRevision(): Int
    external fun setMacBackdrop(handle: Long, material: Int, dark: Boolean): Boolean
    external fun macButtonsOnRight(): Boolean
}

internal class WindowCallbacks(
    private val owner: LayoutHitTestOwner,
    private val onColorsChanged: () -> Unit
) {
    var maximizeInteraction by mutableIntStateOf(0)
        private set

    fun maximizeState(state: Int) {
        maximizeInteraction = state
    }

    var menu by mutableStateOf<WindowMenuRequest?>(null)

    fun windowMenu(screen: IntArray, keyboard: Boolean, labels: Array<String>, enabled: Int): Boolean {
        if (labels.size != WindowCommand.entries.size || caption.isEmpty) return false
        val position = IntOffset(screen[0], screen[1] + if (keyboard) caption.bottom.toInt() else 0)
        menu = WindowMenuRequest(position, IntRect(screen[2], screen[3], screen[4], screen[5]), keyboard, labels, enabled)
        return true
    }

    fun menuPointer(x: Int, y: Int, action: Int) {
        val request = menu ?: return
        EventQueue.invokeLater { if (menu === request) request.state?.pointer(x, y, action) }
    }

    @JvmField @Volatile var rtl = false
    @Volatile var caption = Rect.Zero
    @Volatile var maximize = Rect.Zero
    @Volatile var controls = Rect.Zero
    @Volatile var captionHitTest: (Offset) -> CaptionHitTest = { CaptionHitTest.Auto }
    val regions = CaptionRegions()

    // Called by the AWT native window procedure. Never wait for the EDT here.
    fun colorsChanged() = onColorsChanged()

    fun hitTest(x: Int, y: Int): Int {
        val point = Offset(x.toFloat(), y.toFloat())
        if (menu != null) return HTCLIENT
        if (point !in caption) return HTCLIENT
        if (point in maximize) return HTMAXBUTTON
        if (point in controls) return HTCLIENT
        return when (regions.at(point) ?: captionHitTest(point)) {
            CaptionHitTest.Drag -> HTCAPTION
            CaptionHitTest.Client -> HTCLIENT
            CaptionHitTest.Auto -> if (owner.hitTest(point.x, point.y)) HTCLIENT else HTCAPTION
        }
    }

    private companion object {
        const val HTCLIENT = 1
        const val HTCAPTION = 2
        const val HTMAXBUTTON = 9
    }
}

@OptIn(ExperimentalTextApi::class)
@Composable
internal fun rememberCaptionFont(): FontFamily? {
    val resolver = LocalFontFamilyResolver.current
    return remember(resolver) {
        sequenceOf("Segoe Fluent Icons", "Segoe MDL2 Assets").firstNotNullOfOrNull { name ->
            val family = FontFamily(name)
            runCatching {
                val result = resolver.resolve(family).value as FontLoadResult
                family.takeIf { result.typeface?.familyName == name }
            }.getOrNull()
        }
    }
}

/**
 * Overlay a desktop title bar. The two insets reserve the bar and its system buttons respectively.
 * In Windows fullscreen, [isFullScreen] hides the bar until the pointer reaches the top pixel.
 * [onExitFullScreenClick] replaces maximize in the overlay. Both insets follow the slide.
 * [leading] supplies application content before the icon and title.
 * [windowContextMenu] replaces the default six-command Windows menu. It is evaluated on each open.
 * On Windows, [captionHitTest] receives window-relative pixels on the native window thread.
 * Keep it fast and non-blocking. Explicit [Modifier.captionHitTest] regions take precedence.
 */
@Composable
fun FrameWindowScope.WindowFrame(
    onCloseRequest: () -> Unit,
    state: WindowState,
    icon: Painter? = null,
    title: String = "",
    leading: (@Composable () -> Unit)? = null,
    captionHitTest: (Offset) -> CaptionHitTest = { CaptionHitTest.Auto },
    captionBarHeight: Dp = 48.dp,
    foreground: Color = if (isSystemInDarkTheme()) Color.White else Color(0xE4000000),
    onSystemColorsChanged: () -> Unit = {},
    windowsBackdrop: WindowsBackdrop = WindowsBackdrop.None,
    darkMode: Boolean = isSystemInDarkTheme(),
    windowsBackdropFallbackColor: Color = if (darkMode) Color(0xFF202020) else Color(0xFFF3F3F3),
    isFullScreen: Boolean = state.placement == WindowPlacement.Fullscreen,
    onExitFullScreenClick: () -> Unit = { state.placement = WindowPlacement.Floating },
    macBackdrop: MacOSBackdrop = MacOSBackdrop.None,
    windowContextMenu: (WindowContextMenuScope.() -> Unit)? = null,
    content: @Composable (windowInset: WindowInsets, captionBarInset: WindowInsets) -> Unit
) {
    val colorsChanged by rememberUpdatedState(onSystemColorsChanged)
    if (hostOs.isMacOS) {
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
        return
    }
    if (!hostOs.isWindows || !NativeWindow.loaded) {
        content(WindowInsets(0), WindowInsets(0))
        return
    }
    val owner = rememberLayoutHitTestOwner()
    var accent by remember(window) { mutableIntStateOf(NativeWindow.frameAccent()) }
    val callbacks = remember(window, owner) {
        WindowCallbacks(owner) {
            accent = NativeWindow.frameAccent()
            colorsChanged()
        }
    }
    val direction = LocalLayoutDirection.current
    SideEffect {
        callbacks.captionHitTest = captionHitTest
        callbacks.rtl = direction == LayoutDirection.Rtl
    }
    val style = CaptionStyle(
        foreground, rememberCaptionFont(), LocalWindowInfo.current.isWindowFocused,
        if (accent == 0) Color.Unspecified else Color(accent)
    )
    var installed by remember(callbacks) { mutableStateOf(false) }
    val handle = window.windowHandle
    DisposableEffect(callbacks, handle) {
        val attached = handle != 0L && NativeWindow.install(handle, callbacks)
        installed = attached
        onDispose { if (attached) NativeWindow.uninstall(handle) }
    }
    LaunchedEffect(installed, handle, isFullScreen) {
        if (installed) {
            callbacks.maximize = Rect.Zero
            callbacks.maximizeState(0)
            NativeWindow.setFullScreen(handle, isFullScreen, state.placement != WindowPlacement.Fullscreen)
        }
    }
    val maximized = state.placement == WindowPlacement.Maximized
    val legacyFrame = remember(installed, handle) { installed && NativeWindow.needsTopBorder(handle) }
    val hints = remember(handle) { CaptionHints(windowsCaptionLabels()) }
    if (installed && style.active && callbacks.menu == null) {
        WindowsCaptionTooltip(handle, hints, darkMode, legacyFrame)
    }
    if (legacyFrame && !maximized && !isFullScreen) DisposableEffect(window, handle) {
        val canvas = window.findSkiaLayer()?.takeIf { it.isDisplayable }?.contentHandle ?: 0L
        val root = window.rootPane
        val original = root.border
        // Swing blits its back buffer after WM_PAINT has returned. Observe the
        // paint without changing layout and clear the DWM row after the blit.
        val observer = object : AbstractBorder() {
            var pending = false
            var disposed = false
            override fun paintBorder(c: Component, g: Graphics, x: Int, y: Int, width: Int, height: Int) {
                if (pending || !g.hitClip(x, y, width, 1)) return
                pending = true
                EventQueue.invokeLater {
                    pending = false
                    if (!disposed && window.isShowing) NativeWindow.clearFrameRow(handle)
                }
            }
        }
        val border = CompoundBorder(observer, original)
        if (canvas != 0L) {
            NativeWindow.setCanvasInset(handle, canvas, true)
            root.border = border
        }
        onDispose {
            observer.disposed = true
            if (root.border === border) root.border = original
            if (canvas != 0L) NativeWindow.setCanvasInset(handle, canvas, false)
        }
    }
    val backdrop = rememberWindowsBackdrop(window, installed, handle, windowsBackdrop, darkMode, windowsBackdropFallbackColor)
    // DWM can reinstate its caption fill while presenting the first active frame.
    if (installed && !legacyFrame && style.active) LaunchedEffect(handle, backdrop) {
        withFrameNanos { }
        NativeWindow.hideCaptionFill(handle)
    }
    val overlay = remember(window, isFullScreen) { FullScreenCaption() }
    val observeEdge = if (isFullScreen) {
        LaunchedEffect(style.active) { if (!style.active) overlay.hide() }
        Modifier.fillMaxSize().observeCaptionEdge(overlay, captionBarHeight)
    } else Modifier
    CompositionLocalProvider(
        LocalCaptionRegions provides callbacks.regions,
        LocalWindowsBackdrop provides backdrop
    ) {
        val menu = callbacks.menu
        Box(observeEdge) {
            val progress = when {
                isFullScreen -> animateFloatAsState(if (overlay.visible) 1f else 0f, tween(160)).value
                installed -> 1f
                else -> 0f
            }
            val geometry = CaptionGeometry(LocalDensity.current, captionBarHeight, progress)
            content(geometry.windowInsets, geometry.buttonInsets)
            if (geometry.visibleHeight == 0) return@Box
            val barModifier = if (isFullScreen) {
                Modifier.offset { IntOffset(0, geometry.offset) }
            } else {
                Modifier.onGloballyPositioned { callbacks.caption = it.boundsInWindow() }
            }
            TitleBar(captionBarHeight, title, icon, style, leading, barModifier) {
                Row(Modifier.align(Alignment.Top).onGloballyPositioned {
                    callbacks.controls = it.boundsInWindow()
                }) {
                    hints.CaptionButton(Action.Minimize, style) { state.isMinimized = true }
                    if (isFullScreen) {
                        hints.CaptionButton(Action.ExitFullScreen, style, onClick = onExitFullScreenClick)
                    } else {
                        hints.CaptionButton(if (maximized) Action.Restore else Action.Maximize, style,
                            enabled = window.isResizable, nativeState = callbacks.maximizeInteraction,
                            modifier = Modifier.onGloballyPositioned {
                                callbacks.maximize = if (window.isResizable) it.boundsInWindow() else Rect.Zero
                            }) {
                            state.placement = if (maximized) WindowPlacement.Floating else WindowPlacement.Maximized
                        }
                    }
                    hints.CaptionButton(Action.Close, style, onClick = onCloseRequest)
                }
            }
        }
        if (menu != null) {
            if (installed && style.active && !isFullScreen) {
                val model = remember(menu) {
                    WindowMenuState(WindowContextMenuScope(menu).build(windowContextMenu), menu.keyboard)
                }
                if (model.items.isEmpty()) {
                    SideEffect { callbacks.menu = null }
                } else key(menu) {
                    DisposableEffect(handle, model) {
                        menu.state = model
                        NativeWindow.menuInput(handle, true)
                        onDispose {
                            menu.state = null
                            NativeWindow.menuInput(handle, false)
                        }
                    }
                    WindowsWindowMenu(menu, model, handle, style.font, darkMode, legacyFrame,
                        onDismiss = { callbacks.menu = null }) { item ->
                        callbacks.menu = null
                        when (val command = item.command) {
                            WindowCommand.Close -> onCloseRequest()
                            null -> item.onClick?.invoke()
                            else -> NativeWindow.windowCommand(handle, command.ordinal)
                        }
                    }
                }
            } else SideEffect { callbacks.menu = null }
        }
    }
}
