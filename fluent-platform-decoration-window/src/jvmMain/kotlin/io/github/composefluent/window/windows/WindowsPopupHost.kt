package io.github.composefluent.window.windows

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import io.github.composefluent.window.NativeWindow
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

// Native lifecycle events distinguish caption popups from application components.
internal const val CaptionTooltipId = 1L
internal const val CaptionMenuId = 2L
private val nextPopupId = AtomicLong(3)

internal val LocalWindowsPopupHost = staticCompositionLocalOf<WindowsPopupHost?> { null }

/** Menus use screen pixels. Tooltip anchors stay relative to the owner's canvas. */
internal data class PopupScreenInfo(val point: IntOffset, val workArea: IntRect)

/** Supplies the owning window. Each call site remembers its own native popup identity. */
internal class WindowsPopupHost(
    private val window: ComposeWindow,
    private val handle: Long,
    private val callbacks: WindowCallbacks,
    private val legacyFrame: Boolean,
    val darkMode: Boolean
) {
    @Composable
    private fun screenInfo(anchor: IntOffset, menu: Boolean): PopupScreenInfo? {
        var revision by remember(window) { mutableIntStateOf(0) }
        DisposableEffect(window, menu) {
            val listener = object : ComponentAdapter() {
                private var display = window.graphicsConfiguration

                override fun componentMoved(e: ComponentEvent) {
                    // Win32 moves tooltips synchronously. Only a display change
                    // can affect their measurement while dragging the owner.
                    if (menu || display != window.graphicsConfiguration) {
                        display = window.graphicsConfiguration
                        revision++
                    }
                }
                override fun componentResized(e: ComponentEvent) { revision++ }
            }
            window.addComponentListener(listener)
            onDispose { window.removeComponentListener(listener) }
        }
        return remember(handle, anchor, menu, revision) {
            NativeWindow.popupScreenInfo(handle, anchor.x, anchor.y)?.let {
                PopupScreenInfo(
                    if (menu) IntOffset(it[0], it[1]) else anchor,
                    IntRect(it[3], it[4], it[5], it[6])
                )
            }
        }
    }

    val motionEnabled get() = callbacks.tooltipSettings()[3] != 0

    @Composable
    fun Popup(
        anchor: IntOffset, menu: Boolean, dark: Boolean, onDismissRequest: () -> Unit,
        opacity: Float, reveal: Float, content: @Composable () -> Unit
    ) {
        val focused = LocalWindowInfo.current.isWindowFocused
        var wasFocused by remember { mutableStateOf(false) }
        if (!focused) {
            if (menu && wasFocused) LaunchedEffect(Unit) { onDismissRequest() }
            return
        }
        // Compose can report focus before the AWT window is actually shown.
        SideEffect { if (window.isFocused && window.isShowing) wasFocused = true }
        val screen = screenInfo(anchor, menu) ?: return
        val id = remember(handle) { nextPopupId.getAndIncrement() }
        val input = remember(id) { PopupSceneInput() }
        if (menu) {
            WindowsMenuInput(handle, id, callbacks, input, onDismissRequest) { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                    input.cancelHover()
                    onDismissRequest()
                    true
                } else input.key(event)
            }
        } else DisposableEffect(handle, id) {
            onDispose { NativeWindow.closePopup(handle, id) }
        }
        // Fading only changes the native visual. Keep the raster and scene untouched.
        val alpha = rememberUpdatedState((opacity * 255).roundToInt())
        LaunchedEffect(id) {
            snapshotFlow { alpha.value }.collect { NativeWindow.popupOpacity(handle, id, it) }
        }
        WindowsPopupContent(handle, id, legacyFrame, menu, input, screen, dark, alpha, reveal, content)
    }
}

// Keep keyboard focus and light dismissal on the owner. The native popup
// displays the Compose pixels and receives mouse input outside the frame.
@Composable
internal fun WindowsMenuInput(
    handle: Long, id: Long, callbacks: WindowCallbacks, target: WindowPopupInput,
    onDismiss: () -> Unit, onKey: (KeyEvent) -> Boolean
) {
    DisposableEffect(handle, id, callbacks, target) {
        callbacks.menuTargets[id] = target
        onDispose {
            callbacks.menuTargets.remove(id, target)
            NativeWindow.closePopup(handle, id)
        }
    }
    Popup(properties = PopupProperties(focusable = true), onDismissRequest = onDismiss,
        onPreviewKeyEvent = onKey) { Spacer(Modifier.size(0.dp)) }
}
