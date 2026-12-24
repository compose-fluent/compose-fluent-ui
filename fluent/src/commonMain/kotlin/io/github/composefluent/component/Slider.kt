package io.github.composefluent.component

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalDragOrCancellation
import androidx.compose.foundation.gestures.awaitVerticalDragOrCancellation
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.PopupProperties
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.FluentTheme
import io.github.composefluent.animation.FluentDuration
import io.github.composefluent.animation.FluentEasing
import io.github.composefluent.background.BackgroundSizing
import io.github.composefluent.background.Layer
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A composable that displays a slider, allowing the user to select a value from a continuous range.
 *
 * This slider provides visual feedback through a rail, track, and thumb, and can also display tick marks
 * for discrete steps. It supports snapping to these steps and displaying a tooltip with the selected
 * value.
 *
 * @param value The current value of the slider.
 * @param onValueChange Called when the value is changed by the user.
 * @param modifier Modifier for the slider.
 * @param enabled Whether the slider is enabled for user interaction.
 * @param valueRange The range of values the slider can take.
 * @param steps The number of discrete steps between the start and end of the value range.
 *              If 0, the slider is continuous.
 * @param snap Whether the slider should snap to the nearest step value. Defaults to true if steps > 0.
 * @param orientation Vertical sliders increase from bottom to top.
 * @param tickSteps Number of interior marks, independent of snapping. Enable [showTickMark] to draw them.
 * @param showTickMark Whether to display tick marks along the rail. Defaults to true if steps > 0.
 * @param onValueChangeFinished Called when the user finishes interacting with the slider.
 *                              It will receive the value of the slider when interaction ended.
 * @param tooltipContent A composable function that provides the content for the tooltip.
 *                       It receives a [SliderState] as a parameter.
 * @param interactionSource The [MutableInteractionSource] representing the stream of interactions for this Slider.
 */
@Composable
fun Slider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    snap: Boolean = steps != 0,
    showTickMark: Boolean = steps != 0,
    onValueChangeFinished: ((Float) -> Unit)? = null,
    tooltipContent: @Composable (SliderState) -> Unit = { SliderDefaults.Tooltip(it, snap = snap) },
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    orientation: Orientation = Orientation.Horizontal,
    tickSteps: Int = steps,
) {
    Slider(
        state = rememberSliderState(value, steps, snap, valueRange, onValueChange, onValueChangeFinished),
        modifier = modifier,
        enabled = enabled,
        showTickMark = showTickMark,
        tooltipContent = tooltipContent,
        interactionSource = interactionSource,
        orientation = orientation,
        tickSteps = tickSteps
    )
}

/**
 * A composable function that displays a slider with a customizable state.
 *
 * @param state The state of the slider, including the current value, steps, snap behavior, and value range.
 * @param modifier Modifier to be applied to the slider.
 * @param enabled Whether the slider is enabled or disabled.
 * @param orientation Vertical sliders increase from bottom to top.
 * @param tickSteps Number of interior marks, independent of snapping. Enable [showTickMark] to draw them.
 * @param showTickMark Whether to show tick marks along the slider rail. Defaults to true if steps are greater than 0.
 * @param tooltipContent A composable function that defines the content of the tooltip that appears when dragging the thumb.
 * It receives the current [SliderState] as a parameter. Defaults to a basic tooltip showing the current value.
 * @param interactionSource The [MutableInteractionSource] representing the stream of [Interaction]s for this slider.
 */
@Composable
fun Slider(
    state: SliderState,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    showTickMark: Boolean = state.steps != 0,
    tooltipContent: @Composable (SliderState) -> Unit = { SliderDefaults.Tooltip(it, snap = state.snap) },
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    orientation: Orientation = Orientation.Horizontal,
    tickSteps: Int = state.steps,
) {
    SliderImpl(
        orientation = orientation,
        state = state,
        modifier = modifier,
        enabled = enabled,
        interactionSource = interactionSource,
        rail = { state ->
            SliderDefaults.Rail(
                state = state,
                enabled = enabled,
                showTick = showTickMark,
                tickSteps = tickSteps
            )
        },
        track = { state ->
            SliderDefaults.Track(state, enabled = enabled)
        },
        thumb = { state ->
            SliderDefaults.Thumb(state, enabled = enabled, label = tooltipContent)
        }
    )
}

