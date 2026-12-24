package io.github.composefluent.component

import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.composefluent.ExperimentalFluentApi
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class, ExperimentalFluentApi::class)
class ControlPerformanceTest {
    @Test
    fun repeatsBelongToOnePressAndStopOnReleaseOrCancellation() = runBlocking {
        assertFailsWith<IllegalArgumentException> { ButtonRepeater(200, 0) }
        assertFailsWith<IllegalArgumentException> { ButtonRepeater(200, -1) }
        val repeater = ButtonRepeater(0, Long.MAX_VALUE)
        var clicks = 0
        val first = PressInteraction.Press(Offset.Zero)
        repeater.onPress(first)
        repeater.longClick(this) { clicks++ }
        repeater.onPress(PressInteraction.Release(first))
        val second = PressInteraction.Press(Offset.Zero)
        repeater.onPress(second)
        yield()
        assertEquals(1, clicks)

        repeater.longClick(this) { clicks++ }
        yield()
        repeater.onPress(PressInteraction.Cancel(second))
        assertEquals(3, clicks)
        repeater.longClick(this) { clicks++ } // Accessibility action without an active press.
        yield()
        assertEquals(4, clicks)
        assertTrue(coroutineContext.job.children.none { it.isActive })
    }

    @Test
    fun spectrumRetainsOpacityAndExactPositionWithoutAnRgbRoundTrip() {
        val state = ColorPickerState(Color.Black.copy(alpha = 0.4f))
        val alpha = state.color.alpha
        state.updateSpectrum(137.25f, 0.456f)
        assertEquals(HsvColor(137.25f, 0.456f, 1f, alpha), state.hsvColor)
        assertEquals(Color.hsv(137.25f, 0.456f, 1f, alpha), state.color)
        state.updateSpectrum(360f, 1f)
        assertEquals(0f, state.hsvColor.hue)
        assertEquals(Color.Red.copy(alpha = alpha), state.color)
        state.updateSpectrum(165f, 0f)
        assertEquals(0f, state.hsvColor.hue)
        assertEquals(Color.White.copy(alpha = alpha), state.color)
    }

    @Test
    fun indicatorAndBulletAnimateWithoutResizingTheirHosts() = withScene { scene, recomposer ->
        val active = mutableStateOf(false)
        var measurements = 0
        val probe = Modifier.layout { measurable, constraints ->
            measurements++
            val child = measurable.measure(constraints)
            layout(child.width, child.height) { child.place(0, 0) }
        }
        val style = RadioButtonStyle(
            Color.Black, Color.Blue, Color.White, 0.dp, Color.Red, SolidColor(Color.Green)
        )
        scene.setContent {
            Column {
                IndicatorOverlay(visible = active.value, modifier = probe, color = Color.Red)
                val dot = if (active.value) style.copy(dotSize = 8.dp) else style
                RadioButton(active.value, {}, probe, styles = RadioButtonStyleScheme(dot, dot, dot, dot))
            }
        }
        fun frame(ms: Int) = ImageBitmap(300, 300).also {
            recomposer.performFrame(1_000_000_000L + ms * 1_000_000L)
            scene.measureAndLayout()
            scene.draw(Canvas(it))
        }.toPixelMap()
        val initial = frame(0)
        assertEquals(Color.Transparent, initial[8, 1])
        assertEquals(Color.Black, initial[10, 13])
        active.value = true
        repeat(2) { frame(16) }
        val count = measurements
        val mid = frame(40)
        assertTrue(mid[8, 1].alpha > 0f)
        assertTrue(mid[0, 1].alpha < 0.5f)
        val end = frame(200)
        assertEquals(Color.Red, end[8, 1])
        assertEquals(Color.Red, end[10, 13])
        assertEquals(Color.Black, end[4, 13])
        assertEquals(count, measurements)
    }

    @Test
    fun standaloneIndicatorStillCollapsesWhenHidden() = withScene { scene, recomposer ->
        var width = -1
        val visible = mutableStateOf(false)
        scene.setContent {
            HorizontalIndicator(Modifier.onSizeChanged { width = it.width }, visible = visible.value)
        }
        var time = 1_000_000_000L
        fun settle() {
            repeat(4) {
                recomposer.performFrame(time)
                scene.measureAndLayout()
                time += 100_000_000L
            }
        }
        settle()
        assertEquals(0, width)
        visible.value = true
        settle()
        assertEquals(16, width)
        visible.value = false
        settle()
        assertEquals(0, width)
    }

    @Test
    fun ratingUsesCurrentGeometryAndStepModeInBothDirections() = withScene { scene, recomposer ->
        val rtl = mutableStateOf(false)
        val discrete = mutableStateOf(true)
        val count = mutableStateOf(5)
        val changes = mutableListOf<Float>()
        var bounds = Rect.Zero
        scene.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides if (rtl.value) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                RatingControl(
                    value = 1f,
                    onValueChanged = { changes.add(it) },
                    modifier = Modifier.onGloballyPositioned { bounds = it.boundsInRoot() },
                    maxRating = count.value,
                    stepValue = discrete.value
                )
            }
        }
        var time = 1_000_000_000L
        fun click(x: Float) {
            recomposer.performFrame(time)
            time += 16_000_000L
            scene.measureAndLayout()
            val point = Offset(if (rtl.value) bounds.right - x else bounds.left + x, bounds.center.y)
            scene.sendPointerEvent(PointerEventType.Move, point)
            scene.sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
        }
        click(28f)
        discrete.value = false
        click(28f)
        rtl.value = true
        count.value = 3
        click(48f)
        click(18f)
        assertEquals(listOf(2f, 1.5f, 2.5f, 1f), changes)
    }

    @Test
    fun multilineInfoBarReusesIconWidthDuringIntrinsicMeasurement() = withScene { scene, recomposer ->
        var intrinsicQueries = 0
        val icon = object : MeasurePolicy {
            override fun IntrinsicMeasureScope.minIntrinsicWidth(
                measurables: List<IntrinsicMeasurable>, height: Int
            ): Int {
                intrinsicQueries++
                return 16
            }

            override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints) =
                layout(16, 16) {}
        }
        scene.setContent {
            InfoBar(
                modifier = Modifier.height(IntrinsicSize.Max),
                title = { Box(Modifier.size(40.dp)) },
                message = { Box(Modifier.size(12.dp)) },
                icon = { Layout(content = {}, measurePolicy = icon) }
            )
        }
        recomposer.performFrame(1_000_000_000L)
        scene.measureAndLayout()
        // One query for the intrinsic pass and one for the actual layout.
        assertEquals(2, intrinsicQueries)
    }
}
