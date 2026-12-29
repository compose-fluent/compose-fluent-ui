package io.github.composefluent.component

import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.composefluent.scheme.VisualState
import io.github.composefluent.scheme.VisualStateScheme
import io.github.composefluent.scheme.collectVisualInteractions
import io.github.composefluent.surface.CardDefaults
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class SharedInteractionTest {
    private class Source : MutableInteractionSource {
        override val interactions = MutableSharedFlow<Interaction>(extraBufferCapacity = 16)
        override suspend fun emit(interaction: Interaction) = interactions.emit(interaction)
        override fun tryEmit(interaction: Interaction) = interactions.tryEmit(interaction)
        val subscriptions get() = interactions.subscriptionCount.value
    }

    @Test
    fun hoverIsIndependentOfPressPriorityAndRawEntersReachTheLatestMenuCallback() =
        withScene { scene, recomposer ->
            val menu = Source()
            val observer = Source()
            val label = mutableStateOf("first")
            val enters = mutableListOf<String>()
            var hovered = false
            var visual = VisualState.Default
            scene.setContent {
                val name = label.value
                val states = observer.collectVisualInteractions()
                hovered = states.isHovered
                visual = states.visualState(disabled = false)
                ListItemWithHover(
                    onClick = {},
                    text = { Box(Modifier.size(20.dp)) },
                    interaction = menu,
                    onHoverEnter = { enters.add(name) }
                )
            }
            var frame = 0L
            fun check(expected: VisualState, over: Boolean, vararg events: Interaction) {
                for (event in events) {
                    assertTrue(menu.tryEmit(event))
                    assertTrue(observer.tryEmit(event))
                }
                repeat(2) {
                    recomposer.performFrame(++frame * 16_000_000L)
                    scene.measureAndLayout()
                }
                assertEquals(1, menu.subscriptions)
                assertEquals(1, observer.subscriptions)
                assertEquals(expected, visual)
                assertEquals(over, hovered)
            }
            val press = PressInteraction.Press(Offset.Zero)
            val first = HoverInteraction.Enter()
            val second = HoverInteraction.Enter()
            check(VisualState.Default, false)
            check(VisualState.Pressed, false, press)
            check(VisualState.Pressed, true, first)
            label.value = "second"
            check(VisualState.Pressed, true)
            check(VisualState.Pressed, true, second, HoverInteraction.Exit(first))
            check(VisualState.Hovered, true, PressInteraction.Release(press))
            check(VisualState.Default, false, HoverInteraction.Exit(second))
            assertEquals(listOf("first", "second"), enters)
        }

    @Test
    fun ratingKeepsOneSubscriptionAndCommitsOnlyEditableReleases() = withScene { scene, recomposer ->
        val source = Source()
        val changes = mutableListOf<Float>()
        val readOnly = mutableStateOf(false)
        val disabled = mutableStateOf(false)
        val clear = mutableStateOf(false)
        scene.setContent {
            RatingControl(
                value = 2f,
                onValueChanged = { changes.add(it) },
                isClearEnabled = clear.value,
                disabled = disabled.value,
                isReadOnly = readOnly.value,
                interactionSource = source
            )
        }
        var frame = 0L
        fun settle() {
            repeat(2) {
                recomposer.performFrame(++frame * 16_000_000L)
                scene.measureAndLayout()
            }
            assertEquals(1, source.subscriptions)
        }
        fun press() = PressInteraction.Press(Offset(28f, 8f)).also { assertTrue(source.tryEmit(it)) }
        fun release(event: PressInteraction.Press) {
            assertTrue(source.tryEmit(PressInteraction.Release(event)))
            settle()
        }
        settle()
        release(press())
        val held = press()
        clear.value = true
        settle()
        release(held)
        assertTrue(source.tryEmit(PressInteraction.Cancel(press())))
        readOnly.value = true
        settle()
        release(press())
        readOnly.value = false
        disabled.value = true
        settle()
        release(press())
        assertEquals(listOf(2f, 0f), changes)
    }

    @Test
    fun expanderCardAndCaptionUseTheSameInteractionState() = withScene { scene, recomposer ->
        val source = Source()
        var surface = VisualState.Default
        var caption = VisualState.Default
        scene.setContent {
            val scheme = CardDefaults.cardColors()
            CardExpanderItem(
                onClick = {},
                heading = { Box(Modifier.size(10.dp)) },
                interactionSource = source,
                colors = VisualStateScheme {
                    surface = it
                    scheme.schemeFor(it)
                },
                captionColors = VisualStateScheme {
                    caption = it
                    Color.Black
                }
            )
        }
        var frame = 0L
        fun check(expected: VisualState, event: Interaction? = null) {
            if (event != null) assertTrue(source.tryEmit(event))
            repeat(2) {
                recomposer.performFrame(++frame * 16_000_000L)
                scene.measureAndLayout()
            }
            assertEquals(1, source.subscriptions)
            assertEquals(expected, surface)
            assertEquals(expected, caption)
        }
        val press = PressInteraction.Press(Offset.Zero)
        check(VisualState.Default)
        check(VisualState.Hovered, HoverInteraction.Enter())
        check(VisualState.Pressed, press)
        check(VisualState.Hovered, PressInteraction.Cancel(press))
    }

    @Test
    fun listIndicatorAnimatesInsideFixedBoundsWhileStandaloneStillCollapses() = withScene { scene, recomposer ->
        val selected = mutableStateOf(false)
        var measurements = 0
        var inlineSize = IntSize.Zero
        var standaloneSize = IntSize.Zero
        val probe = Modifier.layout { measurable, constraints ->
            measurements++
            val child = measurable.measure(constraints)
            layout(child.width, child.height) { child.place(0, 0) }
        }.onSizeChanged { inlineSize = it }
        val standaloneProbe = Modifier.onSizeChanged { standaloneSize = it }
        scene.setContent {
            Column {
                Box(probe) {
                    ListItemIndicator(selected.value, enabled = true)
                }
                Box(standaloneProbe) {
                    ListItemDefaults.Indicator(visible = selected.value)
                }
            }
        }
        fun render(ms: Int) = ImageBitmap(300, 300).also {
            recomposer.performFrame(1_000_000_000L + ms * 1_000_000L)
            scene.measureAndLayout()
            scene.draw(Canvas(it))
        }.toPixelMap()
        assertEquals(0f, render(0)[1, 8].alpha)
        assertEquals(IntSize(3, 16), inlineSize)
        assertEquals(IntSize(3, 0), standaloneSize)
        selected.value = true
        repeat(2) { render(16) }
        // Count frames within each transition. Changing the target also recomposes the test host.
        val enteringCount = measurements
        val middle = render(56)
        assertTrue(middle[1, 8].alpha > 0f)
        assertEquals(0f, middle[1, 0].alpha)
        assertTrue(render(300)[1, 2].alpha > 0f)
        assertEquals(IntSize(3, 16), standaloneSize)
        assertEquals(enteringCount, measurements)
        selected.value = false
        repeat(2) { render(320) }
        val exitingCount = measurements
        render(360)
        assertEquals(exitingCount, measurements)
        assertEquals(0f, render(600)[1, 8].alpha)
        assertEquals(IntSize(3, 0), standaloneSize)
        assertEquals(exitingCount, measurements)
    }
}
