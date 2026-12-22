package io.github.composefluent.window.windows

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Density
import kotlin.math.roundToInt

/** Derive the layout and translation from the same rounded pixel edge. */
internal class CaptionGeometry(density: Density, height: Dp, progress: Float) {
    private val fullHeight = with(density) { height.roundToPx() }
    val visibleHeight = (fullHeight * progress).roundToInt()
    val offset = visibleHeight - fullHeight
    val windowInsets = WindowInsets(top = visibleHeight)
    val buttonInsets = with(density) {
        val width = (CaptionButtonWidth.roundToPx() * 3 * progress).roundToInt()
        WindowInsets(
            top = (minOf(CaptionButtonHeight.roundToPx(), fullHeight) + offset).coerceAtLeast(0),
            left = width, right = width
        ).only(WindowInsetsSides.Top + WindowInsetsSides.End)
    }
}

internal class FullScreenCaption {
    var visible by mutableStateOf(false)
        private set

    fun move(y: Float, height: Float) {
        // Pointer positions are physical pixels, including on scaled displays.
        if (y < 0f || y >= height) visible = false
        else if (y < 1f) visible = true
    }

    fun hide() { visible = false }
}

// Observe without consuming any input meant for the fullscreen application.
internal fun Modifier.observeCaptionEdge(caption: FullScreenCaption, height: Dp): Modifier =
    pointerInput(caption, height) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val point = event.changes.firstOrNull()?.position ?: continue
                when (event.type) {
                    PointerEventType.Exit -> caption.hide()
                    PointerEventType.Enter, PointerEventType.Move, PointerEventType.Press ->
                        caption.move(point.y, height.toPx())
                }
            }
        }
    }
