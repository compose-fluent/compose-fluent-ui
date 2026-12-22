package io.github.composefluent.gallery.window

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import io.github.composefluent.window.CaptionHitTest
import io.github.composefluent.window.WindowsBackdrop
import io.github.composefluent.window.LocalWindowsBackdrop
import io.github.composefluent.window.LocalMacBackdrop
import io.github.composefluent.window.MacOSBackdrop
import io.github.composefluent.gallery.GalleryMicaBackground
import io.github.composefluent.window.captionHitTest
import org.jetbrains.skiko.hostOs
import io.github.composefluent.window.WindowFrame as DecorationFrame
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.WindowPlacement
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.window.ExperimentalWindowApi
import io.github.composefluent.component.NavigationDisplayMode
import io.github.composefluent.shades.rememberSystemShades
import io.github.composefluent.gallery.GalleryTheme
import io.github.composefluent.gallery.LocalStore
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow

@OptIn(ExperimentalFluentApi::class, ExperimentalWindowApi::class)
@Composable
fun FrameWindowScope.WindowFrame(
    onCloseRequest: () -> Unit,
    icon: Painter? = null,
    title: String = "",
    state: WindowState,
    backButtonVisible: Boolean = true,
    backButtonEnabled: Boolean = false,
    backButtonClick: () -> Unit = {},
    captionBarHeight: Dp = 48.dp,
    windowsBackdrop: WindowsBackdrop = WindowsBackdrop.Mica,
    isFullScreen: Boolean = state.placement == WindowPlacement.Fullscreen,
    onExitFullScreenClick: () -> Unit = { state.placement = WindowPlacement.Floating },
    content: @Composable (windowInset: WindowInsets, captionBarInset: WindowInsets) -> Unit
) {
    val changes = remember(window) {
        MutableSharedFlow<Unit>(replay = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    }
    GalleryTheme(displayMicaLayer = false, shades = rememberSystemShades(changes)) {
        val store = LocalStore.current
        val fallback = if (store.darkMode) Color(0xFF282830) else Color(0xFFF5F9FD)
        val collapsed = store.navigationDisplayMode == NavigationDisplayMode.LeftCollapsed
        DecorationFrame(
            onCloseRequest = onCloseRequest,
            state = state,
            isFullScreen = isFullScreen,
            onExitFullScreenClick = onExitFullScreenClick,
            icon = if (collapsed) null else icon,
            title = if (collapsed) "" else title,
            leading = {
                GalleryBackButton(
                    visible = backButtonVisible && !collapsed,
                    enabled = backButtonEnabled,
                    onClick = backButtonClick,
                    spacing = if (hostOs.isMacOS) 2.dp else 14.dp,
                    modifier = Modifier.captionHitTest(CaptionHitTest.Client)
                )
            },
            captionBarHeight = captionBarHeight,
            foreground = if (store.darkMode) Color.White else Color(0xE4000000),
            onSystemColorsChanged = { changes.tryEmit(Unit) },
            macBackdrop = MacOSBackdrop.Sidebar,
            windowsBackdrop = windowsBackdrop,
            windowsBackdropFallbackColor = fallback,
            darkMode = store.darkMode
        ) { windowInset, captionBarInset ->
            if (LocalMacBackdrop.current == MacOSBackdrop.None && LocalWindowsBackdrop.current == WindowsBackdrop.None) {
                if (hostOs.isWindows) {
                    // Avoid blurring a full-window gradient on every software-rendered resize.
                    val start = if (store.darkMode) Color(0xFF202232) else Color(0xFFEAF4FE)
                    val end = if (store.darkMode) Color(0xFF23252D) else Color(0xFFF1F3F5)
                    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(start, end))))
                } else GalleryMicaBackground()
            }
            content(windowInset, captionBarInset)
        }
    }
}
