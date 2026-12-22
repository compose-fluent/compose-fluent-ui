package io.github.composefluent.gallery.window

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import io.github.composefluent.window.CaptionHitTest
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
import io.github.composefluent.component.NavigationDisplayMode
import io.github.composefluent.shades.rememberSystemShades
import io.github.composefluent.gallery.GalleryTheme
import io.github.composefluent.gallery.LocalStore
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow

@OptIn(ExperimentalFluentApi::class)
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
    isFullScreen: Boolean = state.placement == WindowPlacement.Fullscreen,
    onExitFullScreenClick: () -> Unit = { state.placement = WindowPlacement.Floating },
    content: @Composable (windowInset: WindowInsets, captionBarInset: WindowInsets) -> Unit
) {
    val changes = remember(window) {
        MutableSharedFlow<Unit>(replay = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    }
    GalleryTheme(shades = rememberSystemShades(changes)) {
        val store = LocalStore.current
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
            content = content
        )
    }
}
