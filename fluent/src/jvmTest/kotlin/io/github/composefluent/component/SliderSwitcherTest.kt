package io.github.composefluent.component

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@OptIn(InternalComposeUiApi::class)
class SliderSwitcherTest {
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
        gesture(10f, 26f)
        gesture(30f, 5f)
        gesture(10f, 10f)
        assertEquals(listOf(true, false, true), changes)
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
}