/**
 * A basic slider component that allows users to select a value from a range.
 *
 * This slider provides a foundation for creating custom sliders with different styles and behaviors.
 * It handles the core logic of value selection, snapping, and interaction, while allowing you to
 * define the visual appearance of the slider rail, track, and thumb.
 *
 * @param value The current value of the slider.
 * @param onValueChange Callback that is triggered when the slider's value changes.
 * @param modifier Modifier for styling and layout customization of the slider.
 * @param enabled Controls whether the slider is enabled or disabled.
 * @param valueRange The range of values the slider can represent.
 * @param steps The number of discrete steps in the slider's value range. A value of 0 means continuous range.
 * @param snap Whether the slider should snap to the nearest step value during interaction.
 * @param onValueChangeFinished Callback that is triggered when the user finishes interacting with the slider.
 * @param interactionSource The [MutableInteractionSource] representing the stream of interactions for the slider.
 * @param rail Composable function to draw the slider's rail.
 * @param track Composable function to draw the slider's track (the portion indicating the selected value).
 * @param thumb Composable function to draw the slider's thumb (the draggable element).
 */
@Composable
fun BasicSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    snap: Boolean = steps != 0,
    onValueChangeFinished: ((Float) -> Unit)? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    rail: @Composable (SliderState) -> Unit,
    track: @Composable (SliderState) -> Unit,
    thumb: @Composable (SliderState) -> Unit,
) {
    SliderImpl(
        modifier = modifier,
        state = rememberSliderState(value, steps, snap, valueRange, onValueChange, onValueChangeFinished),
        enabled = enabled,
        interactionSource = interactionSource,
        rail = rail,
        track = track,
        thumb = thumb
    )
}

/**
 * A basic slider without any default styling.
 *
 * This composable provides a foundational slider implementation, allowing for full customization
 * of the rail, track, and thumb components. It is intended for cases where the default
 * [Slider] does not meet specific design or functionality requirements.
 *
 * @param state The current state of the slider, which manages the value, steps, snapping, and
 *              drag behavior.
 * @param modifier Modifier for the slider layout.
 * @param enabled Whether the slider is enabled for interaction.
 * @param interactionSource The [MutableInteractionSource] representing the stream of Interactions
 *                          for this slider. You will usually create and pass in your own
 *                          remembered instance.
 * @param rail A composable function to render the slider's rail. It receives the [SliderState] as a parameter.
 * @param track A composable function to render the slider's track (the filled portion). It receives the [SliderState] as a parameter.
 * @param thumb A composable function to render the slider's thumb (the draggable element). It receives the [SliderState] as a parameter.
 */
@Composable
fun BasicSlider(
    state: SliderState,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    rail: @Composable (SliderState) -> Unit,
    track: @Composable (SliderState) -> Unit,
    thumb: @Composable (SliderState) -> Unit,
) {
    SliderImpl(
        modifier = modifier,
        state = state,
        enabled = enabled,
        interactionSource = interactionSource,
        rail = rail,
        track = track,
        thumb = thumb
    )
}

@Composable
private fun rememberSliderState(
    value: Float,
    steps: Int,
    snap: Boolean,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: ((Float) -> Unit)?
): SliderState {
    val state = remember(steps, valueRange, snap) { SliderState(value, steps, snap, valueRange = valueRange) }
    state.value = value
    state.onValueChangeFinished = onValueChangeFinished
    state.onValueChange = onValueChange
    return state
}

private val LocalVerticalSlider = staticCompositionLocalOf { false }
private val LocalSliderKeyboardFocus = compositionLocalOf { false }

