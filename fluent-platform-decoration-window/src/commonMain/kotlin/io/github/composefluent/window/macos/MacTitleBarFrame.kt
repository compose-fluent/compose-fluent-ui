package io.github.composefluent.window.macos

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.composefluent.window.TitleBar

@Composable
internal fun MacTitleBarFrame(
    fullscreen: Boolean,
    leading: (@Composable () -> Unit)?,
    title: String,
    icon: Painter?,
    captionBarHeight: Dp,
    foreground: Color,
    buttonsOnRight: Boolean,
    content: @Composable (WindowInsets, WindowInsets) -> Unit
) {
    Box {
        val buttons = macButtonInsets(fullscreen, buttonsOnRight)
        content(if (fullscreen) WindowInsets(0) else WindowInsets(top = captionBarHeight), buttons)
        if (fullscreen) return@Box
        TitleBar(captionBarHeight, title, icon, foreground, leading,
            Modifier.windowInsetsPadding(buttons), leadingSpace = 2.dp)
    }
}

// AppKit's physical button edge may differ from the Compose content direction.
internal fun macButtonInsets(fullscreen: Boolean, buttonsOnRight: Boolean) = when {
    fullscreen -> WindowInsets(0)
    buttonsOnRight -> WindowInsets(right = 80.dp)
    else -> WindowInsets(left = 80.dp)
}
