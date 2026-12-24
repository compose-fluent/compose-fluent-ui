package io.github.composefluent.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class TabRowLayoutTest {
    @Test
    fun restoringTheWidthRemovesBothArrowsInEitherDirection() {
        for (direction in LayoutDirection.entries) withScene { scene, recomposer ->
            val width = mutableIntStateOf(250)
            lateinit var list: LazyListState
            scene.setContent {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    list = rememberLazyListState()
                    TabRow(state = list, modifier = Modifier.width(width.intValue.dp), selectedKey = { 2 }) {
                        items(4, key = { it }) { index ->
                            TabItem(
                                selected = index == 2,
                                onSelectedChanged = {},
                                modifier = Modifier.width(50.dp),
                                text = { Box(Modifier.size(10.dp)) }
                            )
                        }
                    }
                }
            }
            var frame = 0L
            fun resize(to: Int) {
                width.intValue = to
                val widths = mutableSetOf<Int>()
                repeat(40) {
                    recomposer.performFrame(++frame * 16_000_000L)
                    scene.measureAndLayout()
                    widths.add(list.layoutInfo.viewportSize.width)
                }
                // The list can measure the available space and the final inset, never an
                // intermediate width on each frame of either arrow animation.
                assertTrue(widths.size <= 2, "Unexpected viewport widths $widths")
            }
            resize(250)
            assertFalse(list.canScrollForward)
            val original = list.layoutInfo.viewportSize.width
            resize(190)
            assertTrue(list.canScrollForward)
            assertEquals(102, list.layoutInfo.viewportSize.width) // 190 - 2 × (8 slot + 32 button + 4 gap)
            assertTrue(list.dispatchRawDelta(300f) > 0f)
            resize(250)
            assertFalse(list.canScrollForward || list.canScrollBackward)
            assertEquals(original, list.layoutInfo.viewportSize.width)
            assertEquals(4, list.layoutInfo.visibleItemsInfo.size)
            assertEquals(0, list.firstVisibleItemIndex)
            assertEquals(0, list.firstVisibleItemScrollOffset)
        }
    }

    @Test
    fun selectedBorderGapTracksTheInsetListInEitherDirection() {
        for (direction in LayoutDirection.entries) withScene { scene, recomposer ->
            val selection = mutableIntStateOf(0)
            val centers = mutableMapOf<Int, Int>()
            lateinit var list: LazyListState
            scene.setContent {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    list = rememberLazyListState()
                    TabRow(
                        state = list,
                        selectedKey = { selection.intValue },
                        modifier = Modifier.width(220.dp),
                        header = { Box(Modifier.size(30.dp)) },
                        footer = { Box(Modifier.size(10.dp)) },
                        borderColor = Color.Red
                    ) {
                        items(4, key = { it }) { index ->
                            Box(Modifier.size(60.dp, 32.dp).onGloballyPositioned {
                                centers[index] = it.positionInRoot().x.toInt() + it.size.width / 2
                            })
                        }
                    }
                }
            }
            var frame = 0L
            for (selected in 0..1) {
                selection.intValue = selected
                repeat(40) {
                    recomposer.performFrame(++frame * 16_000_000L)
                    scene.measureAndLayout()
                }
                val image = ImageBitmap(300, 300)
                scene.draw(Canvas(image))
                val pixels = image.toPixelMap()
                assertEquals(0f, pixels[centers.getValue(selected), 31].alpha, "$direction, tab $selected")
                assertTrue(pixels[centers.getValue(1 - selected), 31].alpha > 0f, "$direction, tab $selected")
            }
            val oldCenter = centers.getValue(1)
            assertEquals(45f, list.dispatchRawDelta(45f))
            recomposer.performFrame(++frame * 16_000_000L)
            scene.measureAndLayout()
            val image = ImageBitmap(300, 300)
            scene.draw(Canvas(image))
            val pixels = image.toPixelMap()
            assertEquals(0f, pixels[centers.getValue(1), 31].alpha, "$direction after scrolling")
            assertTrue(pixels[oldCenter, 31].alpha > 0f, "$direction after scrolling")
        }
    }

    @Test
    fun narrowVariableTabsStayLazyAndAccountForBothSlotsAndContentChanges() = withScene { scene, recomposer ->
        val count = mutableIntStateOf(10_000)
        val header = mutableIntStateOf(60)
        val extra = mutableIntStateOf(0)
        val composed = mutableSetOf<Int>()
        lateinit var list: LazyListState
        scene.setContent {
            list = rememberLazyListState()
            TabRow(
                selectedKey = { 0 },
                state = list,
                modifier = Modifier.width(280.dp),
                header = { Box(Modifier.size(header.intValue.dp, 20.dp)) },
                footer = { Box(Modifier.size(32.dp, 20.dp)) }
            ) {
                items(count.intValue, key = { it }) { index ->
                    composed += index
                    val size = 19 + 2 * (index % 2) + if (index == 6) extra.intValue else 0
                    Box(Modifier.size(size.dp, 30.dp))
                }
            }
        }
        var frame = 0L
        fun checkOverflow(expected: Boolean) {
            repeat(30) {
                recomposer.performFrame(++frame * 16_000_000L)
                scene.measureAndLayout()
            }
            assertEquals(expected, list.canScrollBackward || list.canScrollForward)
            if (!expected) assertEquals(count.intValue, list.layoutInfo.visibleItemsInfo.size)
        }
        checkOverflow(true)
        assertTrue(composed.size < 30)
        count.intValue = 10
        checkOverflow(true)
        // 200 px of tabs + 8 px of list padding exactly fit once the header shrinks.
        header.intValue = 40
        checkOverflow(false)
        extra.intValue = 1
        checkOverflow(true)
        extra.intValue = 0
        checkOverflow(false)
        // The last partially visible tab shrinks while the available width also changes.
        // Both changes are needed for the tabs to fit.
        extra.intValue = 2
        checkOverflow(true)
        assertEquals(6, list.layoutInfo.visibleItemsInfo.last().index)
        header.intValue = 39
        extra.intValue = 1
        checkOverflow(false)
        count.intValue = 11
        checkOverflow(true)
        count.intValue = 10
        checkOverflow(false)
    }
}
