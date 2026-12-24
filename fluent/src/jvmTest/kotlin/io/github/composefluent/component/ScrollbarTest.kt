package io.github.composefluent.component

import androidx.compose.foundation.ScrollIndicatorState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.composefluent.ExperimentalFluentApi
import java.awt.Toolkit
import javax.swing.Timer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class ScrollbarTest {
    @Test
    fun verticalContainerFollowsLayoutEnd() = withScene { scene, recomposer ->
        val direction = mutableStateOf(LayoutDirection.Ltr)
        var x = Float.NaN
        scene.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction.value) {
                ScrollbarContainer(scrollbar = {
                    Box(Modifier.width(12.dp).onGloballyPositioned { x = it.positionInRoot().x })
                }) { Box(Modifier.fillMaxSize()) }
            }
        }
        recomposer.performFrame(1_000_000_000L)
        scene.measureAndLayout()
        assertEquals(288f, x)
        direction.value = LayoutDirection.Rtl
        recomposer.performFrame(1_016_000_000L)
        scene.measureAndLayout()
        assertEquals(0f, x)
    }

    @Test
    fun defaultVerticalModifierDrawsAndReceivesPressesAtLayoutEnd() = withScene { scene, recomposer ->
        val state = object : ScrollIndicatorState {
            override val scrollOffset = 100
            override val contentSize = 300
            override val viewportSize = 100
        }
        val direction = mutableStateOf(LayoutDirection.Ltr)
        var presses = 0
        scene.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction.value) {
                Box(Modifier.fillMaxSize().scrollbar(state, Orientation.Vertical, onTrackPress = { presses++ }))
            }
        }
        for ((index, layout) in LayoutDirection.entries.withIndex()) {
            direction.value = layout
            recomposer.performFrame(1_000_000_000L + index * 16_000_000L)
            scene.measureAndLayout()
            val bitmap = ImageBitmap(300, 300)
            scene.draw(Canvas(bitmap))
            val pixels = bitmap.toPixelMap()
            val end = if (layout == LayoutDirection.Ltr) 295 else 4
            val start = 299 - end
            assertTrue(pixels[end, 150].alpha > 0f)
            assertEquals(0f, pixels[start, 150].alpha)
            presses = 0
            for (x in listOf(start, end)) {
                val point = Offset(x.toFloat(), 10f)
                scene.sendPointerEvent(PointerEventType.Move, point)
                scene.sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
                assertEquals(if (x == end) 1 else 0, presses)
            }
        }
    }

    @Test
    @OptIn(ExperimentalFluentApi::class)
    fun changingStyleMovesDrawingAndHitTargetWithoutResizingContent() = withScene { scene, recomposer ->
        val state = object : ScrollIndicatorState {
            override val scrollOffset = 100
            override val contentSize = 300
            override val viewportSize = 100
        }
        val moved = mutableStateOf(false)
        val style = ScrollbarStyle {
            alignment(if (moved.value) Alignment.Start else Alignment.End)
            padding(if (moved.value) 24.dp else 0.dp)
        }
        var contentSize = IntSize.Zero
        var presses = 0
        scene.setContent {
            Box(
                Modifier.fillMaxSize()
                    .scrollbar(state, Orientation.Vertical, onTrackPress = { presses++ }, style = style)
                    .onSizeChanged { contentSize = it },
            )
        }
        fun render(time: Long): ImageBitmap {
            recomposer.performFrame(time)
            scene.measureAndLayout()
            return ImageBitmap(300, 300).also { scene.draw(Canvas(it)) }
        }
        val before = render(1_000_000_000L).toPixelMap()
        assertTrue(before[295, 150].alpha > 0f)
        assertEquals(IntSize(300, 300), contentSize)
        moved.value = true
        val after = render(1_016_000_000L).toPixelMap()
        assertEquals(0f, after[295, 150].alpha)
        assertTrue(after[28, 150].alpha > 0f)
        assertEquals(IntSize(300, 300), contentSize)
        fun click(point: Offset) {
            scene.sendPointerEvent(PointerEventType.Move, point)
            scene.sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
        }
        click(Offset(295f, 32f))
        click(Offset(28f, 10f))
        assertEquals(0, presses)
        click(Offset(28f, 32f))
        assertEquals(1, presses)
    }

    @Test
    fun acrylicSamplesNearbyContentOnlyWhileExpanded() = withScene { scene, recomposer ->
        val backdrop = mutableStateOf(Color.Black)
        val length = mutableStateOf(300)
        val state = object : ScrollIndicatorState {
            override val scrollOffset = 100
            override val contentSize get() = length.value
            override val viewportSize = 100
        }
        scene.setContent {
            Box(
                Modifier.fillMaxSize()
                    .scrollbar(state, Orientation.Vertical, onThumbDrag = {})
                    .drawBehind {
                        drawRect(backdrop.value)
                        // The sampled pixel itself stays black. Only blur can pick up its neighbours.
                        drawRect(Color.Black, Offset(293f, 0f), Size(3f, size.height))
                    },
            )
        }
        var time = 1_000_000_000L
        fun render(frames: Int): Float {
            val image = ImageBitmap(300, 300)
            repeat(frames) {
                time += 50_000_000L
                recomposer.performFrame(time)
                scene.measureAndLayout()
                scene.draw(Canvas(image))
            }
            val pixels = image.toPixelMap()
            assertEquals(backdrop.value, pixels[287, 48])
            assertEquals(backdrop.value, pixels[288, 0])
            return pixels[294, 48].red
        }
        assertEquals(0f, render(2))
        val point = Offset(294f, 150f)
        scene.sendPointerEvent(PointerEventType.Move, point)
        scene.sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
        awaitHoverDelay()
        val dark = render(6)
        backdrop.value = Color.White
        val light = render(3)
        assertTrue(light > dark + 0.04f, "Expected blur to follow the backdrop ($dark -> $light)")
        length.value = 100
        assertEquals(0f, render(2))
        length.value = 300
        assertEquals(light, render(3), 0.02f)
        scene.sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
        scene.sendPointerEvent(PointerEventType.Move, Offset(150f, 150f))
        awaitHoverDelay()
        assertEquals(0f, render(6))
    }

    private fun awaitHoverDelay() {
        // The hover delay uses coroutine time, independent of the scene's frame clock.
        val loop = Toolkit.getDefaultToolkit().systemEventQueue.createSecondaryLoop()
        Timer(600) { loop.exit() }.apply { isRepeats = false }.start()
        loop.enter()
    }

    @Test
    fun horizontalModifierSamplesItsContentOnHover() = withScene { scene, recomposer ->
        val backdrop = mutableStateOf(Color.Black)
        val state = object : ScrollIndicatorState {
            override val scrollOffset = 100
            override val contentSize = 300
            override val viewportSize = 100
        }
        scene.setContent {
            Box(
                Modifier.fillMaxSize()
                    .scrollbar(state, Orientation.Horizontal)
                    .drawBehind {
                        drawRect(backdrop.value)
                        drawRect(Color.Black, Offset(0f, 293f), Size(size.width, 3f))
                    },
            )
        }
        var time = 1_000_000_000L
        fun render(): Float {
            val image = ImageBitmap(300, 300)
            repeat(8) {
                time += 50_000_000L
                recomposer.performFrame(time)
                scene.measureAndLayout()
                scene.draw(Canvas(image))
            }
            return image.toPixelMap()[48, 294].red
        }
        assertEquals(0f, render())
        scene.sendPointerEvent(PointerEventType.Move, Offset(150f, 294f))
        render()
        awaitHoverDelay()
        val dark = render()
        backdrop.value = Color.White
        val light = render()
        assertTrue(light > dark + 0.04f, "Expected horizontal blur ($dark -> $light)")
    }

    @Test
    fun pressKeepsHoverDelayAndReversalsHoldBothAnimations() = withScene { scene, recomposer ->
        val state = object : ScrollIndicatorState {
            override val scrollOffset = 100
            override val contentSize = 300
            override val viewportSize = 100
        }
        scene.setContent {
            Box(
                Modifier.fillMaxSize()
                    .scrollbar(
                        state, Orientation.Vertical, onThumbDrag = {},
                        colors = ScrollbarDefaults.colors(
                            contentColor = Color.Red,
                            contentColorHovered = Color.Red,
                            contentColorPressed = Color.Red,
                        ),
                    )
                    .drawBehind { drawRect(Color.Black) },
            )
        }
        fun frame(millis: Long): Pair<Float, Double> {
            recomposer.performFrame(1_000_000_000L + millis * 1_000_000L)
            scene.measureAndLayout()
            val image = ImageBitmap(300, 300)
            scene.draw(Canvas(image))
            val pixels = image.toPixelMap()
            // The red thumb's coverage is independent of the neutral track underneath.
            val width = (288..299).sumOf { (pixels[it, 150].red - pixels[it, 150].green).toDouble() }
            return pixels[294, 48].red to width
        }
        assertEquals(2.0, frame(0).second, 0.02)
        val point = Offset(295f, 150f)
        scene.sendPointerEvent(PointerEventType.Move, point)
        scene.sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
        // Advancing the frame clock alone must not bypass the hover delay on press.
        assertEquals(0f to 2.0, frame(16))
        assertEquals(0f to 2.0, frame(200))
        awaitHoverDelay()
        val start = 600L
        assertEquals(0f to 2.0, frame(start))
        val firstFade = frame(start + 16)
        val halfFade = frame(start + 42)
        val fullFade = frame(start + 83)
        val expanded = frame(start + 167)
        // Acrylic over black is lighter than the source but darker than the opaque theme tint.
        assertTrue(expanded.first in 0.7f..0.95f)
        assertEquals(expanded.first * 16f / 83f, firstFade.first, 0.01f)
        assertEquals(expanded.first * 42f / 83f, halfFade.first, 0.02f)
        assertEquals(expanded.first, fullFade.first, 0.01f)
        assertTrue(halfFade.second in 4.6..4.9)
        assertTrue(fullFade.second in 5.4..5.7)
        assertEquals(6.0, expanded.second, 0.02)

        val outside = Offset(150f, 150f)
        scene.sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
        scene.sendPointerEvent(PointerEventType.Move, outside)
        awaitHoverDelay()
        frame(1400)
        val contracting = frame(1442)
        assertTrue(contracting.second in 3.1..3.4)
        assertEquals(expanded.first * 41f / 83f, contracting.first, 0.02f)
        scene.sendPointerEvent(PointerEventType.Move, point)
        assertEquals(contracting, frame(1650))

        awaitHoverDelay()
        frame(2050)
        val expanding = frame(2092)
        assertTrue(expanding.first > contracting.first && expanding.first < expanded.first)
        assertTrue(expanding.second > contracting.second && expanding.second < expanded.second)
        scene.sendPointerEvent(PointerEventType.Move, outside)
        assertEquals(expanding, frame(2300))
        awaitHoverDelay()
        frame(2700)
        assertEquals(0f to 2.0, frame(2867))
    }

    @Test
    @OptIn(ExperimentalFluentApi::class)
    fun expandedTrackUsesItsColorWithinPaddedRoundedBounds() = withScene { scene, recomposer ->
        val state = object : ScrollIndicatorState {
            override val scrollOffset = 100
            override val contentSize = 300
            override val viewportSize = 100
        }
        val visible = mutableStateOf(true)
        scene.setContent {
            Box(
                Modifier.fillMaxSize()
                    .scrollbar(
                        state = state.takeIf { visible.value },
                        orientation = Orientation.Vertical,
                        onThumbDrag = {},
                        style = ScrollbarStyle { padding(vertical = ScrollbarDefaults.cornerPadding) },
                        colors = ScrollbarDefaults.colors(
                            backgroundColor = Color.Blue,
                            contentColorPressed = Color.Red,
                        ),
                    )
                    .drawBehind { drawRect(Color.White) },
            )
        }
        val bitmap = ImageBitmap(300, 300)
        var time = 1_000_000_000L
        fun render() {
            repeat(5) {
                time += 60_000_000L
                recomposer.performFrame(time)
                scene.measureAndLayout()
                scene.draw(Canvas(bitmap))
            }
        }
        render()
        assertEquals(Color.White, bitmap.toPixelMap()[294, 42])
        val thumb = Offset(294f, 150f)
        scene.sendPointerEvent(PointerEventType.Move, thumb)
        scene.sendPointerEvent(PointerEventType.Press, thumb, button = PointerButton.Primary)
        awaitHoverDelay()
        render()
        val pixels = bitmap.toPixelMap()
        assertEquals(Color.Red, pixels[294, 150])
        assertEquals(Color.Blue, pixels[294, 42])
        assertEquals(Color.White, pixels[287, 42])
        assertEquals(Color.White, pixels[288, 286])
        assertEquals(Color.White, pixels[294, 6])
        scene.sendPointerEvent(PointerEventType.Release, thumb, button = PointerButton.Primary)
        visible.value = false
        render()
        assertEquals(Color.White, bitmap.toPixelMap()[294, 42])
    }

    @Test
    fun relativePaddingAndPlacementMirrorTogether() {
        val padding = PaddingValues(start = 3.dp, end = 5.dp)
        val vertical = ScrollbarPlacement.Vertical(Alignment.End, padding)
        val horizontal = ScrollbarPlacement.Horizontal(Alignment.Bottom, padding)
        val size = Size(200f, 100f)
        val density = Density(2f)
        assertEquals(Rect(166f, 0f, 190f, 100f), vertical.bounds(size, LayoutDirection.Ltr, density))
        assertEquals(Rect(10f, 0f, 34f, 100f), vertical.bounds(size, LayoutDirection.Rtl, density))
        assertEquals(Rect(10f, 76f, 194f, 100f), horizontal.bounds(size, LayoutDirection.Rtl, density))
        assertEquals(Rect.Zero, vertical.bounds(Size(12f, 100f), LayoutDirection.Rtl, density))
    }

    @Test
    fun alignmentsUseTheCrossAxisAndRespectLayoutDirection() {
        val left = Rect(0f, 0f, 12f, 100f)
        val right = Rect(188f, 0f, 200f, 100f)
        val padding = PaddingValues(0.dp)
        for (direction in LayoutDirection.entries) {
            fun vertical(alignment: Alignment.Horizontal) =
                ScrollbarPlacement.Vertical(alignment, padding).bounds(Size(200f, 100f), direction, Density(1f))

            fun horizontal(alignment: Alignment.Vertical) =
                ScrollbarPlacement.Horizontal(alignment, padding).bounds(Size(200f, 100f), direction, Density(1f))

            assertEquals(left, vertical(AbsoluteAlignment.Left))
            assertEquals(right, vertical(AbsoluteAlignment.Right))
            assertEquals(Rect(94f, 0f, 106f, 100f), vertical(Alignment.CenterHorizontally))
            assertEquals(Rect(0f, 0f, 200f, 12f), horizontal(Alignment.Top))
            assertEquals(Rect(0f, 44f, 200f, 56f), horizontal(Alignment.CenterVertically))
            assertEquals(Rect(0f, 88f, 200f, 100f), horizontal(Alignment.Bottom))
            assertEquals(if (direction == LayoutDirection.Ltr) left else right, vertical(Alignment.Start))
            assertEquals(if (direction == LayoutDirection.Ltr) right else left, vertical(Alignment.End))
        }
    }

    @Test
    @OptIn(ExperimentalFluentApi::class)
    fun fixedEdgesKeepTheirHitTargetsWhenLayoutDirectionChanges() = withScene { scene, recomposer ->
        val state = object : ScrollIndicatorState {
            override val scrollOffset = 100
            override val contentSize = 300
            override val viewportSize = 100
        }
        val direction = mutableStateOf(LayoutDirection.Ltr)
        val hits = mutableListOf<Alignment.Horizontal>()
        scene.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction.value) {
                Box(
                    Modifier.fillMaxSize()
                        .scrollbar(
                            state, Orientation.Vertical,
                            onTrackPress = { hits += AbsoluteAlignment.Left },
                            style = ScrollbarStyle { alignment(AbsoluteAlignment.Left) },
                        )
                        .scrollbar(
                            state, Orientation.Vertical,
                            onTrackPress = { hits += AbsoluteAlignment.Right },
                            style = ScrollbarStyle { alignment(AbsoluteAlignment.Right) },
                        ),
                )
            }
        }
        for ((index, layout) in LayoutDirection.entries.withIndex()) {
            direction.value = layout
            recomposer.performFrame(1_000_000_000L + index * 16_000_000L)
            scene.measureAndLayout()
            scene.draw(Canvas(ImageBitmap(300, 300)))
            hits.clear()
            for (point in listOf(Offset(6f, 10f), Offset(294f, 10f))) {
                scene.sendPointerEvent(PointerEventType.Move, point)
                scene.sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
            }
            assertEquals(listOf(AbsoluteAlignment.Left, AbsoluteAlignment.Right), hits)
        }
    }

    @Test
    @OptIn(ExperimentalFluentApi::class)
    fun fourRtlBarsHaveIndependentHitTargetsAndLeaveCornersFree() = withScene { scene, recomposer ->
        val state = object : ScrollIndicatorState {
            override val scrollOffset = 100
            override val contentSize = 300
            override val viewportSize = 100
        }
        val hits = mutableListOf<String>()
        var drag = 0f
        val sides = PaddingValues(vertical = ScrollbarDefaults.cornerPadding)
        val rows = PaddingValues(horizontal = ScrollbarDefaults.cornerPadding)
        scene.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Box(
                    Modifier.fillMaxSize()
                        .scrollbar(
                            state, Orientation.Vertical,
                            style = ScrollbarStyle { padding(sides) },
                            onTrackPress = { hits += "left" },
                        )
                        .scrollbar(
                            state, Orientation.Vertical,
                            style = ScrollbarStyle {
                                alignment(Alignment.Start)
                                padding(sides)
                            },
                            onTrackPress = { hits += "right" },
                        )
                        .scrollbar(
                            state, Orientation.Horizontal,
                            style = ScrollbarStyle {
                                alignment(Alignment.Top)
                                padding(rows)
                            },
                            onThumbDrag = { drag = it },
                            onTrackPress = {
                                assertTrue(it > 0.5f)
                                hits += "top"
                            },
                        )
                        .scrollbar(
                            state, Orientation.Horizontal,
                            style = ScrollbarStyle { padding(rows) },
                            reverseLayout = true,
                            onTrackPress = {
                                assertTrue(it < 0.5f)
                                hits += "bottom"
                            },
                        ),
                )
            }
        }
        recomposer.performFrame(1_000_000_000L)
        scene.measureAndLayout()
        val bitmap = ImageBitmap(300, 300)
        scene.draw(Canvas(bitmap))
        val pixels = bitmap.toPixelMap()
        for (edge in listOf(4, 295)) {
            assertTrue(pixels[edge, 150].alpha > 0f)
            assertTrue(pixels[150, edge].alpha > 0f)
        }
        fun click(x: Float, y: Float) {
            val point = Offset(x, y)
            scene.sendPointerEvent(PointerEventType.Move, point)
            scene.sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
        }
        for (x in listOf(6f, 294f)) {
            for (y in listOf(6f, 294f)) click(x, y)
        }
        click(6f, 20f)
        click(294f, 20f)
        click(20f, 6f)
        click(20f, 294f)
        assertEquals(listOf("left", "right", "top", "bottom"), hits)

        // 276 px minus two 18 px indicators leaves 240 px, with 160 px of thumb travel.
        scene.sendPointerEvent(PointerEventType.Press, Offset(150f, 6f), button = PointerButton.Primary)
        scene.sendPointerEvent(PointerEventType.Move, Offset(110f, 6f))
        scene.sendPointerEvent(PointerEventType.Release, Offset(110f, 6f), button = PointerButton.Primary)
        assertEquals(0.75f, drag, 0.001f)
    }
}
