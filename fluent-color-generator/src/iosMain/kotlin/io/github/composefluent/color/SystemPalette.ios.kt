package io.github.composefluent.color

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.uikit.LocalUIViewController
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.Shades
import kotlinx.cinterop.DoubleVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value

@OptIn(ExperimentalFluentApi::class, ExperimentalForeignApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal actual fun systemPalette(): Shades {
    val tint = LocalUIViewController.current.view.tintColor
    val accent = memScoped {
        val red = alloc<DoubleVar>()
        val green = alloc<DoubleVar>()
        val blue = alloc<DoubleVar>()
        if (tint.getRed(red.ptr, green.ptr, blue.ptr, null)) {
            Color(red.value.toFloat(), green.value.toFloat(), blue.value.toFloat())
        } else Color.Unspecified
    }
    return rememberColorPalette(accent)
}
