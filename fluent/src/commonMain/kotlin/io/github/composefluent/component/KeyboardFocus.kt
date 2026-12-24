package io.github.composefluent.component

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.composefluent.FluentTheme

internal class KeyboardFocus {
    var focused by mutableStateOf(false)
    var pointer by mutableStateOf(false)
    val visible get() = focused && !pointer
}

@Composable
internal fun rememberKeyboardFocus() = remember { KeyboardFocus() }

@Composable
internal fun Modifier.keyboardFocusOutline(
    focus: KeyboardFocus,
    horizontalGap: Dp = 3.dp,
    verticalGap: Dp = 3.dp
): Modifier {
    val colors = FluentTheme.colors.stroke.focus
    return onFocusChanged {
        focus.focused = it.isFocused
        if (!it.isFocused) focus.pointer = false
    }.onPreviewKeyEvent {
        focus.pointer = false
        false
    }.pointerInput(focus) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            focus.pointer = true
        }
    }.drawBehind {
        if (focus.visible) {
            val gapX = horizontalGap.toPx()
            val gapY = verticalGap.toPx()
            val bounds = Size(size.width + gapX * 2, size.height + gapY * 2)
            val origin = Offset(-gapX, -gapY)
            val radius = CornerRadius(6.dp.toPx())
            drawRoundRect(colors.inner, origin, bounds, radius, style = Stroke(4.dp.toPx()))
            drawRoundRect(colors.outer, origin, bounds, radius, style = Stroke(2.dp.toPx()))
        }
    }
}
