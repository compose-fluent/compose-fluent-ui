package io.github.composefluent.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.FluentTheme
import io.github.composefluent.FluentThemeConfiguration
import io.github.composefluent.LocalWindowAcrylicContainer
import io.github.composefluent.WindowAcrylicContainer
import io.github.composefluent.background.AnimatedFillLayer
import io.github.composefluent.background.BackgroundSizing
import io.github.composefluent.background.Layer
import io.github.composefluent.scheme.VisualState
import io.github.composefluent.scheme.collectVisualState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class, ExperimentalFluentApi::class)
class SharedPerformanceTest {
    @Test
    fun visualStateUsesOneCollectorAndTracksOverlappingInteractions() = withScene { scene, recomposer ->
        val events = MutableSharedFlow<Interaction>(extraBufferCapacity = 12)
        val source = object : InteractionSource { override val interactions = events }
        val focusFirst = mutableStateOf(false)
        val disabled = mutableStateOf(false)
        var state = VisualState.Default
        scene.setContent { state = source.collectVisualState(disabled.value, focusFirst.value) }
        var time = 0L
        fun expect(expected: VisualState, vararg changes: Interaction) {
            changes.forEach { assertTrue(events.tryEmit(it)) }
            repeat(2) { recomposer.performFrame(++time * 16_000_000L) }
            assertEquals(1, events.subscriptionCount.value)
            assertEquals(expected, state)
        }
        val press = PressInteraction.Press(Offset.Zero)
        val other = PressInteraction.Press(Offset(2f, 2f))
        val hover = HoverInteraction.Enter()
        val focus = FocusInteraction.Focus()
        expect(VisualState.Default)
        expect(VisualState.Hovered, hover, focus)
        expect(VisualState.Pressed, press, other, PressInteraction.Release(press))
        focusFirst.value = true
        expect(VisualState.Focused)
        disabled.value = true
        expect(VisualState.Disabled, PressInteraction.Cancel(other), FocusInteraction.Unfocus(focus))
        disabled.value = false
        expect(VisualState.Hovered)
        expect(VisualState.Default, HoverInteraction.Exit(hover))
    }

    @Test
    fun animatedFillReadsColorOnlyInDrawAndMatchesTheStaticLayer() = withScene { scene, recomposer ->
        val color = mutableStateOf(Color.Red)
        val shape = RoundedCornerShape(6.dp)
        var drawing = false
        val probe = object : State<Color> {
            override val value: Color get() {
                assertTrue(drawing, "Fill was read before draw")
                return color.value
            }
        }
        val border = BorderStroke(1.dp, Color.Black)
        scene.setContent {
            Column {
                AnimatedFillLayer(
                    Modifier.size(32.dp), shape, probe, Color.White, border, BackgroundSizing.OuterBorderEdge
                ) {}
                Layer(Modifier.size(32.dp), shape, color = Color.Green, border = border) {}
            }
        }
        fun render(frame: Long): ImageBitmap {
            recomposer.performFrame(frame * 16_000_000L)
            scene.measureAndLayout()
            val image = ImageBitmap(300, 300)
            drawing = true
            scene.draw(Canvas(image))
            drawing = false
            return image
        }
        assertEquals(Color.Red, render(1).toPixelMap()[16, 16])
        color.value = Color.Green
        val pixels = render(2).toPixelMap()
        for (y in 0 until 32) for (x in 0 until 32) {
            assertEquals(pixels[x, y + 32], pixels[x, y], "At ($x,$y)")
        }
    }

    @Test
    fun acrylicOverrideKeepsSourceUntilTheLastPopupExits() = withScene { scene, recomposer ->
        val first = mutableStateOf(false)
        val second = mutableStateOf(false)
        lateinit var container: WindowAcrylicContainer
        scene.setContent {
            FluentTheme(useAcrylicPopup = false) {
                container = LocalWindowAcrylicContainer.current
                FluentThemeConfiguration(useAcrylicPopup = true) {
                    Flyout(visible = first.value, onDismissRequest = {}) { Box(Modifier.size(50.dp)) }
                    Flyout(visible = second.value, onDismissRequest = {}) { Box(Modifier.size(55.dp)) }
                }
            }
        }
        var time = 0L
        fun settle(expected: Boolean) {
            repeat(30) {
                recomposer.performFrame(++time * 16_000_000L)
                scene.measureAndLayout()
            }
            assertEquals(expected, container.needsSource)
        }
        settle(false)
        first.value = true
        second.value = true
        settle(true)
        first.value = false
        settle(true)
        second.value = false
        settle(false)
    }

    @Test
    fun simpleAndAnnotatedTextKeepLayoutCallbacks() = withScene { scene, recomposer ->
        val text = mutableStateOf("first")
        val simple = mutableListOf<String>()
        val annotated = mutableListOf<String>()
        scene.setContent {
            Column {
                Text(text.value, onTextLayout = { simple.add(it.layoutInput.text.text) })
                Text(AnnotatedString(text.value), onTextLayout = { annotated.add(it.layoutInput.text.text) })
            }
        }
        for ((index, value) in listOf("first", "second").withIndex()) {
            text.value = value
            recomposer.performFrame((index + 1) * 16_000_000L)
            scene.measureAndLayout()
            assertEquals(value, simple.last())
            assertEquals(value, annotated.last())
        }
    }

    @Test
    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    fun lazyMenusAndFiltersOnlyMountAViewport() {
        for (type in listOf("menu", "dropdown", "filter", "overflow")) withScene { scene, recomposer ->
            val seen = mutableSetOf<Int>()
            val label: @Composable (Int) -> Unit = { i ->
                DisposableEffect(i) { seen.add(i); onDispose {} }
                Box(Modifier.size(48.dp, 22.dp))
            }
            scene.setContent {
                when (type) {
                    "menu" -> LazyMenuFlyout(true, {}, 1000) { index ->
                        MenuFlyoutItem(onClick = {}, text = { label(index) })
                    }
                    "dropdown" -> LazyDropdownMenu(true, {}, 1000) { index ->
                        DropdownMenuItem(onClick = {}) { label(index) }
                    }
                    "filter" -> LazyLiteFilter { items(1000) { label(it) } }
                    else -> {
                        val base = LocalWindowInfo.current
                        val window = object : WindowInfo by base { override val containerSize = IntSize(300, 300) }
                        CompositionLocalProvider(LocalWindowInfo provides window) {
                            CommandBar(expanded = true, onExpandedChanged = {}) {
                                items(1000) { index ->
                                    if (isOverflow) label(index) else Box(Modifier.size(48.dp, 22.dp))
                                }
                            }
                        }
                    }
                }
            }
            repeat(15) {
                recomposer.performFrame((it + 1) * 16_000_000L)
                scene.measureAndLayout()
            }
            assertTrue(seen.size in 2..32, "$type mounted ${seen.size} labels")
        }
    }
}
