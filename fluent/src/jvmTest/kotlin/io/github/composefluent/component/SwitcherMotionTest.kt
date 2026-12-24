package io.github.composefluent.component

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class SwitcherMotionTest {
    @Test
    fun rtlReleaseContinuesFromTheDraggedPositionOnBothSidesOfTheMidpoint() = withScene { scene, recomposer ->
        val checked = mutableStateOf(false)
        // Keep the knob size constant to isolate translation from the press animation.
        val style = SwitcherStyle(
            fillColor = Color.Black,
            labelColor = Color.White,
            controlColor = Color.Red,
            controlSize = DpSize(14.dp, 14.dp),
            borderBrush = SolidColor(Color.Transparent)
        )
        val styles = SwitcherStyleScheme(style, style, style, style)
        scene.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Switcher(checked.value, { checked.value = it }, styles = styles)
            }
        }
        var time = 1_000_000_000L
        fun knobLeft(ms: Int = 0): Int {
            time += ms * 1_000_000L
            recomposer.performFrame(time)
            scene.measureAndLayout()
            val image = ImageBitmap(300, 300)
            scene.draw(Canvas(image))
            val pixels = image.toPixelMap()
            return (0..39).first { pixels[it, 20].red > 0.5f }
        }
        fun dragFromOff(distance: Int, expectedChecked: Boolean) {
            val start = Offset(30f, 20f)
            val end = Offset(30f - distance, 20f)
            scene.sendPointerEvent(PointerEventType.Move, start)
            scene.sendPointerEvent(PointerEventType.Press, start, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Move, end)
            val releasedAt = knobLeft(16)
            assertEquals(23 - distance, releasedAt)
            scene.sendPointerEvent(PointerEventType.Release, end, button = PointerButton.Primary)
            assertEquals(expectedChecked, checked.value)
            assertEquals(releasedAt, knobLeft())
            knobLeft()
            val target = if (expectedChecked) 3 else 23
            val moving = knobLeft(32)
            assertTrue(moving > minOf(releasedAt, target) && moving < maxOf(releasedAt, target))
            assertEquals(target, knobLeft(400))
        }
        assertEquals(23, knobLeft())
        dragFromOff(distance = 8, expectedChecked = false)
        dragFromOff(distance = 12, expectedChecked = true)
        checked.value = false
        knobLeft()
        knobLeft()
        assertEquals(23, knobLeft(400))

        // Even when the full gesture occurs between frames, the knob must settle back.
        val start = Offset(30f, 20f)
        val end = Offset(22f, 20f)
        scene.sendPointerEvent(PointerEventType.Press, start, button = PointerButton.Primary)
        scene.sendPointerEvent(PointerEventType.Move, end)
        scene.sendPointerEvent(PointerEventType.Release, end, button = PointerButton.Primary)
        assertEquals(false, checked.value)
        knobLeft()
        knobLeft()
        assertEquals(23, knobLeft(400))
    }
}
