package io.github.composefluent.gallery

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.composefluent.gallery.component.rememberComponentNavigator
import io.github.composefluent.gallery.resources.Res
import io.github.composefluent.gallery.resources.icon
import io.github.composefluent.gallery.window.WindowFrame
import io.github.composefluent.gallery.window.rememberGalleryFullScreen
import io.github.composefluent.window.ExperimentalWindowApi
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.skiko.hostOs

fun main(args: Array<String>) {
    if (hostOs.isWindows) {
        // Keep the AWT backing surface on GDI. Skiko still renders Compose using Direct3D.
        System.getProperties().putIfAbsent("sun.java2d.d3d", "false")
        System.getProperties().putIfAbsent("compose.interop.blending", "true")
    }
    runGallery(args)
}

@OptIn(ExperimentalWindowApi::class)
private fun runGallery(args: Array<String>) = application {
    if ("--shades-preview" in args) {
        val visible = remember { mutableStateOf(true) }
        if (visible.value) ShadesPreview { visible.value = false }
    }
    val state = rememberWindowState(
        position = WindowPosition(Alignment.Center),
        size = DpSize(1280.dp, 720.dp)
    )
    val title = "Compose Fluent Design Gallery"
    val icon = painterResource(Res.drawable.icon)
    val fullScreen = rememberGalleryFullScreen()
    Window(
        onPreviewKeyEvent = fullScreen::onPreviewKeyEvent,
        onCloseRequest = ::exitApplication,
        state = state,
        title = title,
        icon = icon
    ) {
        val navigator = rememberComponentNavigator()
        WindowFrame(
            onCloseRequest = ::exitApplication,
            icon = icon,
            title = title,
            state = state,
            isFullScreen = fullScreen.isFullScreen,
            onExitFullScreenClick = fullScreen::exit,
            backButtonEnabled = navigator.canNavigateUp,
            backButtonClick = { navigator.navigateUp() },
            backButtonVisible = hostOs.isWindows
        ) { windowInset, contentInset ->
            App(
                windowInset = windowInset,
                collapseWindowInset = if (fullScreen.isFullScreen) windowInset else WindowInsets(0),
                contentInset = contentInset,
                navigator = navigator,
                title = title,
                icon = icon
            )
        }
    }
}
