package io.github.composefluent.gallery

import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.BrushPainter
import androidx.compose.ui.layout.ContentScale
import io.github.composefluent.Colors
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.FluentTheme
import io.github.composefluent.LocalContentColor
import io.github.composefluent.Shades
import io.github.composefluent.background.Mica
import io.github.composefluent.component.NavigationDisplayMode
import io.github.composefluent.shades.rememberSystemShades

val LocalStore = compositionLocalOf<Store> { error("Not provided") }

class Store(
    systemDarkMode: Boolean,
    enabledAcrylicPopup: Boolean,
    compactMode: Boolean
) {
    var darkMode by mutableStateOf(systemDarkMode)

    var enabledAcrylicPopup by mutableStateOf(enabledAcrylicPopup)

    var compactMode by mutableStateOf(compactMode)

    var navigationDisplayMode by mutableStateOf(NavigationDisplayMode.Left)
}

@OptIn(ExperimentalFluentApi::class)
@Composable
fun GalleryTheme(
    displayMicaLayer: Boolean = true,
    shades: Shades = rememberSystemShades(),
    windowBackground: @Composable () -> Unit = {},
    content: @Composable () -> Unit
) {
    val systemDarkMode = isSystemInDarkTheme()

    val store = remember {
        Store(
            systemDarkMode = systemDarkMode,
            enabledAcrylicPopup = true,
            compactMode = true
        )
    }

    LaunchedEffect(systemDarkMode) {
        store.darkMode = systemDarkMode
    }
    CompositionLocalProvider(
        LocalStore provides store
    ) {
        // Keep native window clears out of the acrylic source recorded by FluentTheme.
        windowBackground()
        FluentTheme(
            colors = remember(shades, store.darkMode) { Colors(shades, store.darkMode) },
            useAcrylicPopup = store.enabledAcrylicPopup,
            compactMode = store.compactMode
        ) {
            if (displayMicaLayer) {
                GalleryMicaBackground(content)
            } else {
                CompositionLocalProvider(
                    LocalContentColor provides FluentTheme.colors.text.text.primary,
                    content = content
                )
            }
        }
    }
}

@Composable
internal fun GalleryMicaBackground(content: @Composable () -> Unit = {}) {
    val gradient = if (LocalStore.current.darkMode) {
        listOf(
            Color(0xff282C51),
            Color(0xff2A344A),
        )
    } else {
        listOf(
            Color(0xffB1D0ED),
            Color(0xffDAE3EC),
        )
    }

    Mica(
        background = {
            Image(
                painter = BrushPainter(Brush.linearGradient(gradient)),
                contentDescription = null,
                contentScale = ContentScale.FillBounds
            )
        },
        modifier = Modifier.fillMaxSize()
    ) {
        content()
    }
}