@Composable
private fun SliderImpl(
    orientation: Orientation = Orientation.Horizontal,
    state: SliderState,
    modifier: Modifier = Modifier,
    enabled: Boolean,
    interactionSource: MutableInteractionSource,
    rail: @Composable (SliderState) -> Unit,
    track: @Composable (SliderState) -> Unit,
    thumb: @Composable (SliderState) -> Unit,
) {
    val vertical = orientation == Orientation.Vertical
    val rtl = !vertical && LocalLayoutDirection.current == LayoutDirection.Rtl
    val focus = rememberKeyboardFocus()
    val focusRequester = remember { FocusRequester() }

    Box(
        content = {
            CompositionLocalProvider(
                LocalVerticalSlider provides vertical,
                LocalSliderKeyboardFocus provides focus.visible
            ) {
                rail(state)
                track(state)
                thumb(state)
            }
        },
        contentAlignment = Alignment.CenterStart,
        propagateMinConstraints = true,
        modifier = modifier
            .then(
                if (vertical) Modifier.width(32.dp).defaultMinSize(minHeight = 120.dp)
                else Modifier.height(32.dp).defaultMinSize(minWidth = 120.dp)
            )
            .layout { measurable, constraints ->
                val placeable = measurable.measure(
                    if (vertical) constraints.copy(maxHeight = constraints.minHeight)
                    else constraints.copy(maxWidth = constraints.minWidth)
                )
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            }
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(
                    state.value, state.valueRange, if (state.snap) state.steps else 0
                )
                if (!enabled) disabled()
                else setProgress { state.commitValue(it) }
            }
            .keyboardFocusOutline(focus)
            .onKeyEvent { event ->
                if (!enabled || state.isDragging) return@onKeyEvent false
                val range = state.valueRange
                val target = when (event.key) {
                    Key.MoveHome -> range.start
                    Key.MoveEnd -> range.endInclusive
                    Key.DirectionRight -> state.increment(!rtl)
                    Key.DirectionLeft -> state.increment(rtl)
                    Key.DirectionUp -> state.increment(true)
                    Key.DirectionDown -> state.increment(false)
                    else -> return@onKeyEvent false
                }
                if (event.type == KeyEventType.KeyDown) state.commitValue(target)
                true
            }
            .focusRequester(focusRequester)
            .focusable(
                enabled = enabled,
                interactionSource = interactionSource
            )
            .pointerInput(enabled, state, interactionSource, rtl, vertical) {
                if (enabled) awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()

                    focusRequester.requestFocus()

                    val press = PressInteraction.Press(down.position)
                    interactionSource.tryEmit(press)

                    var released = false
                    try {
                        val length = if (vertical) size.height else size.width
                        val position = when {
                            vertical -> Offset(length - down.position.y, down.position.x)
                            rtl -> down.position.copy(x = length - down.position.x)
                            else -> down.position
                        }
                        state.startDragging(position, length, this@pointerInput)
                        var change: PointerInputChange = down
                        while (change.pressed) {
                            val next = if (vertical) awaitVerticalDragOrCancellation(change.id)
                            else awaitHorizontalDragOrCancellation(change.id)
                            change = next ?: break
                            val delta = change.positionChange()
                            change.consume()
                            val distance = when {
                                vertical -> -delta.y
                                rtl -> -delta.x
                                else -> delta.x
                            }
                            if (distance != 0f) {
                                state.updateDelta(Offset(distance, 0f), length, this@pointerInput)
                            }
                        }
                        released = !change.pressed
                    } finally {
                        interactionSource.tryEmit(
                            if (released) PressInteraction.Release(press) else PressInteraction.Cancel(press)
                        )
                        state.stopDragging(released)
                    }
                }
            }
    )
}

/**
 * [SliderState] holds the state of the [Slider] composable.
 *
 * @param value The initial value of the slider.
 * @param steps The number of discrete steps in the slider. If 0, the slider is continuous.
 * @param snap Whether the slider should snap to the nearest step during interaction. Defaults to `true` if `steps > 0`, `false` otherwise.
 * @param onValueChangeFinished A callback to be invoked when the user finishes interacting with the slider.
 *   The callback receives the final value of the slider.
 * @param valueRange The range of values that the slider can represent.
 */
