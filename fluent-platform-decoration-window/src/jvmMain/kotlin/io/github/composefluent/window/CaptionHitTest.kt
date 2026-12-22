package io.github.composefluent.window

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import java.util.concurrent.CopyOnWriteArrayList

/** How Windows should handle a point in the custom title bar. */
enum class CaptionHitTest {
    /** Use Compose pointer input detection. */
    Auto,
    /** Hand the point to Windows for dragging, double-click and the system menu. */
    Drag,
    /** Leave the point to the application, even if no pointer input is detected. */
    Client
}

internal val LocalCaptionRegions = staticCompositionLocalOf<CaptionRegions?> { null }

/**
 * Override [WindowFrame]'s hit test within this component's clipped bounds on Windows.
 * Higher priority wins. At equal priority Client wins over Drag, then Auto.
 * An explicit Auto region restores pointer detection even inside a forced drag area.
 * Does not affect system buttons, resize borders or points outside the caption.
 */
fun Modifier.captionHitTest(behavior: CaptionHitTest, priority: Int = 0): Modifier = composed {
    val regions = LocalCaptionRegions.current ?: return@composed this
    val region = remember(regions, behavior, priority) { CaptionRegion(behavior, priority) }
    DisposableEffect(region) {
        regions.add(region)
        onDispose { regions.remove(region) }
    }
    onGloballyPositioned { region.bounds = it.boundsInWindow() }
}

internal class CaptionRegion(val behavior: CaptionHitTest, val priority: Int) {
    @Volatile var bounds = Rect.Zero
}

// Compose publishes rectangles on the EDT. The native window thread never reads
// LayoutCoordinates or waits for the EDT to resolve explicitly marked regions.
internal class CaptionRegions {
    private val regions = CopyOnWriteArrayList<CaptionRegion>()

    fun add(region: CaptionRegion) { regions.add(region) }
    fun remove(region: CaptionRegion) { regions.remove(region) }

    fun at(point: Offset): CaptionHitTest? {
        var best: CaptionRegion? = null
        for (region in regions) {
            if (point !in region.bounds) continue
            if (best == null || region.priority > best.priority ||
                (region.priority == best.priority && region.behavior > best.behavior)
            ) best = region
        }
        return best?.behavior
    }
}
