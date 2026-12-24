package io.github.composefluent.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class SwitcherInteractionTest {
    @Test
    fun headerIsOutsideHitAreaAndBothLabelsReserveSpace() = withScene { scene, recomposer ->
        val checked = mutableStateOf(false)
        val changes = mutableListOf<Boolean>()
        var size = IntSize.Zero
        scene.setContent {
            Switcher(
                checked = checked.value,
                onCheckStateChange = {
                    changes.add(it)
                    checked.value = it
                },
                modifier = Modifier.onSizeChanged { size = it },
                header = { Box(Modifier.size(10.dp)) },
                offContent = { Box(Modifier.size(12.dp)) },
                onContent = { Box(Modifier.size(48.dp, 20.dp)) }
            )
        }
        fun click(point: Offset) {
            scene.sendPointerEvent(PointerEventType.Move, point)
            scene.sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
        }
        recomposer.performFrame(1_000_000_000L)
        scene.measureAndLayout()
        assertEquals(IntSize(100, 54), size)
        click(Offset(5f, 5f))
        assertEquals(emptyList(), changes)
        click(Offset(10f, 18f)) // In the row's padding above the track.
        assertEquals(listOf(true), changes)
        recomposer.performFrame(1_016_000_000L)
        scene.measureAndLayout()
        assertEquals(IntSize(100, 54), size)
        click(Offset(95f, 34f))
        assertEquals(listOf(true, false), changes)
    }

    @Test
    fun hiddenLabelReleasesItsEffectsAndRetainsItsMeasuredSize() = withScene { scene, recomposer ->
        val checked = mutableStateOf(false)
        val width = mutableStateOf(112.dp)
        var measured = IntSize.Zero
        val active = mutableSetOf<Boolean>()
        @Composable
        fun label(on: Boolean) {
            DisposableEffect(on) {
                active.add(on)
                onDispose { active.remove(on) }
            }
            Box(Modifier.size(if (on) 76.dp else 12.dp, 20.dp))
        }
        scene.setContent {
            Box(Modifier.width(width.value).height(IntrinsicSize.Max)) {
                Switcher(
                    checked.value, { checked.value = it },
                    modifier = Modifier.onSizeChanged { measured = it },
                    onContent = { label(true) },
                    offContent = { label(false) }
                )
            }
        }
        var time = 1_000_000_000L
        fun verify(expectedWidth: Int) {
            repeat(5) {
                recomposer.performFrame(time)
                time += 16_000_000L
                scene.measureAndLayout()
            }
            assertEquals(setOf(checked.value), active)
            assertEquals(IntSize(expectedWidth, 40), measured)
        }
        verify(112)
        width.value = 180.dp
        verify(128)
        checked.value = true
        verify(128)
        checked.value = false
        verify(128)
        width.value = 90.dp
        verify(90)
    }

    @Test
    fun continuousResizeMeasuresHiddenLabelWithoutRestartingItsEffectsEveryFrame() = withScene { scene, recomposer ->
        val width = mutableStateOf(180.dp)
        var starts = 0
        var stops = 0
        var measured = IntSize.Zero
        scene.setContent {
            Box(Modifier.width(width.value)) {
                Switcher(
                    false, {},
                    modifier = Modifier.onSizeChanged { measured = it },
                    onContent = {
                        DisposableEffect(Unit) {
                            starts++
                            onDispose { stops++ }
                        }
                        Box(Modifier.size(150.dp, 20.dp))
                    },
                    offContent = { Box(Modifier.size(20.dp)) }
                )
            }
        }
        var time = 1_000_000_000L
        fun frame() {
            recomposer.performFrame(time)
            time += 16_000_000L
            scene.measureAndLayout()
        }
        repeat(5) { frame() }
        assertEquals(1, starts)
        assertEquals(starts, stops)
        repeat(80) {
            width.value = (181 + it).dp
            frame()
        }
        repeat(5) { frame() }
        assertEquals(IntSize(202, 40), measured)
        assertEquals(2, starts)
        assertEquals(starts, stops)
    }

    @Test
    fun spaceTogglesOnReleaseAndEnterDoesNotToggle() = withScene { scene, recomposer ->
        val requester = FocusRequester()
        val changes = mutableListOf<Boolean>()
        scene.setContent {
            Switcher(false, changes::add, modifier = Modifier.focusRequester(requester))
        }
        recomposer.performFrame(1_000_000_000L)
        scene.measureAndLayout()
        requester.requestFocus()
        for (key in listOf(Key.Enter, Key.NumPadEnter)) {
            scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
            scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
        }
        scene.sendKeyEvent(KeyEvent(Key.Spacebar, KeyEventType.KeyDown))
        assertEquals(emptyList(), changes)
        scene.sendKeyEvent(KeyEvent(Key.Spacebar, KeyEventType.KeyUp))
        assertEquals(listOf(true), changes)
    }

    @Test
    fun knobContinuesMovingAfterTrackCrossfade() = withScene { scene, recomposer ->
        val checked = mutableStateOf(false)
        scene.setContent {
            val style = SwitcherStyle(
                fillColor = if (checked.value) Color.Blue else Color.Red,
                labelColor = Color.White,
                controlColor = Color.White,
                controlSize = DpSize(12.dp, 12.dp),
                borderBrush = SolidColor(Color.Transparent)
            )
            Switcher(
                checked.value, { checked.value = it },
                styles = SwitcherStyleScheme(style, style, style, style)
            )
        }
        var time = 1_000_000_000L
        fun frame(ms: Int = 0): ImageBitmap {
            time += ms * 1_000_000L
            recomposer.performFrame(time)
            scene.measureAndLayout()
            return ImageBitmap(300, 300).also { scene.draw(Canvas(it)) }
        }
        repeat(2) { frame() }
        checked.value = true
        repeat(2) { frame() }
        val mid = frame(42).toPixelMap()[20, 12]
        assertTrue(mid.red > 0f && mid.blue > 0f && mid.alpha < 1f, "Track layers at 42 ms: $mid")
        val afterFade = frame(42).toPixelMap()
        assertEquals(Color.Blue, afterFade[20, 12])
        val movingLeft = (0..39).first { afterFade[it, 20].green > 0.5f }
        assertTrue(movingLeft in 18..23, "Left edge of the moving knob: $movingLeft")
        val settled = frame(300).toPixelMap()
        assertEquals(24, (0..39).first { settled[it, 20].green > 0.5f })
    }
}
