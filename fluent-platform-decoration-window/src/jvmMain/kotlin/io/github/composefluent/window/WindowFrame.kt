package io.github.composefluent.window

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import io.github.composefluent.window.macos.MacWindowFrame
import io.github.composefluent.window.windows.WindowsWindowFrame
import org.jetbrains.skiko.hostOs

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
    when {
        hostOs.isMacOS -> MacWindowFrame(
            state = state,
            icon = icon,
            title = title,
            leading = leading,
            captionBarHeight = captionBarHeight,
            foreground = foreground,
            onSystemColorsChanged = onSystemColorsChanged,
            darkMode = darkMode,
            isFullScreen = isFullScreen,
            macBackdrop = macBackdrop,
            content = content
        )
        hostOs.isWindows && NativeWindow.loaded -> WindowsWindowFrame(
            onCloseRequest = onCloseRequest,
            state = state,
            icon = icon,
            title = title,
            leading = leading,
            captionHitTest = captionHitTest,
            captionBarHeight = captionBarHeight,
            foreground = foreground,
            onSystemColorsChanged = onSystemColorsChanged,
            windowsBackdrop = windowsBackdrop,
            darkMode = darkMode,
            windowsBackdropFallbackColor = windowsBackdropFallbackColor,
            isFullScreen = isFullScreen,
            onExitFullScreenClick = onExitFullScreenClick,
            windowContextMenu = windowContextMenu,
            content = content
        )
        else -> content(WindowInsets(0), WindowInsets(0))
    }
}
