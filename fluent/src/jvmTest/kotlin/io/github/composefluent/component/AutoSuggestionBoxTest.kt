package io.github.composefluent.component

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.composefluent.ExperimentalFluentApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class, ExperimentalFluentApi::class)
class AutoSuggestionBoxTest {
    @Test
    fun openingTakesFocusButAnUpdatedCallbackDoesNotStealItBack() = withScene { scene, recomposer ->
        val expanded = mutableStateOf(true)
        val revision = mutableIntStateOf(0)
        val other = FocusRequester()
        var focused = ""
        scene.setContent {
            val current = revision.intValue
            Column {
                AutoSuggestionBox(expanded.value, onExpandedChange = {
                    if (current == revision.intValue) expanded.value = it
                }) {
                    Box(Modifier.size(100.dp, 40.dp).flyoutAnchor()
                        .onFocusChanged { if (it.isFocused) focused = "field" }.focusable())
                }
                Box(Modifier.size(100.dp, 40.dp).focusRequester(other)
                    .onFocusChanged { if (it.isFocused) focused = "other" }.focusable())
            }
        }
        var time = 0L
        fun settle() = repeat(3) {
            recomposer.performFrame(++time * 16_000_000L)
            scene.measureAndLayout()
        }
        settle()
        assertEquals("field", focused)
        other.requestFocus()
        settle()
        assertEquals("other", focused)
        revision.intValue++
        settle()
        assertEquals("other", focused)
        expanded.value = false
        settle()
        expanded.value = true
        settle()
        assertEquals("field", focused)
    }

    @Test
    fun pressSurvivesCallbackReplacementAndUsesTheLatestValueOnRelease() = withScene { scene, recomposer ->
        val revision = mutableIntStateOf(0)
        val expanded = mutableStateOf(false)
        val changes = mutableListOf<Pair<Int, Boolean>>()
        scene.setContent {
            val current = revision.intValue
            AutoSuggestionBox(expanded.value, onExpandedChange = { changes += current to it }) {
                Box(Modifier.size(100.dp, 40.dp).flyoutAnchor().focusable())
            }
        }
        var time = 0L
        fun settle() = repeat(3) {
            recomposer.performFrame(++time * 16_000_000L)
            scene.measureAndLayout()
        }
        settle()
        val point = Offset(10f, 15f)
        scene.sendPointerEvent(PointerEventType.Move, point)
        scene.sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
        revision.intValue++
        expanded.value = true
        settle()
        scene.sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
        settle()
        assertEquals(listOf(1 to false), changes)
    }

    @Test
    fun flyoutConstraintsFollowWindowReplacementAndDensity() = withScene { scene, recomposer ->
        val windowHeight = mutableIntStateOf(260)
        val scale = mutableIntStateOf(1)
        var measured = IntSize.Zero
        scene.setContent {
            val base = LocalWindowInfo.current
            val h = windowHeight.intValue
            val window = remember(base, h) {
                object : WindowInfo by base { override val containerSize = IntSize(300, h) }
            }
            CompositionLocalProvider(LocalWindowInfo provides window, LocalDensity provides Density(scale.intValue.toFloat())) {
                AutoSuggestionBox(expanded = true, onExpandedChange = {}) {
                    Box(Modifier.size(80.dp, 20.dp).flyoutAnchor().focusable())
                    Box(Modifier.flyoutSize(matchAnchorWidth = true).onSizeChanged { measured = it }.fillMaxSize())
                }
            }
        }
        var time = 0L
        fun settle() = repeat(4) {
            recomposer.performFrame(++time * 16_000_000L)
            scene.measureAndLayout()
        }
        settle()
        assertEquals(80, measured.width)
        val heightAtOne = measured.height
        assertTrue(heightAtOne > 60)
        windowHeight.intValue = 200
        settle()
        assertEquals(IntSize(80, heightAtOne - 60), measured)
        scale.intValue = 2
        settle()
        assertEquals(IntSize(160, 200 - 2 * (260 - heightAtOne)), measured)
    }
}
