package io.github.composefluent.gallery.window

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.WindowState
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.component.NavigationDisplayMode
import io.github.composefluent.shades.rememberSystemShades
import io.github.composefluent.gallery.GalleryTheme
import io.github.composefluent.gallery.LocalStore
import io.github.composefluent.gallery.jna.windows.structure.isWindows10OrLater
import io.github.composefluent.gallery.jna.windows.structure.isWindows11OrLater
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import org.jetbrains.skiko.hostOs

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
    content: @Composable (windowInset: WindowInsets, captionBarInset: WindowInsets) -> Unit
) {
    //TODO implement mica backdrop
    val supportBackdrop = hostOs.isWindows && isWindows11OrLater() && false
    val windowsChanges = if (hostOs.isWindows && isWindows10OrLater()) {
        remember(window) { MutableSharedFlow<Unit>(replay = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST) }
    } else null
    val changes = if (hostOs.isMacOS) remember { macOSColorChanges() } else windowsChanges
    val shades = if (changes != null) rememberSystemShades(changes) else rememberSystemShades()
    GalleryTheme(!supportBackdrop, shades) {
        val isCollapsed = LocalStore.current.navigationDisplayMode == NavigationDisplayMode.LeftCollapsed
        when {
            windowsChanges != null -> {

                WindowsWindowFrame(
                    onSystemColorsChanged = { windowsChanges.tryEmit(Unit) },
                    onCloseRequest = onCloseRequest,
                    icon = if (isCollapsed) null else icon,
                    title = if (isCollapsed) "" else title,
                    content = content,
                    state = state,
                    backButtonVisible = backButtonVisible && !isCollapsed,
                    backButtonEnabled = backButtonEnabled,
                    backButtonClick = backButtonClick,
                    captionBarHeight = captionBarHeight
                )
            }

            hostOs.isMacOS -> {

                MacOSWindowFrame(
                    content = content,
                    backButtonVisible = backButtonVisible && !isCollapsed,
                    backButtonEnabled = backButtonEnabled,
                    onBackButtonClick = backButtonClick,
                    captionBarHeight = captionBarHeight,
                    icon = if (isCollapsed) null else icon,
                    title = if (isCollapsed) "" else title,
                    state = state
                )
            }

            else -> {
                content(WindowInsets(0), WindowInsets(0))
            }
        }
    }
}