class SliderState(
    value: Float = 0f,
    val steps: Int = 0,
    val snap: Boolean = steps != 0,
    var onValueChangeFinished: ((Float) -> Unit)? = null,
    val valueRange: ClosedFloatingPointRange<Float>
) {
    /**
     * An array of fractions representing the positions of each step along the slider's track.
     * The array includes the start (0.0f) and end (1.0f) positions, as well as the intermediate step positions.
     * Used for snapping the slider's thumb to discrete values when steps are enabled.
     */
    val stepFractions = getStepFractions(steps)

    private var valueState by mutableFloatStateOf(value.coerceIn(valueRange))
    internal var onValueChange: ((Float) -> Unit)? = null

    /**
     * The current value of the slider. If the new value is outside of [valueRange], it will be
     * coerced to the closest value inside the range.
     *
     * @throws IllegalArgumentException if the [valueRange] is empty.
     */
    var value: Float
        set(newVal) {
            val coercedValue = newVal.coerceIn(valueRange.start, valueRange.endInclusive)
            valueState = coercedValue

            // When the value is updated externally (not by user dragging), synchronize
            if (!isDragging) {
                rawFraction = valueToFraction(coercedValue, valueRange)
            }
        }
        get() = valueState

    /**
     * Whether the slider is currently being dragged.
     */
    var isDragging by mutableStateOf(false)
        private set

    /**
     * Logical pointer position. The x component measures distance from the minimum along either axis.
     * This offset is used to accumulate the delta during dragging, it's not converted to user space yet.
     * Relating to component size, for accumulating offset delta
     */
    var rawOffset by mutableStateOf(Offset.Zero)
        private set

    /**
     * The current fraction of the slider's progress, without any scaling or consideration of
     * the component's size. This is a value between 0.0 and 1.0, representing the relative
     * position of the thumb along the track, regardless of the track's actual length.
     */
    var rawFraction by mutableStateOf(valueToFraction(valueState, valueRange))
        private set

    internal fun increment(increase: Boolean): Float {
        val intervals = if (snap && steps > 0) steps + 1 else 100
        val delta = (valueRange.endInclusive - valueRange.start) / intervals
        return if (increase) value + delta else value - delta
    }

    internal fun commitValue(requested: Float): Boolean {
        if (!requested.isFinite() || isDragging) return false
        val bounded = requested.coerceIn(valueRange)
        val next = if (snap && steps > 0) snapToNearestTickValue(bounded) else bounded
        if (value == next) return false
        value = next
        onValueChange?.invoke(next)
        onValueChangeFinished?.invoke(next)
        return true
    }

    internal fun startDragging(downOffset: Offset, width: Int, density: Density) {
        isDragging = true
        val center = fractionToOffset(rawFraction, width, density)
        // Keep the grab point when pressing the thumb. Track presses seek immediately.
        if (abs(downOffset.x - center) <= with(density) { ThumbRadius.toPx() }) {
            rawOffset = downOffset.copy(x = center)
        } else {
            rawOffset = downOffset
            updateValue(width, density)
        }
    }

    internal fun updateDelta(delta: Offset, width: Int, density: Density) {
        rawOffset = rawOffset.copy(x = rawOffset.x + delta.x)
        updateValue(width, density)
    }

    private fun updateValue(width: Int, density: Density) {
        // Accumulate pointer motion independently of the snapped thumb.
        val fraction = offsetToFraction(rawOffset, width, density)
        val next = if (snap && steps > 0) {
            val index = (fraction * stepFractions.lastIndex).roundToInt()
            rawFraction = stepFractions[index]
            stepValue(index)
        } else {
            rawFraction = fraction
            lerp(valueRange.start, valueRange.endInclusive, fraction)
        }
        if (next != value) {
            value = next
            onValueChange?.invoke(value)
        }
    }

    internal fun stopDragging(released: Boolean) {
        isDragging = false
        rawFraction = valueToFraction(value, valueRange)
        if (released) onValueChangeFinished?.invoke(value)
    }

    internal fun snapToNearestTickValue(value: Float): Float {
        val index = (valueToFraction(value, valueRange) * stepFractions.lastIndex).roundToInt()
        return stepValue(index)
    }

    private fun stepValue(index: Int): Float {
        // Compute the value from the index before rounding to Float (e.g. 29 of 100).
        val start = valueRange.start.toDouble()
        return (start + (valueRange.endInclusive - start) * index / stepFractions.lastIndex).toFloat()
    }

    /**
     * Calculates the nearest value to the current [value] from the predefined step fractions.
     *
     * @return The nearest value to the current [value] based on the defined step fractions.
     */
    fun nearestValue(): Float = snapToNearestTickValue(value)
}

