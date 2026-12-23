package io.github.composefluent.gallery.window

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowScope
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.window.ExperimentalWindowApi
import io.github.composefluent.component.NavigationDisplayMode
import io.github.composefluent.gallery.GalleryTheme
import io.github.composefluent.gallery.LocalStore
import io.github.composefluent.window.MacBackdrop
import io.github.composefluent.window.WindowFrame as DecorationFrame
import androidx.compose.ui.graphics.Color
import io.github.composefluent.shades.rememberSystemShades
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.debounce
import platform.AppKit.NSSystemColorsDidChangeNotification
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue

@OptIn(ExperimentalFluentApi::class, ExperimentalWindowApi::class, FlowPreview::class)
@Composable
fun WindowScope.WindowFrame(
    backButtonVisible: Boolean,
    backButtonEnabled: Boolean,
    title: String,
    icon: Painter?,
    captionBarHeight: Dp,
    onBackButtonClick: () -> Unit,
    content: @Composable (windowInset: WindowInsets, captionBarInset: WindowInsets) -> Unit
) {
    val changes = remember {
        // AppKit can notify before controlAccentColor settles when leaving Graphite.
        callbackFlow<Unit> {
            val center = NSNotificationCenter.defaultCenter
            val observer = center.addObserverForName(
                NSSystemColorsDidChangeNotification, null, NSOperationQueue.mainQueue
            ) { trySend(Unit) }
            awaitClose { center.removeObserver(observer) }
        }.debounce(100)
    }
    GalleryTheme(
        displayMicaLayer = false,
        shades = rememberSystemShades(changes),
        windowBackground = { MacBackdrop(darkMode = LocalStore.current.darkMode) }
    ) {
        val isCollapsed = LocalStore.current.navigationDisplayMode == NavigationDisplayMode.LeftCollapsed

        val dark = LocalStore.current.darkMode
        DecorationFrame(
            foreground = if (dark) Color.White else Color(0xE4000000),
            leading = {
                GalleryBackButton(backButtonVisible && !isCollapsed, backButtonEnabled, onBackButtonClick, 2.dp)
            },
            icon = if (isCollapsed) null else icon,
            title = if (isCollapsed) "" else title,
            captionBarHeight = captionBarHeight,
            content = content
        )
    }
}
