package io.github.composefluent.window

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.WindowScope
import io.github.composefluent.window.macos.MacTitleBarFrame
import io.github.composefluent.window.macos.WindowManager
import platform.AppKit.NSWindowWillEnterFullScreenNotification
import platform.AppKit.NSWindowWillExitFullScreenNotification
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue

/**
 * Draws a title bar alongside the native macOS traffic lights.
 *
 * Use the first inset passed to [content] to place content below the title bar.
 * For content in the bar, use the second inset to avoid the traffic lights on
 * their physical side. Fullscreen hides the bar and clears both insets.
 *
 * [macBackdrop] defaults to [MacOSBackdrop.None]. Pass [MacOSBackdrop.Sidebar]
 * to match Gallery and leave the Compose background transparent where the
 * material should be visible. [darkMode] defaults to the system appearance.
 *
 * If a blur source such as Haze records this frame, call [MacBackdrop] before
 * the source and leave [macBackdrop] at [MacOSBackdrop.None].
 */
@ExperimentalWindowApi
@Composable
fun WindowScope.WindowFrame(
    title: String,
    icon: Painter?,
    captionBarHeight: Dp,
    foreground: Color,
    leading: (@Composable () -> Unit)? = null,
    macBackdrop: MacOSBackdrop = MacOSBackdrop.None,
    darkMode: Boolean = isSystemInDarkTheme(),
    content: @Composable (windowInset: WindowInsets, captionBarInset: WindowInsets) -> Unit
) {
    val windowManager = remember(window) { WindowManager(window) }
    val buttonsOnRight = remember(windowManager) { windowManager.buttonsOnRight() }

    DisposableEffect(windowManager, captionBarHeight) {
        val dispose = windowManager.disableTitlebar(captionBarHeight.value.toDouble(), buttonsOnRight)
        onDispose { dispose() }
    }

    val isFullScreen = remember(windowManager) { mutableStateOf(windowManager.isFullScreen()) }

    DisposableEffect(window, isFullScreen) {
        val enterFullScreenObserver = NSNotificationCenter.defaultCenter.addObserverForName(
            NSWindowWillEnterFullScreenNotification,
            window,
            NSOperationQueue.mainQueue
        ) {
            isFullScreen.value = true
        }
        val exitFullScreenObserver = NSNotificationCenter.defaultCenter.addObserverForName(
            NSWindowWillExitFullScreenNotification,
            window,
            NSOperationQueue.mainQueue
        ) {
            isFullScreen.value = false
        }
        onDispose {
            NSNotificationCenter.defaultCenter.removeObserver(enterFullScreenObserver)
            NSNotificationCenter.defaultCenter.removeObserver(exitFullScreenObserver)
        }
    }

    MacBackdrop(darkMode, macBackdrop)
    MacTitleBarFrame(
        fullscreen = isFullScreen.value,
        foreground = foreground,
        icon = icon,
        title = title,
        captionBarHeight = captionBarHeight,
        leading = leading,
        buttonsOnRight = buttonsOnRight,
        content = content
    )
}
