package io.github.composefluent.window.windows

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Density
import kotlin.math.roundToInt

/** Derive the layout and translation from the same rounded pixel edge. */
internal class CaptionGeometry(density: Density, height: Dp, private val progress: () -> Float) {
    private val fullHeight = with(density) { height.roundToPx() }
    private val buttonHeight = with(density) { minOf(CaptionButtonHeight.roundToPx(), fullHeight) }
    private val buttonWidth = with(density) { CaptionButtonWidth.roundToPx() * 3 }
    val visibleHeight get() = (fullHeight * progress()).roundToInt()
    val offset get() = visibleHeight - fullHeight

    // Insets consumers such as windowInsetsPadding read the animation during layout.
    val windowInsets: WindowInsets = object : WindowInsets by WindowInsets(0) {
        override fun getTop(density: Density) = visibleHeight
    }
    val buttonInsets: WindowInsets = object : WindowInsets by WindowInsets(0) {
        override fun getTop(density: Density) = (buttonHeight + offset).coerceAtLeast(0)
        override fun getLeft(density: Density, layoutDirection: LayoutDirection) =
            if (layoutDirection == LayoutDirection.Rtl) (buttonWidth * progress()).roundToInt() else 0
        override fun getRight(density: Density, layoutDirection: LayoutDirection) =
            if (layoutDirection == LayoutDirection.Ltr) (buttonWidth * progress()).roundToInt() else 0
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
