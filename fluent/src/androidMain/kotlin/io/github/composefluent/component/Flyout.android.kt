package io.github.composefluent.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
actual fun rememberFlyoutCalculateMaxHeight(padding: Dp): (anchorCoordinates: LayoutCoordinates) -> Int {
    val config = LocalConfiguration.current
    val view = LocalView.current
    val verticalMargin = with(LocalDensity.current) { padding.roundToPx() }
    return remember(config, view, verticalMargin) {
        var cachedBounds: android.graphics.Rect? = null
        { coordinates: LayoutCoordinates ->
            val windowBounds = cachedBounds ?: android.graphics.Rect().also { cachedBounds = it }
            view.getWindowVisibleDisplayFrame(windowBounds)
            val top = coordinates.positionInWindow().y
            val bottom = top + coordinates.size.height
            val marginedWindowTop = windowBounds.top + verticalMargin
            val marginedWindowBottom = windowBounds.bottom - verticalMargin
            val availableHeight =
                if (top > windowBounds.bottom || bottom < windowBounds.top) {
                    marginedWindowBottom - marginedWindowTop
                } else {
                    val heightAbove = top - marginedWindowTop
                    val heightBelow = marginedWindowBottom - bottom
                    max(heightAbove, heightBelow).roundToInt()
                }

            max(availableHeight, 0)
        }
    }
}
