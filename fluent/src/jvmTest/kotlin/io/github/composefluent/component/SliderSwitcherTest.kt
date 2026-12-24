package io.github.composefluent.component

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@OptIn(InternalComposeUiApi::class)
class SliderSwitcherTest {
    @Test
    fun pressedKnobStretchesInwardAndTracksPointerInBothDirections() = withScene { scene, recomposer ->
        val checked = mutableStateOf(false)
        val style = SwitcherStyle(
            fillColor = Color.Black,
            labelColor = Color.White,
            controlColor = Color.Red,
            controlSize = DpSize(12.dp, 12.dp),
            borderBrush = SolidColor(Color.Transparent)
        )
        scene.setContent {
            Switcher(
                checked.value, { checked.value = it },
                styles = SwitcherDefaults.defaultSwitcherStyle(default = style)
            )
        }
        var time = 1_000_000_000L
        fun frame(ms: Int = 16): IntRange {
            time += ms * 1_000_000L
            recomposer.performFrame(time)
            scene.measureAndLayout()
            val image = ImageBitmap(300, 300)
            scene.draw(Canvas(image))
            val pixels = image.toPixelMap()
            val knob = (0..39).filter { pixels[it, 20].red > 0.5f }
            return knob.first()..knob.last()
        }
        fun settle(): IntRange {
            frame()
            frame()
            return frame(400)
        }
        assertEquals(4..15, settle())
        val start = Offset(10f, 20f)
        val middle = Offset(20f, 20f)
        scene.sendPointerEvent(PointerEventType.Move, start)
        assertEquals(3..16, settle())
        scene.sendPointerEvent(PointerEventType.Press, start, button = PointerButton.Primary)
        assertEquals(3..19, settle())
        scene.sendPointerEvent(PointerEventType.Move, middle)
        assertEquals(13..29, frame())
        scene.sendPointerEvent(PointerEventType.Release, middle, button = PointerButton.Primary)
        assertEquals(23..36, settle())
        val end = Offset(30f, 20f)
        scene.sendPointerEvent(PointerEventType.Press, end, button = PointerButton.Primary)
        assertEquals(20..36, settle())
        scene.sendPointerEvent(PointerEventType.Move, Offset(24f, 20f))
        assertEquals(14..30, frame())
        scene.sendPointerEvent(PointerEventType.Release, Offset(24f, 20f), button = PointerButton.Primary)
        assertEquals(23..36, settle())
    }

    @Test
    fun switchCommitsOnlyOnReleaseAndKeepsClicks() = withScene { scene, recomposer ->
        val checked = mutableStateOf(false)
        val changes = mutableListOf<Boolean>()
        scene.setContent {
            Switcher(checked.value, { checked.value = it; changes.add(it) })
        }
        var time = 1_000_000_000L
        fun gesture(from: Float, to: Float) {
            recomposer.performFrame(time)
            time += 250_000_000L
            scene.measureAndLayout()
            val start = Offset(from, 20f)
            val end = Offset(to, 20f)
            val before = checked.value
            scene.sendPointerEvent(PointerEventType.Move, start)
            scene.sendPointerEvent(PointerEventType.Press, start, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Move, end)
            assertEquals(before, checked.value)
            scene.sendPointerEvent(PointerEventType.Release, end, button = PointerButton.Primary)
        }
        gesture(10f, 16f)
        assertEquals(emptyList(), changes)
        gesture(10f, 20f)
        gesture(30f, 20f)
        gesture(10f, 26f)
        gesture(30f, 5f)
        gesture(10f, 10f)
        assertEquals(listOf(true, false, true, false, true), changes)
    }

    @Test
    fun sliderPreservesGrabOffsetAndSnapsTheThumbOnlyOnRelease() = withScene { scene, recomposer ->
        val changes = mutableListOf<Float>()
        val finished = mutableListOf<Float>()
        val state = SliderState(steps = 3, valueRange = 0f..100f, onValueChangeFinished = finished::add)
        state.onValueChange = changes::add
        scene.setContent {
            BasicSlider(state, Modifier.width(120.dp), rail = {}, track = {}, thumb = {})
        }
        recomposer.performFrame(1_000_000_000L)
        scene.measureAndLayout()
        val start = Offset(18f, 16f)
        scene.sendPointerEvent(PointerEventType.Press, start, button = PointerButton.Primary)
        scene.sendPointerEvent(PointerEventType.Move, Offset(28f, 16f))
        assertEquals(0.10f, state.rawFraction)
        scene.sendPointerEvent(PointerEventType.Move, Offset(30.5f, 16f))
        assertEquals(0.125f, state.rawFraction)
        assertEquals(emptyList(), changes)
        scene.sendPointerEvent(PointerEventType.Move, Offset(33f, 16f))
        assertEquals(listOf(25f), changes)
        assertEquals(0.15f, state.rawFraction)
        scene.sendPointerEvent(PointerEventType.Release, Offset(33f, 16f), button = PointerButton.Primary)
        assertFalse(state.isDragging)
        assertEquals(0.25f, state.rawFraction)
        assertEquals(changes, finished)
    }

