package io.github.composefluent.component

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.composefluent.ExperimentalFluentApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class, ExperimentalFluentApi::class)
class LiteFilterTest {
    @Test
    fun lazyFiltersKeepFocusClearOfArrows() {
        checkFilter(lazy = true, rtl = false)
        checkFilter(lazy = true, rtl = true)
    }

    @Test
    fun rowFiltersKeepFocusClearOfArrows() {
        checkFilter(lazy = false, rtl = false)
        checkFilter(lazy = false, rtl = true)
    }

    private fun checkFilter(lazy: Boolean, rtl: Boolean) = withScene { scene, recomposer ->
        val width = mutableStateOf(200)
        val second = FocusRequester()
        val fifth = FocusRequester()
        val composed = mutableSetOf<Int>()
        val positions = mutableMapOf<Int, Float>()
        var origin = 0f
        @Composable
        fun filter(index: Int) {
            composed.add(index)
            val focus = when (index) {
                1 -> Modifier.focusRequester(second)
                4 -> Modifier.focusRequester(fifth)
                else -> Modifier
            }
            Box(
                focus.size(36.dp).background(Color.Red).focusable()
                    .onGloballyPositioned { positions[index] = it.positionInRoot().x }
            )
        }
        scene.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                val modifier = Modifier.width(width.value.dp).onGloballyPositioned { origin = it.positionInRoot().x }
                if (lazy) {
                    LazyLiteFilter(modifier) { items(1_000) { filter(it) } }
                } else {
                    LiteFilter(modifier) { repeat(10) { filter(it) } }
                }
            }
        }
        var time = 1_000_000_000L
        fun settle() {
            repeat(48) {
                recomposer.performFrame(time)
                time += 16_000_000L
                scene.measureAndLayout()
            }
        }
        fun pixel(logicalX: Int): Color {
            val image = ImageBitmap(300, 300)
            scene.draw(Canvas(image))
            return image.toPixelMap()[origin.toInt() + if (rtl) width.value - logicalX else logicalX, 20]
        }
        fun start(index: Int): Float {
            val x = positions.getValue(index) - origin
            return if (rtl) width.value - x - 36f else x
        }
        settle()
        if (lazy) assertTrue(composed.size < 20)
        assertEquals(Color.Red, pixel(10))
        assertNotEquals(Color.Red, pixel(170))
        // Item 4 initially fits in the full viewport but is covered by the next arrow.
        assertTrue(fifth.requestFocus())
        settle()
        assertTrue(start(4) in 43f..121f, "rtl=$rtl, fifth starts at ${start(4)}")
        assertNotEquals(Color.Red, pixel(10))
        assertTrue(second.requestFocus())
        settle()
        assertTrue(start(1) >= 39f, "rtl=$rtl, second starts at ${start(1)}")
        // Forward and backward buttons keep logical scroll direction in RTL.
        fun click(x: Int) {
            val point = Offset(origin + if (rtl) width.value - x.toFloat() else x.toFloat(), 20f)
            scene.sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
            settle()
        }
        click(182)
        assertTrue(start(4) < 120f)
        click(18)
        assertTrue(start(4) >= 159f)

        width.value = 80
        settle()
        assertEquals(Color.Red, pixel(10))
        assertEquals(Color.Red, pixel(64))
    }
}
