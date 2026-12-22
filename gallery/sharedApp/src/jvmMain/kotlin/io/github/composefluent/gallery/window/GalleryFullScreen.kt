package io.github.composefluent.gallery.window

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import org.jetbrains.skiko.hostOs

class GalleryFullScreen internal constructor() {
    var isFullScreen by mutableStateOf(false)
        private set

    fun onPreviewKeyEvent(event: KeyEvent): Boolean {
        if (!hostOs.isWindows || event.key != Key.F11) return false
        if (event.type == KeyEventType.KeyUp) isFullScreen = !isFullScreen
        return true
    }

    fun exit() {
        isFullScreen = false
    }
}

@Composable
fun rememberGalleryFullScreen(): GalleryFullScreen = remember { GalleryFullScreen() }