private fun getStepFractions(steps: Int): FloatArray {
    require(steps >= 0) { "steps must be non-negative" }
    return FloatArray(steps + 2) {
        it.toFloat() / (steps + 1)
    }
}

private fun fractionToOffset(fraction: Float, width: Int, density: Density): Float {
    val thumbRadius = with(density) { ThumbRadius.toPx() }
    return lerp(thumbRadius, width - thumbRadius, fraction)
}

@Stable
private fun offsetToFraction(offset: Offset, width: Int, density: Density): Float {
    val thumbRadius = with(density) { ThumbRadius.toPx() }

    return valueToFraction(offset.x, thumbRadius..(width - thumbRadius)).coerceIn(0f, 1f)
}

@Stable
private fun valueToFraction(
    value: Float, valueRange: ClosedFloatingPointRange<Float>
): Float {
    val span = valueRange.endInclusive - valueRange.start
    return if (span > 0f) ((value - valueRange.start) / span).coerceIn(0f, 1f) else 0f
}

/**
 * Contains the default values used for the [Slider] and its components.
 */
object SliderDefaults {

    /**
     * The track of the slider, which displays the progress of the slider.
     *
     * @param state The state of the slider.
     * @param modifier The modifier to apply to this layout.
     * @param enabled Controls the enabled state of the track. When `false`, the track will be displayed in a disabled state.
     * @param color The color of the track when enabled.
     * @param disabledColor The color of the track when disabled.
     * @param shape The shape of the track.
     */
    @Composable
    fun Track(
        state: SliderState,
        modifier: Modifier = Modifier,
        enabled: Boolean = true,
        color: Color = FluentTheme.colors.fillAccent.default,
        disabledColor: Color = FluentTheme.colors.fillAccent.disabled,
        shape: Shape = CircleShape
    ) {
        val vertical = LocalVerticalSlider.current
        Spacer(
            modifier = modifier
                .layout { measurable, constraints ->
                    val width = constraints.maxWidth
                    val height = constraints.maxHeight
                    val length = if (vertical) height else width
                    val filled = fractionToOffset(state.rawFraction, length, this).roundToInt().coerceIn(0, length)
                    val placeable = measurable.measure(
                        if (vertical) Constraints.fixed(width, filled) else Constraints.fixed(filled, height)
                    )
                    layout(width, height) {
                        placeable.placeRelative(0, if (vertical) height - filled else 0)
                    }
                }
                .then(if (vertical) Modifier.requiredWidth(4.dp) else Modifier.requiredHeight(4.dp))
                .background(if (enabled) color else disabledColor, shape)
        )
    }

    private val TickThickness = 1.dp
    private val TickHeight = 4.dp
    private val TickGap = 6.dp

