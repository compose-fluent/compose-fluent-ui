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
            val knob = (0..39).filter { pixels[it, 10].red > 0.5f }
            return knob.first()..knob.last()
        }
        fun settle(): IntRange {
            frame()
            frame()
            return frame(250)
        }
        assertEquals(4..15, settle())
        val start = Offset(10f, 10f)
        val middle = Offset(20f, 10f)
        scene.sendPointerEvent(PointerEventType.Move, start)
        assertEquals(3..16, settle())
        scene.sendPointerEvent(PointerEventType.Press, start, button = PointerButton.Primary)
        assertEquals(3..19, settle())
        scene.sendPointerEvent(PointerEventType.Move, middle)
        assertEquals(13..29, frame())
        scene.sendPointerEvent(PointerEventType.Release, middle, button = PointerButton.Primary)
        assertEquals(23..36, settle())
        val end = Offset(30f, 10f)
        scene.sendPointerEvent(PointerEventType.Press, end, button = PointerButton.Primary)
        assertEquals(20..36, settle())
        scene.sendPointerEvent(PointerEventType.Move, Offset(24f, 10f))
        assertEquals(14..30, frame())
        scene.sendPointerEvent(PointerEventType.Release, Offset(24f, 10f), button = PointerButton.Primary)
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
            val start = Offset(from, 10f)
            val end = Offset(to, 10f)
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
    fun sliderPreservesGrabOffsetAndSnapsDuringDrag() = withScene { scene, recomposer ->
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
        assertEquals(emptyList(), changes)
        scene.sendPointerEvent(PointerEventType.Move, Offset(33f, 16f))
        assertEquals(listOf(25f), changes)
        assertEquals(0.25f, state.rawFraction)
        scene.sendPointerEvent(PointerEventType.Release, Offset(33f, 16f), button = PointerButton.Primary)
        assertFalse(state.isDragging)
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
