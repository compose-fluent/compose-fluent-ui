package io.github.composefluent.shades

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.Shades
import platform.AppKit.NSColor
import platform.AppKit.NSColorSpace

@OptIn(ExperimentalFluentApi::class)
@Composable
internal actual fun systemShades(revision: Int): Shades {
    val accent = remember(revision) {
        NSColor.controlAccentColor.colorUsingColorSpace(NSColorSpace.sRGBColorSpace)?.run {
            Color(redComponent.toFloat(), greenComponent.toFloat(), blueComponent.toFloat())
        } ?: Color.Unspecified
    }
    return rememberShades(accent)
}
