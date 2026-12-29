package io.github.composefluent.component

import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.scheme.collectVisualInteractions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class, ExperimentalFluentApi::class)
class ProgressAndScrollbarTest {
    @Test
    fun transparentColorsAndExplicitPauseStopTheClockWithoutChangingSize() {
        for (ring in listOf(true, false)) withScene { scene, recomposer ->
            val transparent = mutableStateOf(false)
            val active = mutableStateOf(false)
            val canvas = Canvas(ImageBitmap(300, 300))
            var size = IntSize.Zero
            scene.setContent {
                Box(Modifier.graphicsLayer { alpha = if (active.value) 1f else 0f }) {
                    val color = if (transparent.value) Color.Transparent else Color.Red
                    val modifier = Modifier.onSizeChanged { size = it }
                    if (ring) ProgressRing(active = active.value, modifier = modifier, color = color)
                    else ProgressBar(active = active.value, modifier = modifier, color = color)
                }
            }
            var t = 0L
            fun frames(count: Int): Int {
                var drawn = 0
                repeat(count) {
                    recomposer.performFrame(++t * 16_000_000L)
                    scene.measureAndLayout()
                    if (scene.hasPendingDraw) {
                        scene.draw(canvas)
                        drawn++
                    }
                }
                return drawn
            }
            frames(8)
            val initialSize = size
            assertTrue(initialSize.width > 0 && initialSize.height > 0)
            fun check(running: Boolean) {
                frames(8)
                assertEquals(running, frames(12) > 0)
                if (!running) assertFalse(recomposer.hasPendingWork())
                assertEquals(initialSize, size)
            }
            check(false)
            active.value = true
            check(true)
            transparent.value = true
            check(false)
            active.value = false
            transparent.value = false
            check(false)
            active.value = true
            check(true)
        }
    }

    @Test
    fun clippedProgressStopsRequestingFramesAndRestartsWhenPartlyVisible() {
        for (ring in listOf(true, false)) withScene { scene, recomposer ->
            val y = mutableStateOf(0)
            val canvas = Canvas(ImageBitmap(300, 300))
            scene.setContent {
                Box(Modifier.size(160.dp, 80.dp).clipToBounds()) {
                    Box(Modifier.offset(y = y.value.dp)) {
                        if (ring) ProgressRing() else ProgressBar()
                    }
                }
            }
            var time = 0L
            fun frames(count: Int): Int {
                var draws = 0
                repeat(count) {
                    recomposer.performFrame(++time * 16_000_000L)
                    scene.measureAndLayout()
                    if (scene.hasPendingDraw) {
                        scene.draw(canvas)
                        draws++
                    }
                }
                return draws
            }
            frames(8)
            assertTrue(frames(10) > 0)
            for (hidden in listOf(90, 420)) {
                y.value = hidden
                frames(8)
                assertEquals(0, frames(20))
                assertFalse(recomposer.hasPendingWork())
                y.value = 79
                frames(8)
                assertTrue(frames(10) > 0)
            }
        }
    }

    @Test
    fun pausedAnimationResumesAtItsPreviousPhase() = withScene { scene, recomposer ->
        val y = mutableStateOf(0)
        val canvas = Canvas(ImageBitmap(300, 300))
        var phase = 0f
        scene.setContent {
            IndeterminateProgressCanvas(Modifier.offset(y = y.value.dp).size(24.dp)) { phase = it }
        }
        var time = 0L
        fun frames(count: Int) = repeat(count) {
            recomposer.performFrame(++time * 16_000_000L)
            scene.measureAndLayout()
            scene.draw(canvas)
        }
        frames(25)
        val before = phase
        assertTrue(before > 0.05f)
        y.value = 420
        frames(60)
        y.value = 0
        frames(3)
        assertTrue(phase in before..(before + 0.06f), "Phase changed from $before to $phase")
        frames(10)
        assertTrue(phase > before + 0.06f)
    }

    @Test
    fun zeroAnimationScaleStillShowsTheHalfRing() = withScene(object : MotionDurationScale {
        override val scaleFactor = 0f
    }) { scene, recomposer ->
        val active = mutableStateOf(true)
        scene.setContent {
            ProgressRing(active = active.value, size = 48.dp, width = 4.dp, color = Color.Red)
        }
        var time = 0L
        for (running in listOf(true, false, true)) {
            active.value = running
            repeat(12) {
                recomposer.performFrame(++time * 16_000_000L)
                scene.measureAndLayout()
            }
            val image = ImageBitmap(300, 300)
            scene.draw(Canvas(image))
            val pixels = image.toPixelMap()
            assertTrue(pixels[1, 24].alpha > 0.5f)
            assertTrue(pixels[46, 24].alpha < 0.5f)
        }
    }

    private class Adapter(override val contentSize: Double) : ScrollbarAdapter {
        override val viewportSize = 100.0
        override var scrollOffset = 0.0
        override suspend fun scrollTo(scrollOffset: Double) {
            this.scrollOffset = scrollOffset
        }
    }

    @Test
    fun replacingTheAdapterDuringOverlappingInteractionsUsesTheNewExtent() = withScene { scene, recomposer ->
        val source = MutableInteractionSource()
        val adapter = mutableStateOf(Adapter(300.0))
        val drag = DragInteraction.Start()
        val press = PressInteraction.Press(Offset.Zero)
        val focus = FocusInteraction.Focus()
        var highlighted = false
        scene.setContent {
            val engaged = source.collectVisualInteractions().isPressedOrFocusedOrDragged
            highlighted = rememberScrollbarHighlight(adapter.value, engaged).value
        }
        var time = 0L
        fun check(expected: Boolean) {
            repeat(3) {
                recomposer.performFrame(++time * 16_000_000L)
                scene.measureAndLayout()
            }
            assertEquals(expected, highlighted)
        }
        check(false)
        source.tryEmit(drag)
        check(true)
        adapter.value = Adapter(100.0)
        check(false)
        adapter.value = Adapter(200.0)
        check(true)
        source.tryEmit(press)
        source.tryEmit(DragInteraction.Cancel(drag))
        check(true)
        source.tryEmit(focus)
        source.tryEmit(PressInteraction.Release(press))
        check(true)
        source.tryEmit(FocusInteraction.Unfocus(focus))
        check(false)
    }

    @Test
    fun fadedArrowRetainsItsSlotAndOnlyRespondsWhileVisible() = withScene { scene, recomposer ->
        val adapter = Adapter(400.0)
        val visible = mutableStateOf(false)
        var size = IntSize.Zero
        scene.setContent {
            ScrollbarIndicator(adapter, true, Modifier.onSizeChanged { size = it }, visible = visible.value)
        }
        var time = 0L
        fun clickAfterFade() {
            repeat(24) {
                recomposer.performFrame(++time * 16_000_000L)
                scene.measureAndLayout()
            }
            assertEquals(IntSize(12, 16), size)
            val pt = Offset(6f, 8f)
            scene.sendPointerEvent(PointerEventType.Move, pt)
            scene.sendPointerEvent(PointerEventType.Press, pt, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, pt, button = PointerButton.Primary)
            recomposer.performFrame(++time * 16_000_000L)
        }
        clickAfterFade()
        assertEquals(0.0, adapter.scrollOffset)
        visible.value = true
        clickAfterFade()
        val after = adapter.scrollOffset
        assertTrue(after > 0.0)
        visible.value = false
        clickAfterFade()
        assertEquals(after, adapter.scrollOffset)
    }
}