    @Test
    fun switchDragsFromCustomContentInRtl() = withScene { scene, recomposer ->
        val changes = mutableListOf<Boolean>()
        scene.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Switcher(
                    checked = false,
                    onCheckStateChange = { changes.add(it) },
                    modifier = Modifier.width(100.dp),
                    header = { Box(Modifier.size(10.dp)) },
                    offContent = { Box(Modifier.size(48.dp, 20.dp)) }
                )
            }
        }
        recomposer.performFrame(1_000_000_000L)
        scene.measureAndLayout()
        val start = Offset(30f, 28f)
        val end = Offset(14f, 28f)
        scene.sendPointerEvent(PointerEventType.Press, start, button = PointerButton.Primary)
        scene.sendPointerEvent(PointerEventType.Move, end)
        scene.sendPointerEvent(PointerEventType.Release, end, button = PointerButton.Primary)
        assertEquals(listOf(true), changes)
    }

    @Test
    fun verticalSliderIncreasesUpwardIndependentlyOfTicks() = withScene { scene, recomposer ->
        val state = SliderState(steps = 9, valueRange = 0f..100f)
        scene.setContent {
            Slider(state, Modifier.height(120.dp), orientation = Orientation.Vertical, tickSteps = 4)
        }
        recomposer.performFrame(1_000_000_000L)
        scene.measureAndLayout()
        scene.draw(Canvas(ImageBitmap(300, 300)))
        val start = Offset(16f, 110f)
        scene.sendPointerEvent(PointerEventType.Press, start, button = PointerButton.Primary)
        scene.sendPointerEvent(PointerEventType.Move, Offset(16f, 60f))
        assertEquals(50f, state.value)
        scene.sendPointerEvent(PointerEventType.Move, Offset(16f, 0f))
        scene.sendPointerEvent(PointerEventType.Release, Offset(16f, 0f), button = PointerButton.Primary)
        assertEquals(100f, state.value)
    }

    @Test
    fun sliderKeyboardCommitsOncePerChange() = withScene { scene, recomposer ->
        val requester = FocusRequester()
        val finished = mutableListOf<Float>()
        val state = SliderState(steps = 3, valueRange = 0f..100f, onValueChangeFinished = finished::add)
        scene.setContent {
            Slider(state, Modifier.focusRequester(requester))
        }
        recomposer.performFrame(1_000_000_000L)
        scene.measureAndLayout()
        requester.requestFocus()
        for (key in listOf(Key.DirectionRight, Key.DirectionUp, Key.MoveEnd, Key.MoveEnd, Key.MoveHome)) {
            scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
            scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
        }
        assertEquals(listOf(25f, 50f, 100f, 0f), finished)
        recomposer.performFrame(1_016_000_000L)
        scene.measureAndLayout()
        scene.draw(Canvas(ImageBitmap(300, 300)))
    }

    @Test
    fun sliderThumbKeepsDesignDiametersAndEndpointCenters() = withScene { scene, recomposer ->
        val state = SliderState(valueRange = 0f..100f)
        scene.setContent {
            BasicSlider(state, Modifier.width(120.dp), rail = {}, track = {}) {
                SliderDefaults.Thumb(
                    state = it,
                    color = Color.Red,
                    draggingColor = Color.Red,
                    ringColor = Color.Black,
                    border = null,
                    label = {}
                )
            }
        }
        var time = 1_000_000_000L
        fun settledThumb(): IntRange {
            for (ms in listOf(16, 16, 260)) {
                time += ms * 1_000_000L
                recomposer.performFrame(time)
                scene.measureAndLayout()
            }
            val image = ImageBitmap(300, 300)
            scene.draw(Canvas(image))
            val pixels = image.toPixelMap()
            val inner = (0..119).filter { pixels[it, 16].red > 0.5f }
            return inner.first()..inner.last()
        }
        assertEquals(4..15, settledThumb())
        val start = Offset(10f, 16f)
        scene.sendPointerEvent(PointerEventType.Move, start)
        assertEquals(3..16, settledThumb())
        scene.sendPointerEvent(PointerEventType.Press, start, button = PointerButton.Primary)
        assertEquals(5..14, settledThumb())
        val end = Offset(110f, 16f)
        scene.sendPointerEvent(PointerEventType.Move, end)
        assertEquals(105..114, settledThumb())
        scene.sendPointerEvent(PointerEventType.Release, end, button = PointerButton.Primary)
        scene.sendPointerEvent(PointerEventType.Move, Offset(160f, 16f))
        assertEquals(104..115, settledThumb())
    }

    @Test
    fun reversedSliderUsesIndependentPointerAndKeyboardSteps() = withScene { scene, recomposer ->
        val state = SliderState(steps = 3, valueRange = 0f..100f)
        scene.setContent {
            Slider(state, Modifier.width(120.dp), isDirectionReversed = true, smallChange = 10f)
        }
        recomposer.performFrame(1_000_000_000L)
        scene.measureAndLayout()
        val position = Offset(36f, 16f)
        scene.sendPointerEvent(PointerEventType.Press, position, button = PointerButton.Primary)
        assertEquals(0.74f, state.rawFraction)
        scene.sendPointerEvent(PointerEventType.Release, position, button = PointerButton.Primary)
        assertEquals(75f, state.value)
        fun key(key: Key) {
            scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
            scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
        }
        key(Key.DirectionRight)
        assertEquals(60f, state.value)
        assertEquals("60", state.tooltipText())
        key(Key.DirectionDown)
        assertEquals(70f, state.value)
        key(Key.MoveHome)
        assertEquals(0f, state.value)
        key(Key.MoveEnd)
        assertEquals(100f, state.value)
    }

    @Test
    fun reversedVerticalSliderInRtlIncreasesDownAndRight() = withScene { scene, recomposer ->
        val state = SliderState(steps = 9, valueRange = 0f..100f)
        scene.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Slider(state, Modifier.height(120.dp), orientation = Orientation.Vertical, isDirectionReversed = true)
            }
        }
        recomposer.performFrame(1_000_000_000L)
        scene.measureAndLayout()
        val start = Offset(16f, 10f)
        val end = Offset(16f, 40f)
        scene.sendPointerEvent(PointerEventType.Press, start, button = PointerButton.Primary)
        scene.sendPointerEvent(PointerEventType.Move, end)
        scene.sendPointerEvent(PointerEventType.Release, end, button = PointerButton.Primary)
        assertEquals(30f, state.value)
        for (key in listOf(Key.DirectionRight, Key.DirectionDown)) {
            scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
            scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
        }
        assertEquals(50f, state.value)
    }

    @Test
    fun denseTicksSkipMarksWithoutChangingTheSnapInterval() = withScene { scene, recomposer ->
        val state = SliderState(steps = 99, valueRange = 0f..100f)
        scene.setContent {
            BasicSlider(
                state, Modifier.width(120.dp),
                rail = { SliderDefaults.Tick(Modifier, Color.Red, it, showTopTick = true) },
                track = {},
                thumb = {}
            )
        }
        recomposer.performFrame(1_000_000_000L)
        scene.measureAndLayout()
        val image = ImageBitmap(300, 300)
        scene.draw(Canvas(image))
        val pixels = image.toPixelMap()
        val marks = (1..119).filter { pixels[it, 8].alpha > 0f && pixels[it - 1, 8].alpha == 0f }
        assertEquals(6, marks.size)
        assertEquals(List(5) { 20 }, marks.zipWithNext { a, b -> b - a })
        for (index in 0..99) {
            assertEquals(index.toFloat(), state.snapToNearestTickValue(index + 0.5f))
        }
    }

    @Test
    fun keyboardCanLeaveBothFractionalAndPartialLastSteps() {
        val exact = SliderState(0.3f, valueRange = 0f..0.3f)
        assertEquals(0.2f, exact.increment(false, 0.1f))
        val partial = SliderState(100f, valueRange = 0f..100f)
        assertEquals(90f, partial.increment(false, 30f))
    }

    @Test
    fun sliderTooltipUsesStepPrecisionUpToFourPlaces() {
        assertEquals("0.50", SliderState(0.5f, steps = 3, valueRange = 0f..1f).tooltipText())
        assertEquals("0.3333", SliderState(1f / 3, steps = 2, valueRange = 0f..1f).tooltipText())
        assertEquals("-0.1235", SliderState(-0.123456f, valueRange = -1f..1f).tooltipText())
        assertEquals("0", SliderState(-0.000001f, valueRange = -1f..1f).tooltipText())
        assertEquals("90", SliderState(90f, steps = 99, valueRange = 0f..100f).tooltipText())
    }

    @Test
    fun keyboardTooltipFollowsThumbVisibilityInsideClippedParent() = withScene { scene, recomposer ->
        val requester = FocusRequester()
        val offset = mutableStateOf(0.dp)
        val state = SliderState(valueRange = 0f..1f)
        var visible = false
        scene.setContent {
            Box(Modifier.offset(y = 100.dp).size(200.dp, 40.dp).clipToBounds()) {
                Slider(state, Modifier.offset(y = offset.value).focusRequester(requester), tooltipContent = {
                    DisposableEffect(Unit) {
                        visible = true
                        onDispose { visible = false }
                    }
                    Box(Modifier.size(16.dp))
                })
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
        requester.requestFocus()
        render()
        assertEquals(true, visible)
        offset.value = (-60).dp
        render()
        assertFalse(visible)
        offset.value = 0.dp
        render()
        assertEquals(true, visible)
    }

    @Test
    fun progressActionsSnapClampAndIgnoreUnchangedValues() {
        val changes = mutableListOf<Float>()
        val state = SliderState(steps = 3, valueRange = 10f..30f)
        state.onValueChange = changes::add
        state.commitValue(16f)
        state.commitValue(17f)
        state.commitValue(45f)
        state.commitValue(Float.NaN)
        assertEquals(listOf(15f, 30f), changes)
    }

    @Test
    fun integerStepsKeepExactValuesAcrossTheRange() {
        val state = SliderState(steps = 99, valueRange = 0f..100f)
        for (index in 1..100) {
            state.commitValue(state.increment(true))
            assertEquals(index.toFloat(), state.value)
        }
    }
}