    /**
     * The rail of the slider, can be use alone, normally include tick mark on top of it.
     *
     * @param state the state of the slider.
     * @param modifier the [Modifier] to be applied to this rail.
     * @param enabled controls the enabled state of the slider. When `false`, this rail will
     * be appear disabled, it won't respond to user input.
     * @param tickSteps Number of interior marks to draw, independent of the snap intervals.
     * @param showTick if true will show tick mark, default true when [SliderState.steps] > 0.
     * @param showTopTick if true will show tick mark on the top, default true.
     * @param color the color of this rail, default `controlStrong.default`.
     * @param disabledColor the color of this rail when disabled, default `controlStrong.default`.
     * @param border the border of this rail, default `controlStrong.default` in dark mode and light mode.
     * @param shape the shape of this rail, default `CircleShape`.
     */
    @Composable
    fun Rail(
        state: SliderState,
        modifier: Modifier = Modifier,
        enabled: Boolean = true,
        showTick: Boolean = state.steps > 0,
        showTopTick: Boolean = true,
        color: Color = FluentTheme.colors.controlStrong.default,
        disabledColor: Color = FluentTheme.colors.controlStrong.default,
        border: BorderStroke? = BorderStroke(
            1.dp, if (FluentTheme.colors.darkMode) FluentTheme.colors.stroke.controlStrong.default
            else FluentTheme.colors.controlStrong.default
        ),
        shape: Shape = CircleShape,
        tickSteps: Int = state.steps
    ) {
        val vertical = LocalVerticalSlider.current
        Box(modifier, propagateMinConstraints = true) {
            val color = if (enabled) color else disabledColor

            Layer(
                modifier = if (vertical) Modifier.requiredWidth(4.dp) else Modifier.requiredHeight(4.dp),
                shape = shape,
                color = color,
                border = border,
                backgroundSizing = BackgroundSizing.InnerBorderEdge,
                content = {}
            )

            if (showTick && tickSteps > 0) Tick(
                modifier = Modifier.matchParentSize(),
                color = color,
                state = state,
                showTopTick = showTopTick,
                tickSteps = tickSteps
            )
        }
    }

    /**
     * Draws tick marks on the slider rail.
     *
     * @param modifier The modifier to be applied to the tick marks.
     * @param color The color of the tick marks.
     * @param state The [SliderState] that holds the state of the slider.
     * @param tickSteps Number of interior marks to draw.
     * @param showTopTick Whether to show the ticks on the top side of the rail.
     */
    @Composable
    fun Tick(
        modifier: Modifier,
        color: Color,
        state: SliderState,
        showTopTick: Boolean,
        tickSteps: Int = state.steps
    ) {
        val vertical = LocalVerticalSlider.current
        Canvas(modifier) {
            val length = if (vertical) size.height else size.width
            val center = (if (vertical) size.width else size.height) / 2f
            val gap = TickGap.toPx()
            val height = TickHeight.toPx()
            for (i in 0..(tickSteps + 1)) {
                val fraction = i.toFloat() / (tickSteps + 1)
                val pos = ThumbRadius.toPx() + (length - ThumbSize.toPx()) * fraction
                fun point(distance: Float) = if (vertical) Offset(center + distance, length - pos)
                    else Offset(pos, center + distance)
                drawLine(color, point(gap), point(gap + height), TickThickness.toPx())
                if (showTopTick) drawLine(color, point(-gap), point(-gap - height), TickThickness.toPx())
            }
        }
    }

