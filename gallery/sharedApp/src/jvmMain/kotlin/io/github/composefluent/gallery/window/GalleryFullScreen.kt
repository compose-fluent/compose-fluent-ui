package io.github.composefluent.gallery.window

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import org.jetbrains.skiko.hostOs

class GalleryFullScreen internal constructor(private val state: WindowState) {
    private data class RestoreState(
        val placement: WindowPlacement,
        val size: DpSize,
        val position: WindowPosition
    )

    private var restore: RestoreState? = null
    val isFullScreen get() = state.placement == WindowPlacement.Fullscreen

    fun onPreviewKeyEvent(event: KeyEvent): Boolean {
        if (!hostOs.isWindows || event.key != Key.F11) return false
        if (event.type == KeyEventType.KeyUp) {
            if (isFullScreen) exit() else {
                restore = RestoreState(state.placement, state.size, state.position)
                state.placement = WindowPlacement.Fullscreen
            }
        }
        return true
    }

    fun exit() {
        state.placement = restore?.placement ?: WindowPlacement.Floating
    }

    internal suspend fun restoreBounds() {
        val previous = restore ?: return
        // Wait for AWT to leave fullscreen before restoring the floating bounds.
        withFrameNanos { }
        if (previous.placement == WindowPlacement.Floating) {
            state.size = previous.size
            state.position = previous.position
        }
        restore = null
    }
}

@Composable
fun rememberGalleryFullScreen(state: WindowState): GalleryFullScreen {
    val controller = remember(state) { GalleryFullScreen(state) }
    LaunchedEffect(controller, controller.isFullScreen) {
        if (!controller.isFullScreen) controller.restoreBounds()
    }
    return controller
}
