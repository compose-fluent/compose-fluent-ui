package io.github.composefluent.window

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import io.github.composefluent.window.windows.CaptionRegion
import io.github.composefluent.window.windows.LocalCaptionRegions

/** How Windows should handle a point in the custom title bar. */
@ExperimentalWindowApi
enum class CaptionHitTest {
    /** Use Compose pointer input detection. */
    Auto,
    /** Hand the point to Windows for dragging, double-click and the system menu. */
    Drag,
    /** Leave the point to the application, even if no pointer input is detected. */
    Client
}

/**
 * Override [WindowFrame]'s hit test within this component's clipped bounds on Windows.
 * Higher priority wins. At equal priority Client wins over Drag, then Auto.
 * An explicit Auto region restores pointer detection even inside a forced drag area.
 * Does not affect system buttons, resize borders or points outside the caption.
 */
@ExperimentalWindowApi
fun Modifier.captionHitTest(behavior: CaptionHitTest, priority: Int = 0): Modifier = composed {
    val regions = LocalCaptionRegions.current ?: return@composed this
    val region = remember(regions, behavior, priority) { CaptionRegion(behavior, priority) }
    DisposableEffect(region) {
        regions.add(region)
        onDispose { regions.remove(region) }
    }
    onGloballyPositioned { region.bounds = it.boundsInWindow() }
}
