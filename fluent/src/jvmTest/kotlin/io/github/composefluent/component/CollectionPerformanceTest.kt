package io.github.composefluent.component

import androidx.compose.foundation.ScrollIndicatorState
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.LocalAcrylicPopupEnabled
import io.github.composefluent.layout.overflow.OverflowPosition
import io.github.composefluent.layout.overflow.OverflowRow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class, ExperimentalFluentApi::class)
class CollectionPerformanceTest {
    @Test
    fun intrinsicWidthQueriesDoNotReachTheLazyMenu() = withScene { scene, recomposer ->
        var minimum = -1
        var maximum = -1
        scene.setContent {
            NavigationView(
                modifier = Modifier.layout { measurable, constraints ->
                    minimum = measurable.minIntrinsicWidth(constraints.maxHeight)
                    maximum = measurable.maxIntrinsicWidth(constraints.maxHeight)
                    val content = measurable.measure(constraints)
                    layout(content.width, content.height) { content.place(0, 0) }
                },
                state = rememberNavigationState(initialExpanded = false),
                expandedButton = {},
                menuItems = { item { Box(Modifier.size(20.dp)) } }
            ) {}
        }
        recomposer.performFrame(1_000_000_000L)
        scene.measureAndLayout()
        assertEquals(48, minimum)
        assertEquals(48, maximum)
    }

    @Test
    fun sideMenusComposeOnlyVisibleIntervalsAndKeepTheFooter() = withScene { scene, recomposer ->
        val mode = mutableStateOf(NavigationDisplayMode.Left)
        val state = NavigationState(true, Offset.Zero)
        val composed = mutableSetOf<Int>()
        val leading = mutableSetOf<Int>()
        var nestedLevel = -1
        var footerY = -1f
        scene.setContent {
            CompositionLocalProvider(LocalAcrylicPopupEnabled provides false) {
                NavigationView(
                    modifier = Modifier.size(280.dp),
                    state = state,
                    displayMode = mode.value,
                    expandedButton = {},
                    menuItems = {
                        menuItem(
                            selected = true, onClick = {}, text = {}, icon = null,
                            key = "parent", expandItems = true,
                            items = {
                                nestedLevel = LocalNavigationLevel.current
                                Box(Modifier.size(12.dp))
                            }
                        )
                        items(2, key = { "leading-$it" }) { index ->
                            leading.add(index)
                            Box(Modifier.size(16.dp))
                        }
                        items(500, key = { it }, contentType = { "row" }) { index ->
                            composed.add(index)
                            Box(Modifier.size(28.dp))
                        }
                    },
                    footerItems = {
                        item {
                            assertTrue(isFooter)
                            Box(Modifier.size(24.dp).onGloballyPositioned { footerY = it.positionInRoot().y })
                        }
                    }
                ) { Box(Modifier.fillMaxSize()) }
            }
        }
        var time = 1_000_000_000L
        for (display in listOf(
            NavigationDisplayMode.Left, NavigationDisplayMode.LeftCompact, NavigationDisplayMode.LeftCollapsed
        )) {
            composed.clear()
            leading.clear()
            nestedLevel = -1
            footerY = -1f
            mode.value = display
            repeat(5) {
                recomposer.performFrame(time)
                time += 16_000_000L
                scene.measureAndLayout()
            }
            assertEquals(setOf(0, 1), leading, display.name)
            assertTrue(0 in composed && composed.size < 20, "$display composed ${composed.size} rows")
            assertEquals(1, nestedLevel)
            assertTrue(footerY in 200f..280f, "$display footer at $footerY")
        }
    }

    @Test
    fun unboundedParentDoesNotPassInfiniteHeightToTheMenu() = withScene { scene, recomposer ->
        val placed = mutableSetOf<Int>()
        scene.setContent {
            Box(Modifier.verticalScroll(rememberScrollState())) {
                NavigationView(
                    expandedButton = {},
                    menuItems = {
                        items(500) { index ->
                            Box(Modifier.size(30.dp).onGloballyPositioned { placed.add(index) })
                        }
                    }
                ) {}
            }
        }
        recomposer.performFrame(1_000_000_000L)
        scene.measureAndLayout()
        assertTrue(0 in placed && placed.size < 20, "Placed ${placed.size} rows")
    }

