package io.github.composefluent.component

import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.dp
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.scheme.VisualState
import io.github.composefluent.scheme.VisualStateScheme
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class, ExperimentalFluentApi::class)
class SharedInputInteractionTest {
    @Test
    fun customTabLayoutCanShareItsDividerObservation() = withScene { scene, recomposer ->
        val sources = List(3) { Source() }
        val shown = mutableStateOf(true)
        scene.setContent {
            if (shown.value) ProvideTabInteractions {
                val list = rememberLazyListState()
                val divider = rememberTabItemEndDividerController(list) { 0 }
                LazyRow(state = list) {
                    items(sources.size, key = { it }) { index ->
                        TabItem(
                            selected = index == 0,
                            onSelectedChanged = {},
                            modifier = Modifier.width(48.dp),
                            text = {},
                            interactionSource = sources[index],
                            endDividerVisible = divider.attach(index, sources[index])
                        )
                    }
                }
            }
        }
        var frame = 0L
        fun settle() = repeat(4) {
            recomposer.performFrame(++frame * 16_000_000L)
            scene.measureAndLayout()
        }
        settle()
        sources.forEach { assertEquals(1, it.subscriptions) }
        shown.value = false
        settle()
        sources.forEach { assertEquals(0, it.subscriptions) }
    }

    private class Source : MutableInteractionSource {
        override val interactions = MutableSharedFlow<Interaction>(extraBufferCapacity = 16)
        override suspend fun emit(interaction: Interaction) = interactions.emit(interaction)
        override fun tryEmit(interaction: Interaction) = interactions.tryEmit(interaction)
        val subscriptions get() = interactions.subscriptionCount.value
    }

    @Test
    fun itemAndDividerShareOnlyWhileMountedAndKeepHoverWhilePressed() = withScene { scene, recomposer ->
        val first = Source()
        val second = Source()
        val replacement = Source()
        val source = mutableStateOf(second)
        val mounted = mutableStateOf(true)
        val showTab = mutableStateOf(true)
        val showController = mutableStateOf(true)
        val external = mutableStateOf(false)
        var firstDivider = true
        var secondColor = VisualState.Default
        var externallyHovered = false
        scene.setContent {
            if (mounted.value) {
                val state = rememberLazyListState()
                val controller = rememberTabItemEndDividerController(state) { 0 }
                TabRow(state = state, selectedKey = { 0 }) {
                    items(2, key = { it }) { index ->
                        val interaction = if (index == 0) first else source.value
                        val divider = !showController.value || controller.attach(index, interaction)
                        if (index == 0) SideEffect { firstDivider = divider }
                        if (showTab.value) {
                            val colors = TabViewDefaults.defaultItemColors()
                            TabItem(
                                selected = index == 0,
                                onSelectedChanged = {},
                                endDividerVisible = divider,
                                interactionSource = interaction,
                                colors = VisualStateScheme {
                                    if (index == 1) secondColor = it
                                    colors.schemeFor(it)
                                },
                                text = { Box(Modifier.size(20.dp)) },
                                trailing = {
                                    // Gallery uses a separate external hover observer for the close button.
                                    if (external.value && index == 1) {
                                        val hover = interaction.collectIsHoveredAsState()
                                        val value = hover.value
                                        SideEffect { externallyHovered = value }
                                    }
                                }
                            )
                        } else Box(Modifier.size(40.dp))
                    }
                }
            }
        }
        var frame = 0L
        fun settle() = repeat(6) {
            recomposer.performFrame(++frame * 16_000_000L)
            scene.measureAndLayout()
        }
        settle()
        assertEquals(1, first.subscriptions)
        assertEquals(1, second.subscriptions)
        assertTrue(firstDivider)
        external.value = true
        settle()
        assertEquals(2, second.subscriptions)
        val hover = HoverInteraction.Enter()
        val press = PressInteraction.Press(Offset.Zero)
        second.tryEmit(hover)
        second.tryEmit(press)
        settle()
        assertTrue(externallyHovered)
        assertEquals(VisualState.Pressed, secondColor)
        assertEquals(false, firstDivider)
        external.value = false
        showController.value = false
        settle()
        assertEquals(1, second.subscriptions)
        second.tryEmit(PressInteraction.Release(press))
        settle()
        assertEquals(VisualState.Hovered, secondColor)
        showController.value = true
        settle()
        assertEquals(false, firstDivider)
        showTab.value = false
        settle()
        assertEquals(1, second.subscriptions)
        second.tryEmit(HoverInteraction.Exit(hover))
        settle()
        assertTrue(firstDivider)
        showTab.value = true
        source.value = replacement
        settle()
        assertEquals(0, second.subscriptions)
        assertEquals(1, replacement.subscriptions)
        replacement.tryEmit(HoverInteraction.Enter())
        settle()
        assertEquals(false, firstDivider)
        assertEquals(VisualState.Hovered, secondColor)
        mounted.value = false
        settle()
        assertEquals(0, first.subscriptions)
        assertEquals(0, replacement.subscriptions)
    }

