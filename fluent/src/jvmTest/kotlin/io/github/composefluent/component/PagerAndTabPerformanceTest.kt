package io.github.composefluent.component

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.scene.ComposeScene
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.composefluent.ExperimentalFluentApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class, ExperimentalFluentApi::class)
class PagerAndTabPerformanceTest {
    private fun ComposeScene.clickAt(point: Offset) {
        sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
        sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
    }

    @Test
    fun pipsStartAtTheSelectedPageAndAnimateLaterChanges() = withScene { scene, recomposer ->
        val index = mutableStateOf(500)
        val attached = mutableStateOf(true)
        var registry = SaveableStateRegistry(null) { true }
        var clicked = -1
        var origin = Offset.Zero
        scene.setContent {
            if (attached.value) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Rtl,
                    LocalSaveableStateRegistry provides registry
                ) {
                    HorizontalPipsPager(
                        index.value, { clicked = it }, count = 1000, visibleCount = 5,
                        modifier = Modifier.onGloballyPositioned { origin = it.positionInRoot() }
                    )
                }
            }
        }
        var time = 1_000_000_000L
        fun render(frames: Int) {
            repeat(frames) {
                recomposer.performFrame(time)
                time += 16_000_000L
                scene.measureAndLayout()
            }
        }
        fun checkCenter(expected: Int) {
            clicked = -1
            scene.clickAt(origin + Offset(50f, 10f))
            assertEquals(expected, clicked)
        }
        render(1)
        checkCenter(500)
        render(3)
        index.value = 501
        render(1)
        checkCenter(500)
        render(80)
        checkCenter(501)

        val saved = registry.performSave()
        attached.value = false
        render(2)
        registry = SaveableStateRegistry(saved) { true }
        index.value = 850
        attached.value = true
        render(1)
        checkCenter(850)
    }

    @Test
    fun verticalPipsCorrectTheInitialEstimateForANarrowViewport() = withScene { scene, recomposer ->
        val height = mutableStateOf(56.dp)
        var clicked = -1
        scene.setContent {
            VerticalPipsPager(500, { clicked = it }, count = 1000, modifier = Modifier.height(height.value))
        }
        var time = 1_000_000_000L
        fun checkCenter(frames: Int, y: Float) {
            repeat(frames) {
                recomposer.performFrame(time)
                time += 16_000_000L
                scene.measureAndLayout()
            }
            clicked = -1
            scene.clickAt(Offset(10f, y))
            assertEquals(500, clicked)
        }
        // The leading button reserves 20dp. Only three of the requested five pips fit.
        checkCenter(3, 38f)
        height.value = 100.dp
        checkCenter(80, 50f)
    }

    @Test
    fun pipsRelocateTheParentOnMountAndSelectionOnly() = withScene { scene, recomposer ->
        val index = mutableStateOf(500)
        val count = mutableStateOf(1000)
        lateinit var parent: ScrollState
        scene.setContent {
            parent = rememberScrollState()
            Column(Modifier.fillMaxSize().verticalScroll(parent)) {
                Spacer(Modifier.height(310.dp))
                HorizontalPipsPager(index.value, {}, count.value)
            }
        }
        var time = 1_000_000_000L
        fun render() {
            repeat(80) {
                recomposer.performFrame(time)
                time += 16_000_000L
                scene.measureAndLayout()
            }
        }
        render()
        assertTrue(parent.value > 0)
        parent.dispatchRawDelta(-1000f)
        count.value++
        render()
        assertEquals(0, parent.value)
        index.value++
        render()
        assertTrue(parent.value > 0)
    }

    @Test
    fun flipOverlayCanComeAndGoWithoutReplacingPageContent() = withScene { scene, recomposer ->
        val enabled = mutableStateOf(true)
        val hasNext = mutableStateOf(false)
        var mounts = 0
        var pageClicks = 0
        var nextClicks = 0
        scene.setContent {
            HorizontalFlipViewContainer(
                onNextPageClick = { nextClicks++ }, onPreviousPageClick = {},
                enabled = enabled.value, previousPageVisible = false, nextPageVisible = hasNext.value
            ) {
                DisposableEffect(Unit) {
                    mounts++
                    onDispose {}
                }
                Box(Modifier.size(160.dp, 96.dp).clickable { pageClicks++ })
            }
        }
        var time = 1_000_000_000L
        fun render() {
            repeat(3) {
                recomposer.performFrame(time)
                time += 16_000_000L
                scene.measureAndLayout()
            }
        }
        fun clickRightEdge() {
            render()
            scene.sendPointerEvent(PointerEventType.Move, Offset(80f, 48f))
            render()
            val edge = Offset(151f, 48f)
            scene.sendPointerEvent(PointerEventType.Move, edge)
            render()
            scene.clickAt(edge)
        }
        clickRightEdge()
        assertEquals(1, pageClicks)
        hasNext.value = true
        clickRightEdge()
        assertEquals(1, nextClicks)
        enabled.value = false
        clickRightEdge()
        assertEquals(2, pageClicks)
        enabled.value = true
        clickRightEdge()
        assertEquals(2, nextClicks)
        assertEquals(1, mounts)
    }

    @Test
    fun tabAdjacencyIgnoresPixelOffsetsButTracksInteriorReorders() = withScene { scene, recomposer ->
        val order = mutableStateOf(listOf(0, 1, 2, 3, 4))
        val sources = List(5) { MutableInteractionSource() }
        val visible = BooleanArray(5)
        lateinit var list: LazyListState
        var reads = 0
        scene.setContent {
            list = rememberLazyListState()
            val controller = rememberTabItemEndDividerController(list) {
                reads++
                2
            }
            val keys = order.value
            LazyRow(Modifier.width(145.dp), state = list) {
                items(keys.size, key = { keys[it] }) { index ->
                    val key = keys[index]
                    val divider = controller.attach(key, sources[key])
                    SideEffect { visible[key] = divider }
                    Box(Modifier.size(40.dp))
                }
            }
        }
        var time = 1_000_000_000L
        fun render() {
            repeat(4) {
                recomposer.performFrame(time)
                time += 16_000_000L
                scene.measureAndLayout()
            }
        }
        render()
        sources[3].tryEmit(HoverInteraction.Enter())
        render()
        assertEquals(listOf(true, false, false, true), visible.take(4))
        val before = reads
        repeat(5) {
            list.dispatchRawDelta(1f)
            render()
        }
        assertEquals(before, reads)
        order.value = listOf(0, 2, 1, 3, 4)
        render()
        assertEquals(listOf(false, false, true, true), visible.take(4))
    }
}