    @Test
    fun unsupportedKeysRetainIdentityAcrossReordersAndFocusAfterScrolling() = withScene { scene, recomposer ->
        data class Key(val value: Int) {
            override fun hashCode() = 0
        }
        val registry = SaveableStateRegistry(restoredValues = null, canBeSaved = { it !is Key })
        val state = NavigationState(false, Offset.Zero)
        val reversed = mutableStateOf(false)
        val attached = mutableStateOf(true)
        val requester = FocusRequester()
        var focused = false
        var marker: Any? = null
        scene.setContent {
            CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
                if (attached.value) NavigationView(
                    state = state,
                    expandedButton = {},
                    menuItems = {
                        item(key = Key(-1)) { Box(Modifier.size(12.dp)) }
                        val swap = reversed.value
                        fun valueAt(i: Int) = if (swap && i in 1..2) 3 - i else i
                        items(100, key = { Key(valueAt(it)) }) { index ->
                            if (valueAt(index) == 1) {
                                val token = remember { Any() }
                                SideEffect { marker = token }
                            }
                            val focus = if (index == 99) {
                                Modifier.focusRequester(requester).onFocusChanged { focused = it.isFocused }.focusable()
                            } else Modifier
                            Box(Modifier.size(30.dp).then(focus))
                        }
                    }
                ) {}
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
        render()
        val list = checkNotNull(state.menuListState)
        assertTrue(list.layoutInfo.visibleItemsInfo.none { it.key is Key })
        val initial = checkNotNull(marker)
        marker = null
        reversed.value = true
        render()
        assertSame(initial, marker)
        list.requestScrollToItem(100)
        render()
        requester.requestFocus()
        assertTrue(focused)
        attached.value = false
        render()
        assertEquals(null, state.menuListState)
    }

    @Test
    fun lazyMenuPreservesItemStateWhenAnotherIntervalChanges() = withScene { scene, recomposer ->
        val insert = mutableStateOf(false)
        val indicator = IndicatorState(Offset.Zero)
        val requester = FocusRequester()
        var focused = false
        var marker: Any? = null
        scene.setContent {
            NavigationView(
                expandedButton = {},
                menuItems = {
                    if (insert.value) item(key = "prefix") { Box(Modifier.size(25.dp)) }
                    items(30, key = { it }) { index ->
                        val token = remember { Any() }
                        if (index == 0) SideEffect { marker = token }
                        val focus = if (index == 0) {
                            Modifier.focusRequester(requester).onFocusChanged { focused = it.isFocused }.focusable()
                        } else Modifier
                        Box(Modifier.size(20.dp).then(focus).indicatorRect(indicator, selected = index == 0))
                    }
                }
            ) {}
        }
        recomposer.performFrame(1_000_000_000L)
        scene.measureAndLayout()
        assertTrue(indicator.selectedItem.targetState.y > 0f)
        requester.requestFocus()
        assertTrue(focused)
        val initial = checkNotNull(marker)
        insert.value = true
        recomposer.performFrame(1_016_000_000L)
        scene.measureAndLayout()
        assertSame(initial, marker)
        assertTrue(focused)
        assertSame(Modifier, Modifier.indicatorRect(indicator, selected = false))
    }

    @Test
    fun pipsCenterAfterLongAndShortJumps() = withScene { scene, recomposer ->
        val index = mutableStateOf(0)
        var clicked = -1
        scene.setContent {
            HorizontalPipsPager(index.value, { clicked = it }, count = 100, visibleCount = 5)
        }
        var time = 1_000_000_000L
        for (target in listOf(42, 43, 10)) {
            index.value = target
            repeat(80) {
                recomposer.performFrame(time)
                time += 16_000_000L
                scene.measureAndLayout()
            }
            val center = Offset(50f, 10f)
            scene.sendPointerEvent(PointerEventType.Press, center, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, center, button = PointerButton.Primary)
            assertEquals(target, clicked)
        }
    }

    @Test
    fun dividerTracksSelectedAndHoveredNeighbors() = withScene { scene, recomposer ->
        val selected = mutableStateOf(1)
        val sources = List(3) { MutableInteractionSource() }
        val visible = BooleanArray(3)
        scene.setContent {
            val state = rememberLazyListState()
            val controller = rememberTabItemEndDividerController(state) { selected.value }
            LazyRow(state = state) {
                items(3, key = { it }) { index ->
                    val divider = controller.attach(index, sources[index])
                    SideEffect { visible[index] = divider }
                    Box(Modifier.size(40.dp))
                }
            }
        }
        var time = 1_000_000_000L
        fun checkDividers(vararg expected: Boolean) {
            repeat(4) {
                recomposer.performFrame(time)
                time += 16_000_000L
                scene.measureAndLayout()
            }
            assertEquals(expected.toList(), visible.toList())
        }
        checkDividers(false, true, true)
        val enter = HoverInteraction.Enter()
        sources[2].tryEmit(enter)
        checkDividers(false, false, true)
        selected.value = 0
        checkDividers(true, false, true)
        sources[2].tryEmit(HoverInteraction.Exit(enter))
        checkDividers(true, true, true)
    }

    @Test
    fun startAndCenterOverflowKeepTheSuffixInOrder() = withScene { scene, recomposer ->
        val overflow = mutableStateOf(OverflowPosition.Start)
        val positions = mutableMapOf<Int, Float>()
        scene.setContent {
            OverflowRow(
                modifier = Modifier.width(95.dp), overflow = overflow.value,
                overflowAction = { Box(Modifier.size(10.dp)) }
            ) {
                items(8) { index ->
                    Box(Modifier.size(20.dp).onGloballyPositioned { positions[index] = it.positionInRoot().x })
                }
            }
        }
        recomposer.performFrame(1_000_000_000L)
        scene.measureAndLayout()
        assertEquals(listOf(10f, 30f, 50f, 70f), (4..7).map { positions[it] })
        overflow.value = OverflowPosition.Center
        recomposer.performFrame(1_016_000_000L)
        scene.measureAndLayout()
        assertEquals(listOf(0f, 20f, 50f, 70f), listOf(0, 1, 6, 7).map { positions[it] })
    }

    @Test
    fun scrollbarRestoresHoverWhenContentArrivesUnderAStationaryPointer() = withScene { scene, recomposer ->
        val length = mutableStateOf(200)
        val indicator = object : ScrollIndicatorState {
            override val scrollOffset = 150
            override val viewportSize = 300
            override val contentSize get() = length.value
        }
        scene.setContent {
            Box(Modifier.fillMaxSize().scrollbar(
                indicator, Orientation.Vertical, onThumbDrag = {},
                colors = ScrollbarDefaults.colors(
                    contentColor = Color.Blue, contentColorHovered = Color.Red, backgroundColor = Color.Transparent
                )
            ))
        }
        var time = 1_000_000_000L
        fun render(): Color {
            val image = ImageBitmap(300, 300)
            repeat(3) {
                recomposer.performFrame(time)
                time += 16_000_000L
                scene.measureAndLayout()
                scene.draw(Canvas(image))
            }
            return image.toPixelMap()[295, 150]
        }
        render()
        scene.sendPointerEvent(PointerEventType.Move, Offset(295f, 150f))
        length.value = 600
        assertEquals(Color.Red, render())
        scene.sendPointerEvent(PointerEventType.Move, Offset(100f, 150f))
        assertEquals(Color.Blue, render())
    }

    @Test
    fun idleScrollbarWithoutARangeDoesNotInvalidateItsLayerOnPointerMoves() = withScene { scene, recomposer ->
        val indicator = object : ScrollIndicatorState {
            override val scrollOffset = 0
            override val viewportSize = 300
            override val contentSize = 200
        }
        var draws = 0
        scene.setContent {
            Box(
                Modifier.fillMaxSize().graphicsLayer()
                    .scrollbar(indicator, Orientation.Vertical, onThumbDrag = {})
                    .drawBehind { draws++ }
            )
        }
        var time = 1_000_000_000L
        val canvas = Canvas(ImageBitmap(300, 300))
        fun draw() {
            recomposer.performFrame(time)
            time += 16_000_000L
            scene.measureAndLayout()
            scene.draw(canvas)
        }
        repeat(3) { draw() }
        val before = draws
        assertTrue(before > 0)
        repeat(10) { index ->
            scene.sendPointerEvent(PointerEventType.Move, Offset(295f, 30f + index))
            draw()
        }
        assertEquals(before, draws)
    }

    @Test
    fun scrollbarSkipsOffTrackReadsAndKeepsActiveDrags() = withScene { scene, recomposer ->
        var reads = 0
        var drags = 0
        val indicator = object : ScrollIndicatorState {
            override val scrollOffset: Int
                get() {
                    reads++
                    return 100
                }
            override val contentSize = 300
            override val viewportSize = 100
        }
        scene.setContent {
            Box(Modifier.fillMaxSize().scrollbar(indicator, Orientation.Vertical, onThumbDrag = { drags++ }))
        }
        recomposer.performFrame(1_000_000_000L)
        scene.measureAndLayout()
        reads = 0
        repeat(20) { scene.sendPointerEvent(PointerEventType.Move, Offset(100f, 20f + it)) }
        assertEquals(0, reads)
        scene.sendPointerEvent(PointerEventType.Press, Offset(295f, 150f), button = PointerButton.Primary)
        scene.sendPointerEvent(PointerEventType.Move, Offset(220f, 175f))
        scene.sendPointerEvent(PointerEventType.Release, Offset(220f, 175f), button = PointerButton.Primary)
        assertTrue(drags > 0)
    }
}