    @Test
    fun rowsHaveIndependentLifetimesEvenWithTheSameSource() = withScene { scene, recomposer ->
        val source = Source()
        val count = mutableStateOf(2)
        scene.setContent {
            Column {
                repeat(count.value) {
                    val list = rememberLazyListState()
                    val controller = rememberTabItemEndDividerController(list) { 0 }
                    TabRow(state = list, selectedKey = { 0 }) {
                        item(key = 0) {
                            TabItem(
                                selected = true,
                                onSelectedChanged = {},
                                interactionSource = source,
                                endDividerVisible = controller.attach(0, source)
                            ) { Box(Modifier.size(20.dp)) }
                        }
                    }
                }
            }
        }
        var frame = 0L
        for (mounted in 2 downTo 0) {
            count.value = mounted
            repeat(4) {
                recomposer.performFrame(++frame * 16_000_000L)
                scene.measureAndLayout()
            }
            assertEquals(mounted, source.subscriptions)
        }
    }

    @Test
    fun thumbAndChevronKeepOneSubscriptionAndOverlappingPresses() = withScene { scene, recomposer ->
        val slider = Source()
        val thumb = Source()
        val button = Source()
        val editableIcon = Source()
        val state = SliderState(value = 0.5f, valueRange = 0f..1f)
        var buttonState = VisualState.Default
        scene.setContent {
            Column {
                BasicSlider(
                    state = state,
                    modifier = Modifier.width(180.dp),
                    interactionSource = slider,
                    rail = {},
                    track = {},
                    thumb = {
                        SliderDefaults.Thumb(
                            it, interactionSource = thumb, color = Color.Red,
                            draggingColor = Color.Blue, ringColor = Color.White, border = null
                        )
                    }
                )
                val colors = ButtonDefaults.buttonColors()
                DropDownButton(
                    onClick = {},
                    interaction = button,
                    buttonColors = VisualStateScheme {
                        buttonState = it
                        colors.schemeFor(it)
                    }
                ) { Box(Modifier.size(20.dp)) }
                EditableComboBoxDropDownIcon(editableIcon, enabled = true, onClick = {})
            }
        }
        var frame = 0L
        fun check(expected: VisualState, center: Color, vararg interactions: Interaction) {
            for (interaction in interactions) {
                thumb.tryEmit(interaction)
                button.tryEmit(interaction)
                editableIcon.tryEmit(interaction)
            }
            repeat(3) {
                recomposer.performFrame(++frame * 16_000_000L)
                scene.measureAndLayout()
            }
            val image = ImageBitmap(300, 300)
            scene.draw(Canvas(image))
            assertEquals(center, image.toPixelMap()[90, 16])
            assertEquals(expected, buttonState)
            assertEquals(1, button.subscriptions)
            assertEquals(1, editableIcon.subscriptions)
            assertEquals(1, thumb.subscriptions)
            assertEquals(1, slider.subscriptions)
        }
        val first = PressInteraction.Press(Offset.Zero)
        val second = PressInteraction.Press(Offset.Zero)
        check(VisualState.Default, Color.Red)
        check(VisualState.Focused, Color.Red, FocusInteraction.Focus())
        check(VisualState.Hovered, Color.Red, HoverInteraction.Enter())
        check(VisualState.Pressed, Color.Blue, first, second, PressInteraction.Cancel(first))
        check(VisualState.Hovered, Color.Red, PressInteraction.Release(second))
    }

    @Test
    fun splitButtonKeepsIndependentActions() = withScene { scene, recomposer ->
        var primary = 0
        var flyout = 0
        scene.setContent {
            SplitButton(onClick = { primary++ }, flyoutClick = { flyout++ }) {
                Box(Modifier.size(48.dp, 32.dp))
            }
        }
        recomposer.performFrame(16_000_000L)
        scene.measureAndLayout()
        for (x in listOf(15f, 65f)) {
            val point = Offset(x, 16f)
            scene.sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
        }
        assertEquals(1, primary)
        assertEquals(1, flyout)
    }

    @Test
    fun colorFieldUsesOrdinaryTextFieldSubscriptionsAndDefersSyncUntilBlur() = withScene { scene, recomposer ->
        val reference = Source()
        val color = Source()
        val input = FocusRequester()
        val other = FocusRequester()
        val value = mutableStateOf(12)
        val state = TextFieldState("12")
        var displayed = ""
        val format = OutputTransformation { displayed = asCharSequence().toString() }
        scene.setContent {
            Column {
                ColorValueTextField(
                    value = value.value,
                    onValueChange = { error("Formatting was reported as an edit") },
                    format = { it.toString() },
                    parse = { it.toIntOrNull() },
                    modifier = Modifier.focusRequester(input),
                    interactionSource = color,
                    outputTransformation = format
                )
                TextField(state, interactionSource = reference)
                Box(Modifier.size(20.dp).focusRequester(other).focusable())
            }
        }
        var frame = 0L
        fun check(expected: String) {
            repeat(4) {
                recomposer.performFrame(++frame * 16_000_000L)
                scene.measureAndLayout()
            }
            assertEquals(reference.subscriptions, color.subscriptions)
            assertEquals(expected, displayed)
        }
        check("12")
        assertTrue(input.requestFocus())
        check("12")
        value.value = 49
        check("12")
        assertTrue(other.requestFocus())
        check("49")
    }
}