    /**
     * The thumb used in [Slider].
     *
     * @param state The [SliderState] of the slider.
     * @param label The composable lambda to render the label of the thumb, it is visible when thumb is dragging.
     * @param modifier The [Modifier] to be applied to the thumb.
     * @param enabled Controls the enabled state of the thumb. When `false`, this thumb will not respond to user input,
     *   and it will appear visually disabled.
     * @param interactionSource The [MutableInteractionSource] representing the stream of [Interaction]s
     *   for this thumb. You can create and pass in your own remembered [MutableInteractionSource] if
     *   you want to observe [Interaction]s and customize the appearance / behavior of this thumb in
     *   different [Interaction]s.
     * @param shape The [Shape] of the thumb.
     * @param border The [BorderStroke] of the thumb. If `null`, no border will be drawn.
     * @param ringColor The color of the thumb's outer ring.
     * @param color The default color of the inner thumb.
     * @param draggingColor The color of the inner thumb when it is being dragged.
     * @param disabledColor The color of the inner thumb when it is disabled.
     */
    @OptIn(ExperimentalFluentApi::class, ExperimentalFoundationApi::class)
    @Composable
    fun Thumb(
        state: SliderState,
        label: @Composable (state: SliderState) -> Unit = { Tooltip(state) },
        modifier: Modifier = Modifier,
        enabled: Boolean = true,
        interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
        shape: Shape = CircleShape,
        border: BorderStroke? = BorderStroke(1.dp, FluentTheme.colors.borders.circle),
        ringColor: Color = FluentTheme.colors.controlSolid.default,
        color: Color = FluentTheme.colors.fillAccent.default,
        draggingColor: Color = FluentTheme.colors.fillAccent.tertiary,
        disabledColor: Color = FluentTheme.colors.fillAccent.disabled
    ) {
        val hovered by interactionSource.collectIsHoveredAsState()
        val pressed by interactionSource.collectIsPressedAsState()

        val vertical = LocalVerticalSlider.current
        val keyboardFocus = LocalSliderKeyboardFocus.current
        var thumbVisible by remember { mutableStateOf(false) }
        FlyoutAnchorScope {
            Layer(
                modifier = modifier
                    .flyoutAnchor()
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                        val width = constraints.maxWidth
                        val height = constraints.maxHeight
                        val length = if (vertical) height else width
                        val density = this
                        layout(width, height) {
                            val center = fractionToOffset(state.rawFraction, length, density)
                            val x = if (vertical) width / 2f else center
                            val y = if (vertical) height - center else height / 2f
                            placeable.placeRelative(
                                (x - placeable.width / 2f).roundToInt(),
                                (y - placeable.height / 2f).roundToInt()
                            )
                        }
                    }
                    .requiredSize(ThumbSizeWithBorder)
                    .onGloballyPositioned { thumbVisible = !it.boundsInRoot().isEmpty }
                    .hoverable(interactionSource, enabled),
                shape = shape,
                color = ringColor,
                border = border,
                backgroundSizing = BackgroundSizing.InnerBorderEdge
            ) {
                Box(contentAlignment = Alignment.Center) {
                    // Inner Thumb
                    Box(
                        Modifier.size(
                            animateDpAsState(
                                when {
                                    pressed || state.isDragging -> InnerThumbPressedSize
                                    hovered -> InnerThumbHoverSize
                                    else -> InnerThumbSize
                                },
                                tween(
                                    FluentDuration.QuickDuration,
                                    easing = FluentEasing.FastInvokeEasing
                                )
                            ).value
                        ).background(
                            when {
                                !enabled -> disabledColor
                                pressed || state.isDragging -> draggingColor
                                else -> color
                            }, shape
                        )
                    )
                }
                if (enabled && thumbVisible && (state.isDragging || keyboardFocus)) {
                    Popup(
                        properties = PopupProperties(focusable = false),
                        popupPositionProvider = rememberTooltipPositionProvider(
                            state = null,
                            placement = if (vertical) TooltipPlacement.Start else TooltipPlacement.Top
                        ),
                        content = {
                            TooltipBoxDefaults.Tooltip(
                                visibleState = remember { MutableTransitionState(true) },
                                content = { label(state) },
                                modifier = Modifier.flyoutAnchor()
                            )
                        }
                    )
                }
            }
        }
    }

    /**
     * A composable function that displays a tooltip for a slider.
     *
     * @param state The [SliderState] object that holds the current state of the slider.
     * @param snap Whether to snap the tooltip value to the nearest tick mark. If true, the tooltip
     * will display the snapped value. Otherwise, it will display the current value. Defaults to the `snap` value in the [SliderState].
     */
    @Composable
    fun Tooltip(state: SliderState, snap: Boolean = state.snap) {
        val value = if (snap && state.steps > 0) state.nearestValue() else state.value
        Text(value.toString().removeSuffix(".0"))
    }
}

private val ThumbSize = 20.dp
private val ThumbSizeWithBorder = ThumbSize + 2.dp
private val ThumbRadius = ThumbSize / 2
private val InnerThumbSize = 12.dp
private val InnerThumbHoverSize = 14.dp
private val InnerThumbPressedSize = 10.dp
