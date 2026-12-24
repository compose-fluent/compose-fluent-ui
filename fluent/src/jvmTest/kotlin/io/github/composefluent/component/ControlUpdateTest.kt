package io.github.composefluent.component

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import io.github.composefluent.ExperimentalFluentApi
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Delay
import kotlinx.coroutines.InternalCoroutinesApi
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.resume
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class, ExperimentalFluentApi::class)
class ControlUpdateTest {
    @Test
    fun heldButtonPicksUpNewIntervalWithoutReplayingThePress() = withScene { scene, recomposer ->
        val interaction = MutableInteractionSource()
        val interval = mutableStateOf(100L)
        lateinit var repeater: ButtonRepeater
        scene.setContent {
            repeater = rememberButtonRepeater(interaction, enabled = true, delay = 200, interval = interval.value)
        }
        recomposer.performFrame(16_000_000L)
        val press = PressInteraction.Press(Offset.Zero)
        val timer = RepeatTimer()
        val first = repeater
        var clicks = 0
        repeater.onPress(press)
        repeater.longClick(CoroutineScope(timer)) { clicks++ }
        timer.tick()
        assertEquals(listOf(200L, 100L), timer.delays)
        interval.value = 40L
        recomposer.performFrame(32_000_000L)
        assertSame(first, repeater)
        timer.tick()
        assertEquals(listOf(200L, 100L, 40L), timer.delays)
        assertEquals(3, clicks)
        repeater.onPress(PressInteraction.Release(press))
        assertTrue(timer.cancelled)
        assertFailsWith<IllegalArgumentException> { repeater.updateTiming(200, 0) }
    }

    @Test
    fun fieldKeepsFocusedEditsAndDoesNotReportRoundedExternalValues() = withScene { scene, recomposer ->
        val value = mutableStateOf(0.125f)
        val focused = mutableStateOf(false)
        val edits = mutableListOf<Float>()
        lateinit var field: TextFieldState
        scene.setContent {
            field = rememberColorTextFieldState(
                value = value.value,
                formatted = (value.value * 100).toInt().toString(),
                syncFromValue = !focused.value,
                parse = { it.toFloatOrNull()?.div(100f) },
                onValueChange = { edits.add(it) }
            )
        }
        var frame = 0L
        fun settle() = repeat(2) { recomposer.performFrame(++frame * 16_000_000L) }
        settle()
        val first = field
        for (input in listOf(0.235f, 0.456f, 0.675f)) {
            value.value = input
            settle()
            assertSame(first, field)
            assertEquals((input * 100).toInt().toString(), field.text.toString())
        }
        assertTrue(edits.isEmpty())
        focused.value = true
        settle()
        field.edit {
            replace(0, length, "075")
            selection = TextRange(3)
        }
        settle()
        assertEquals(listOf(0.75f), edits)
        value.value = 0.034f
        settle()
        assertEquals("075", field.text.toString())
        focused.value = false
        settle()
        assertEquals("3", field.text.toString())
        assertEquals(TextRange(1), field.selection)
        assertEquals(listOf(0.75f), edits)
    }

    @Test
    fun sliderBrushesChangeOnlyWhenTheirColorStopsChange() = withScene { scene, recomposer ->
        val state = ColorPickerState(Color.Cyan)
        lateinit var value: Brush
        lateinit var alpha: Brush
        scene.setContent {
            val hsv = state.hsvColor
            value = rememberValueGradient(hsv.hue, hsv.saturation)
            alpha = rememberAlphaGradient(state.color)
        }
        recomposer.performFrame(16_000_000L)
        val initialValue = value
        val initialAlpha = alpha
        state.updateHsvColor(alpha = 0.4f)
        recomposer.performFrame(32_000_000L)
        assertSame(initialValue, value)
        assertSame(initialAlpha, alpha)
        state.updateHsvColor(value = 0.5f)
        recomposer.performFrame(48_000_000L)
        assertSame(initialValue, value)
        assertNotSame(initialAlpha, alpha)
        state.updateHsvColor(hue = 30f)
        recomposer.performFrame(64_000_000L)
        assertNotSame(initialValue, value)
    }

    // Resume one delay at a time so the interval test never depends on wall clock timing.
    @OptIn(InternalCoroutinesApi::class)
    private class RepeatTimer : CoroutineDispatcher(), Delay {
        val delays = mutableListOf<Long>()
        private lateinit var pending: CancellableContinuation<Unit>
        val cancelled get() = pending.isCancelled

        override fun dispatch(context: CoroutineContext, block: Runnable) = block.run()

        override fun scheduleResumeAfterDelay(timeMillis: Long, continuation: CancellableContinuation<Unit>) {
            delays += timeMillis
            pending = continuation
        }

        fun tick() = pending.resume(Unit)
    }
}
