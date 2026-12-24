package io.github.composefluent.component

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertSame

@OptIn(InternalComposeUiApi::class)
class SliderPerformanceTest {
    @Test
    fun keyboardTooltipChecksCurrentClipAfterIdleMovement() = withScene { scene, recomposer ->
        val requester = FocusRequester()
        val offset = mutableStateOf(0.dp)
        val enabled = mutableStateOf(true)
        val state = SliderState(valueRange = 0f..1f)
        var openings = 0
        scene.setContent {
            Box(Modifier.offset(y = 100.dp).size(200.dp, 40.dp).clipToBounds()) {
                Slider(
                    state = state,
                    modifier = Modifier.offset(y = offset.value).focusRequester(requester),
                    enabled = enabled.value,
                    tooltipContent = {
                        DisposableEffect(Unit) {
                            openings++
                            onDispose {}
                        }
                        Box(Modifier.size(16.dp))
                    }
                )
            }
        }
        var time = 1_000_000_000L
        fun render() {
            repeat(4) {
                recomposer.performFrame(time)
                time += 16_000_000L
                scene.measureAndLayout()
                scene.draw(Canvas(ImageBitmap(300, 300)))
            }
        }
        render()
        offset.value = (-60).dp
        render()
        requester.requestFocus()
        render()
        assertEquals(0, openings)

        enabled.value = false
        render()
        offset.value = 0.dp
        render()
        assertEquals(0, openings)
        enabled.value = true
        render()
        requester.requestFocus()
        render()
        assertEquals(1, openings)
    }

    @Test
    fun trackFollowsPointerAndSnapsWithoutRemeasuring() = withScene { scene, recomposer ->
        val state = SliderState(steps = 3, valueRange = 0f..100f)
        var measurements = 0
        val probe = Modifier.layout { measurable, constraints ->
            measurements++
            val child = measurable.measure(constraints)
            layout(child.width, child.height) { child.place(0, 0) }
        }
        scene.setContent {
            BasicSlider(
                state, Modifier.width(120.dp),
                rail = {},
                track = { SliderDefaults.Track(it, probe, color = Color.Red, shape = RectangleShape) },
                thumb = {}
            )
        }
        var time = 1_000_000_000L
        fun checkFill(width: Int) {
            recomposer.performFrame(time)
            time += 16_000_000L
            scene.measureAndLayout()
            val image = ImageBitmap(300, 300)
            scene.draw(Canvas(image))
            val pixels = image.toPixelMap()
            assertEquals(Color.Red, pixels[width - 1, 14])
            assertEquals(Color.Red, pixels[width - 1, 17])
            assertEquals(Color.Transparent, pixels[width, 16])
            assertEquals(Color.Transparent, pixels[0, 18])
        }
        checkFill(10)
        scene.sendPointerEvent(PointerEventType.Press, Offset(10f, 16f), button = PointerButton.Primary)
        checkFill(10)
        val initial = measurements
        for (x in 11..25) {
            scene.sendPointerEvent(PointerEventType.Move, Offset(x.toFloat(), 16f))
            checkFill(x)
        }
        scene.sendPointerEvent(PointerEventType.Release, Offset(25f, 16f), button = PointerButton.Primary)
        checkFill(35)
        assertEquals(initial, measurements)
    }

    @Test
    fun trackStartsAtTheMinimumInEachDirection() = withScene { scene, recomposer ->
        val state = SliderState(0.25f, valueRange = 0f..1f)
        scene.setContent {
            Column {
                for (direction in listOf(LayoutDirection.Ltr, LayoutDirection.Rtl)) {
                    CompositionLocalProvider(LocalLayoutDirection provides direction) {
                        Slider(state, Modifier.width(120.dp))
                        Slider(state, Modifier.width(120.dp), isDirectionReversed = true)
                    }
                }
                Row {
                    Slider(state, Modifier.height(120.dp), orientation = Orientation.Vertical)
                    Slider(state, Modifier.height(120.dp), orientation = Orientation.Vertical, isDirectionReversed = true)
                }
            }
        }
        recomposer.performFrame(1_000_000_000L)
        scene.measureAndLayout()
        val image = ImageBitmap(300, 300)
        scene.draw(Canvas(image))
        val pixels = image.toPixelMap()
        val filled = pixels[10, 16]
        val empty = pixels[110, 16]
        assertNotEquals(empty, filled)
        for ((row, fromRight) in listOf(false, true, true, false).withIndex()) {
            val y = row * 32 + 16
            assertEquals(if (fromRight) empty else filled, pixels[10, y])
            assertEquals(if (fromRight) filled else empty, pixels[110, y])
        }
        assertEquals(empty, pixels[16, 128 + 10])
        assertEquals(filled, pixels[16, 128 + 110])
        assertEquals(filled, pixels[48, 128 + 10])
        assertEquals(empty, pixels[48, 128 + 110])
    }

    @Test
    fun largeStepCountsCanSnapWithoutBuildingTheFractionArray() {
        val large = SliderState(steps = Int.MAX_VALUE - 2, valueRange = 0f..100f)
        assertEquals(50f, large.snapToNearestTickValue(50f))
        assertEquals(100f, large.snapToNearestTickValue(100f))
        assertFailsWith<IllegalArgumentException> { SliderState(steps = Int.MAX_VALUE, valueRange = 0f..1f) }
        assertFailsWith<IllegalArgumentException> { SliderState(steps = -1, valueRange = 0f..1f) }

        val small = SliderState(steps = 3, valueRange = 0f..100f)
        assertContentEquals(floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f), small.stepFractions)
        assertSame(small.stepFractions, small.stepFractions)
    }
}
