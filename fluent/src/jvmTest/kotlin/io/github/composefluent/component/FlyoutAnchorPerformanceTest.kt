package io.github.composefluent.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.composefluent.ExperimentalFluentApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalFluentApi::class, InternalComposeUiApi::class)
class FlyoutAnchorPerformanceTest {
    @Test
    fun closedAnchorsSkipWindowQueriesAndReopenAtLatestPosition() = withScene { scene, recomposer ->
        val top = mutableIntStateOf(10)
        val windowHeight = mutableIntStateOf(250)
        val expanded = mutableStateOf(false)
        val matchWidth = mutableStateOf(true)
        var queries = 0
        val measurements = mutableListOf<IntSize>()
        val scope = FlyoutAnchorScopeImpl {
            queries++
            windowHeight.intValue - it.positionInWindow().y.toInt() - it.size.height
        }
        scene.setContent {
            with(scope) {
                Box(Modifier.offset(y = top.intValue.dp).size(100.dp, 30.dp).flyoutAnchor())
                if (expanded.value) {
                    Box(Modifier.flyoutSize(matchWidth.value).onSizeChanged { measurements += it }.fillMaxSize())
                }
            }
        }
        var frame = 0L
        fun settle() = repeat(3) {
            recomposer.performFrame(++frame * 16_000_000L)
            scene.measureAndLayout()
        }
        settle()
        top.intValue = 40
        settle()
        assertEquals(0, queries)

        expanded.value = true
        settle()
        assertEquals(IntSize(100, 180), measurements.first())
        assertTrue(queries > 0)
        windowHeight.intValue = 225
        settle()
        assertEquals(IntSize(100, 155), measurements.last())
        top.intValue = 60
        matchWidth.value = false
        settle()
        assertEquals(IntSize(300, 135), measurements.last())

        expanded.value = false
        settle()
        val previous = queries
        top.intValue = 80
        windowHeight.intValue = 200
        settle()
        assertEquals(previous, queries)
        measurements.clear()
        expanded.value = true
        settle()
        assertEquals(IntSize(300, 90), measurements.first())
    }
}
