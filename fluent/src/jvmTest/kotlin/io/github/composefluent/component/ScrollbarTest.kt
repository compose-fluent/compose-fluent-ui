package io.github.composefluent.component

import androidx.compose.foundation.ScrollIndicatorState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.composefluent.LocalColors
import io.github.composefluent.darkColors
import io.github.composefluent.lightColors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class ScrollbarTest {
    @Test
    fun trackFadesLinearlyBeforeThumbFinishesExpanding() = withScene { scene, recomposer ->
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
            // The red thumb's coverage is independent of the neutral Acrylic underneath.
            val width = (288..299).sumOf { (pixels[it, 150].red - pixels[it, 150].green).toDouble() }
            return pixels[294, 48].red to width
        }
        assertEquals(2.0, frame(0).second, 0.02)
        val point = Offset(295f, 150f)
        scene.sendPointerEvent(PointerEventType.Move, point)
        scene.sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
        val start = 16L
        frame(start)
        val halfFade = frame(start + 42)
        // Leaving during expansion must not freeze either animation during the collapse delay.
        scene.sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
        scene.sendPointerEvent(PointerEventType.Move, Offset(150f, 150f))
        val fullFade = frame(start + 83)
        val expanded = frame(start + 167)
        assertEquals(expanded.first * 42f / 83f, halfFade.first, 0.02f)
        assertEquals(expanded.first, fullFade.first, 0.01f)
        assertTrue(halfFade.second in 4.6..4.9)
        assertTrue(fullFade.second in 5.4..5.7)
        assertEquals(6.0, expanded.second, 0.02)
    }

    @Test
    fun expandedTrackBlursOnlyItsRoundedBounds() = withScene { scene, recomposer ->
        val state = object : ScrollIndicatorState {
            override val scrollOffset = 100
            override val contentSize = 300
            override val viewportSize = 100
        }
        val visible = mutableStateOf(true)
        val sparse = mutableStateOf(false)
        val theme = mutableStateOf(lightColors())
        scene.setContent {
            CompositionLocalProvider(LocalColors provides theme.value) {
                Box(
                    Modifier.fillMaxSize()
                        .scrollbar(
                            state = state.takeIf { visible.value },
                            orientation = Orientation.Vertical,
                            onThumbDrag = {},
                            padding = PaddingValues(vertical = ScrollbarDefaults.cornerPadding),
                            colors = ScrollbarDefaults.colors(contentColorPressed = Color.Red),
                        )
                        .scrollbar(state, ScrollbarPosition.Top)
                        .drawBehind {
                            repeat(150) { i ->
                                drawRect(
                                    when {
                                        i % 2 != 0 -> Color.White
                                        sparse.value -> Color.Transparent
                                        else -> Color.Black
                                    },
                                    Offset(0f, 2f * i), Size(size.width, 2f),
                                )
                            }
                        },
                )
            }
        }
        lateinit var bitmap: ImageBitmap
        var time = 1_000_000_000L
        fun render() {
            repeat(8) {
                time += 60_000_000L
                recomposer.performFrame(time)
                scene.measureAndLayout()
                bitmap = ImageBitmap(300, 300)
                scene.draw(Canvas(bitmap))
            }
        }
        render()
        assertEquals(Color.White, bitmap.toPixelMap()[294, 42])
        val thumb = Offset(294f, 150f)
        scene.sendPointerEvent(PointerEventType.Move, thumb)
        scene.sendPointerEvent(PointerEventType.Press, thumb, button = PointerButton.Primary)
        render()
        val pixels = bitmap.toPixelMap()
        assertEquals(Color.Red, pixels[294, 150])
        assertEquals(Color.White, pixels[287, 42])
        assertEquals(Color.White, pixels[288, 286])
        assertEquals(Color.White, pixels[294, 6])
        assertTrue(pixels[294, 40].red in 0.82f..0.96f, pixels[294, 40].toString())
        assertEquals(pixels[294, 40].red, pixels[294, 42].red, 0.03f)
        theme.value = darkColors()
        render()
        val dark = bitmap.toPixelMap()
        assertTrue(dark[294, 40].red in 0.14f..0.23f, dark[294, 40].toString())
        assertEquals(dark[294, 40].red, dark[294, 42].red, 0.03f)
        sparse.value = true
        render()
        val sparsePixels = bitmap.toPixelMap()
        assertEquals(0f, sparsePixels[287, 40].alpha)
        assertEquals(1f, sparsePixels[294, 40].alpha)
        assertEquals(sparsePixels[294, 40].red, sparsePixels[294, 42].red, 0.03f)
        scene.sendPointerEvent(PointerEventType.Release, thumb, button = PointerButton.Primary)
        visible.value = false
        render()
        assertEquals(Color.White, bitmap.toPixelMap()[294, 42])
    }

    @Test
    fun relativePaddingAndPlacementMirrorTogether() {
        val padding = PaddingValues(start = 3.dp, end = 5.dp)
        fun bounds(position: ScrollbarPosition, direction: LayoutDirection) =
            ScrollbarPlacement(position, padding).bounds(Size(200f, 100f), direction, Density(2f))

        assertEquals(Rect(166f, 0f, 190f, 100f), bounds(ScrollbarPosition.End, LayoutDirection.Ltr))
        assertEquals(Rect(10f, 0f, 34f, 100f), bounds(ScrollbarPosition.End, LayoutDirection.Rtl))
        assertEquals(Rect(10f, 76f, 194f, 100f), bounds(ScrollbarPosition.Bottom, LayoutDirection.Rtl))
        assertEquals(
            Rect.Zero,
            ScrollbarPlacement(ScrollbarPosition.End, padding)
                .bounds(Size(12f, 100f), LayoutDirection.Rtl, Density(2f)),
        )
    }

    @Test
    fun onlyStartAndEndMirrorInRtl() {
        val left = Rect(0f, 0f, 12f, 100f)
        val right = Rect(188f, 0f, 200f, 100f)
        for (direction in LayoutDirection.entries) {
            fun bounds(position: ScrollbarPosition) =
                ScrollbarPlacement(position, PaddingValues(0.dp))
                    .bounds(Size(200f, 100f), direction, Density(1f))

            assertEquals(left, bounds(ScrollbarPosition.Left))
            assertEquals(right, bounds(ScrollbarPosition.Right))
            assertEquals(Rect(0f, 0f, 200f, 12f), bounds(ScrollbarPosition.Top))
            assertEquals(Rect(0f, 88f, 200f, 100f), bounds(ScrollbarPosition.Bottom))
            assertEquals(if (direction == LayoutDirection.Ltr) left else right, bounds(ScrollbarPosition.Start))
            assertEquals(if (direction == LayoutDirection.Ltr) right else left, bounds(ScrollbarPosition.End))
        }
    }

    @Test
    fun fixedEdgesKeepTheirHitTargetsWhenLayoutDirectionChanges() = withScene { scene, recomposer ->
        val state = object : ScrollIndicatorState {
            override val scrollOffset = 100
            override val contentSize = 300
            override val viewportSize = 100
        }
        val direction = mutableStateOf(LayoutDirection.Ltr)
        val hits = mutableListOf<ScrollbarPosition>()
        scene.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction.value) {
                Box(
                    Modifier.fillMaxSize()
                        .scrollbar(state, ScrollbarPosition.Left, onTrackPress = { hits += ScrollbarPosition.Left })
                        .scrollbar(state, ScrollbarPosition.Right, onTrackPress = { hits += ScrollbarPosition.Right }),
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
            assertEquals(listOf(ScrollbarPosition.Left, ScrollbarPosition.Right), hits)
        }
    }

    @Test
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
                            state, Orientation.Vertical, padding = sides,
                            onTrackPress = { hits += "left" },
                        )
                        .scrollbar(
                            state, ScrollbarPosition.Start, padding = sides,
                            onTrackPress = { hits += "right" },
                        )
                        .scrollbar(
                            state, ScrollbarPosition.Top, padding = rows,
                            onThumbDrag = { drag = it },
                            onTrackPress = {
                                assertTrue(it > 0.5f)
                                hits += "top"
                            },
                        )
                        .scrollbar(
                            state, Orientation.Horizontal, padding = rows,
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
