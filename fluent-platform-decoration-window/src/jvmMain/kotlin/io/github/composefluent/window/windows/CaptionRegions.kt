package io.github.composefluent.window.windows

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import io.github.composefluent.window.CaptionHitTest
import java.util.concurrent.CopyOnWriteArrayList

internal val LocalCaptionRegions = staticCompositionLocalOf<CaptionRegions?> { null }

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
