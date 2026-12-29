package io.github.composefluent.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import kotlin.math.max

@OptIn(ExperimentalComposeUiApi::class)
@Composable
actual fun rememberFlyoutCalculateMaxHeight(padding: Dp): (anchorCoordinates: LayoutCoordinates) -> Int {
    val windowInfo = LocalWindowInfo.current
    val verticalMarginInPx = with(LocalDensity.current) { padding.roundToPx() }
    return remember(windowInfo, verticalMarginInPx) {
        {
            val boundsInWindow = it.boundsInWindow()
            val heightBelow = windowInfo.containerSize.height - boundsInWindow.bottom
            (max(boundsInWindow.top, heightBelow).toInt() - verticalMarginInPx).coerceAtLeast(0)
        }
    }
}
