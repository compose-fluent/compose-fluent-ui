package io.github.composefluent.window.windows

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import io.github.composefluent.window.CaptionHitTest
import io.github.composefluent.window.LocalWindowsBackdrop
import io.github.composefluent.window.NativeWindow
import io.github.composefluent.window.TitleBar
import io.github.composefluent.window.WindowContextMenuScope
import io.github.composefluent.window.WindowsBackdrop
import io.github.composefluent.window.findSkiaLayer
import java.awt.Component
import java.awt.EventQueue
import java.awt.Graphics
import javax.swing.border.AbstractBorder
import javax.swing.border.CompoundBorder

@Composable
internal fun FrameWindowScope.WindowsWindowFrame(
    onCloseRequest: () -> Unit,
    state: WindowState,
    icon: Painter?,
    title: String,
    leading: (@Composable () -> Unit)?,
    captionHitTest: (Offset) -> CaptionHitTest,
    captionBarHeight: Dp,
    foreground: Color,
    onSystemColorsChanged: () -> Unit,
    windowsBackdrop: WindowsBackdrop,
    darkMode: Boolean,
    windowsBackdropFallbackColor: Color,
    isFullScreen: Boolean,
    onExitFullScreenClick: () -> Unit,
    windowContextMenu: (WindowContextMenuScope.() -> Unit)?,
    content: @Composable (windowInset: WindowInsets, captionBarInset: WindowInsets) -> Unit
) {
    val colorsChanged by rememberUpdatedState(onSystemColorsChanged)
    val owner = rememberLayoutHitTestOwner()
    var accent by remember(window) { mutableIntStateOf(NativeWindow.frameAccent()) }
    val callbacks = remember(window, owner) {
        WindowCallbacks(owner) {
            accent = NativeWindow.frameAccent()
            colorsChanged()
        }
    }
    val direction = LocalLayoutDirection.current
    val density = LocalDensity.current
    SideEffect {
        callbacks.captionHitTest = captionHitTest
        callbacks.onCloseRequest = onCloseRequest
        callbacks.onExitFullScreenClick = onExitFullScreenClick
        callbacks.fullScreenHeight = if (isFullScreen) with(density) { captionBarHeight.toPx() } else 0f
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
            if (isFullScreen) callbacks.caption = Rect.Zero
            callbacks.buttonState(0, 0)
            NativeWindow.setFullScreen(handle, isFullScreen, state.placement != WindowPlacement.Fullscreen)
        }
    }
    val maximized = state.placement == WindowPlacement.Maximized
    val legacyFrame = remember(installed, handle) { installed && NativeWindow.needsTopBorder(handle) }
    val hints = remember(handle) { CaptionHints(windowsCaptionLabels()) }
    if (installed && style.active && callbacks.menu == null) {
        WindowsCaptionTooltip(handle, hints, callbacks, darkMode, legacyFrame)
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
    val overlay = callbacks.overlay
    LaunchedEffect(isFullScreen, style.active) { if (!isFullScreen || !style.active) overlay.hide() }
    CompositionLocalProvider(
        LocalCaptionRegions provides callbacks.regions,
        LocalWindowsBackdrop provides backdrop
    ) {
        val menu = callbacks.menu
        Box(if (isFullScreen) Modifier.fillMaxSize() else Modifier) {
            val slide = if (isFullScreen) animateFloatAsState(if (overlay.visible) 1f else 0f, tween(160)) else null
            val geometry = remember(density, captionBarHeight, slide, installed) {
                CaptionGeometry(density, captionBarHeight) { slide?.value ?: if (installed) 1f else 0f }
            }
            val showCaption by remember(geometry) { derivedStateOf { geometry.visibleHeight > 0 } }
            content(geometry.windowInsets, geometry.buttonInsets)
            if (!showCaption) return@Box
            val barModifier = if (isFullScreen) {
                Modifier.offset { IntOffset(0, geometry.offset) }
            } else {
                Modifier.onGloballyPositioned { callbacks.caption = it.boundsInWindow() }
            }
            TitleBar(captionBarHeight, title, icon, foreground, leading, barModifier) {
                Row(Modifier.align(Alignment.Top).captionButtonOverlay(window).onGloballyPositioned {
                    callbacks.controls = it.boundsInWindow()
                }) {
                    hints.CaptionButton(Action.Minimize, style,
                        nativeState = callbacks.interactionFor(Action.Minimize),
                        modifier = Modifier.onGloballyPositioned { callbacks.minimize = it.boundsInWindow() }
                    ) { state.isMinimized = true }
                    if (isFullScreen) {
                        hints.CaptionButton(Action.ExitFullScreen, style,
                            nativeState = callbacks.interactionFor(Action.ExitFullScreen),
                            modifier = Modifier.onGloballyPositioned { callbacks.maximize = it.boundsInWindow() },
                            onClick = onExitFullScreenClick)
                    } else {
                        hints.CaptionButton(if (maximized) Action.Restore else Action.Maximize, style,
                            enabled = window.isResizable, nativeState = callbacks.interactionFor(Action.Maximize),
                            modifier = Modifier.onGloballyPositioned {
                                callbacks.maximize = if (window.isResizable) it.boundsInWindow() else Rect.Zero
                            }) {
                            state.placement = if (maximized) WindowPlacement.Floating else WindowPlacement.Maximized
                        }
                    }
                    hints.CaptionButton(Action.Close, style,
                        nativeState = callbacks.interactionFor(Action.Close),
                        modifier = Modifier.onGloballyPositioned { callbacks.close = it.boundsInWindow() },
                        onClick = onCloseRequest)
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
                        motion = callbacks.tooltipSettings()[3] != 0,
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
