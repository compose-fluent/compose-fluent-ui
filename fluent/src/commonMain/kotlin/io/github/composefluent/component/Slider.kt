package io.github.composefluent.component

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.PopupProperties
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.FluentTheme
import io.github.composefluent.animation.FluentEasing
import io.github.composefluent.background.BackgroundSizing
import io.github.composefluent.background.Layer
import io.github.composefluent.scheme.collectVisualInteractions
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.roundToLong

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
 * @param orientation Vertical sliders increase from bottom to top by default.
 * @param smallChange Arrow key increment in value units. Defaults to one snap interval or 1% of a continuous range.
 * @param isDirectionReversed Reverses the direction of increasing values for pointer and arrow key input.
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
    smallChange: Float? = null,
    isDirectionReversed: Boolean = false,
) {
    Slider(
        state = rememberSliderState(value, steps, snap, valueRange, onValueChange, onValueChangeFinished),
        modifier = modifier,
        enabled = enabled,
        showTickMark = showTickMark,
        tooltipContent = tooltipContent,
        interactionSource = interactionSource,
        orientation = orientation,
        tickSteps = tickSteps,
        smallChange = smallChange,
        isDirectionReversed = isDirectionReversed
    )
}

/**
 * A composable function that displays a slider with a customizable state.
 *
 * @param state The state of the slider, including the current value, steps, snap behavior, and value range.
 * @param modifier Modifier to be applied to the slider.
 * @param enabled Whether the slider is enabled or disabled.
 * @param orientation Vertical sliders increase from bottom to top by default.
 * @param smallChange Arrow key increment in value units. Defaults to one snap interval or 1% of a continuous range.
 * @param isDirectionReversed Reverses the direction of increasing values for pointer and arrow key input.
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
    smallChange: Float? = null,
    isDirectionReversed: Boolean = false,
) {
    SliderImpl(
        orientation = orientation,
        smallChange = smallChange,
        isDirectionReversed = isDirectionReversed,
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
private val LocalSliderReversed = staticCompositionLocalOf { false }
private val LocalSliderHovered = compositionLocalOf { false }
private val LocalSliderKeyboardFocus = compositionLocalOf { false }

@Composable
private fun SliderImpl(
    orientation: Orientation = Orientation.Horizontal,
    smallChange: Float? = null,
    isDirectionReversed: Boolean = false,
    state: SliderState,
    modifier: Modifier = Modifier,
    enabled: Boolean,
    interactionSource: MutableInteractionSource,
    rail: @Composable (SliderState) -> Unit,
    track: @Composable (SliderState) -> Unit,
    thumb: @Composable (SliderState) -> Unit,
) {
    require(smallChange == null || (smallChange.isFinite() && smallChange > 0f)) {
        "smallChange must be finite and positive"
    }
    val vertical = orientation == Orientation.Vertical
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val reverseHorizontal = rtl xor isDirectionReversed
    val reversePointer = if (vertical) !isDirectionReversed else reverseHorizontal
    val hovered by interactionSource.collectIsHoveredAsState()
    val focus = rememberKeyboardFocus()
    val focusRequester = remember { FocusRequester() }

    Box(
        content = {
            CompositionLocalProvider(
                LocalVerticalSlider provides vertical,
                LocalSliderReversed provides isDirectionReversed,
                LocalSliderHovered provides hovered,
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
            .hoverable(interactionSource, enabled)
            .keyboardFocusOutline(focus, horizontalGap = 6.dp, verticalGap = (-1).dp)
            .onKeyEvent { event ->
                if (!enabled || state.isDragging) return@onKeyEvent false
                val range = state.valueRange
                val target = when (event.key) {
                    Key.MoveHome -> range.start
                    Key.MoveEnd -> range.endInclusive
                    Key.DirectionRight -> state.increment(!reverseHorizontal, smallChange)
                    Key.DirectionLeft -> state.increment(reverseHorizontal, smallChange)
                    Key.DirectionUp -> state.increment(!isDirectionReversed, smallChange)
                    Key.DirectionDown -> state.increment(isDirectionReversed, smallChange)
                    else -> return@onKeyEvent false
                }
                if (event.type == KeyEventType.KeyDown) state.commitValue(target, snapToStep = smallChange == null)
                true
            }
            .focusRequester(focusRequester)
            .focusable(
                enabled = enabled,
                interactionSource = interactionSource
            )
            .pointerInput(enabled, state, interactionSource, reversePointer, vertical) {
                if (enabled) awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()

                    focusRequester.requestFocus()

                    val press = PressInteraction.Press(down.position)
                    interactionSource.tryEmit(press)

                    var released = false
                    try {
                        val length = if (vertical) size.height else size.width
                        val point = if (vertical) Offset(down.position.y, down.position.x) else down.position
                        val position = if (reversePointer) point.copy(x = length - point.x) else point
                        state.startDragging(position, length, this@pointerInput)
                        var change: PointerInputChange = down
                        while (change.pressed) {
                            val next = if (vertical) awaitVerticalDragOrCancellation(change.id)
                            else awaitHorizontalDragOrCancellation(change.id)
                            change = next ?: break
                            val delta = change.positionChange()
                            change.consume()
                            val movement = if (vertical) delta.y else delta.x
                            val distance = if (reversePointer) -movement else movement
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
    init {
        require(steps in 0..(Int.MAX_VALUE - 2)) { "steps must leave room for both endpoints" }
    }

    /**
     * Fractions of all steps, including both endpoints. Only materialized for callers that
     * need the full list. Snapping and drawing work directly from the number of intervals.
     */
    val stepFractions: FloatArray by lazy {
        FloatArray(steps + 2) { it.toFloat() / (steps + 1) }
    }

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
     * Visual thumb position between 0 and 1. During a drag it follows the pointer continuously
     * while [value] reports the nearest step. It returns to the selected step on release.
     */
    var rawFraction by mutableFloatStateOf(valueToFraction(valueState, valueRange))
        private set

    internal fun increment(increase: Boolean, smallChange: Float? = null): Float {
        if (smallChange != null) {
            // Arrow keys can use a different grid from pointer snapping. Don't skip a partial last interval.
            val change = smallChange.toDouble()
            val index = value / change
            if (!increase && value == valueRange.endInclusive) {
                val previous = (floor(index) * change).toFloat()
                if (previous < value) return previous.coerceIn(valueRange)
            }
            val target = ceil(index - 0.5) + (if (increase) 1 else -1)
            return (target * change).toFloat().coerceIn(valueRange)
        }
        val intervals = if (snap && steps > 0) steps + 1 else 100
        val delta = (valueRange.endInclusive - valueRange.start) / intervals
        return if (increase) value + delta else value - delta
    }

    internal fun commitValue(requested: Float, snapToStep: Boolean = true): Boolean {
        if (!requested.isFinite() || isDragging) return false
        val bounded = requested.coerceIn(valueRange)
        val next = if (snapToStep && snap && steps > 0) snapToNearestTickValue(bounded) else bounded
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
        rawFraction = offsetToFraction(rawOffset, width, density)
        val next = if (snap && steps > 0) {
            snappedValue(rawFraction)
        } else {
            lerp(valueRange.start, valueRange.endInclusive, rawFraction)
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

    internal fun snapToNearestTickValue(value: Float): Float = snappedValue(valueToFraction(value, valueRange))

    private fun snappedValue(fraction: Float): Float {
        if (fraction == 1f) return valueRange.endInclusive
        // At an exact midpoint WinUI selects the lower step.
        val intervals = steps + 1
        val lower = (fraction * intervals).toInt()
        val index = if (fraction > (lower + 0.5f) / intervals) lower + 1 else lower
        // Compute the value from the index before rounding to Float (e.g. 29 of 100).
        val start = valueRange.start.toDouble()
        return (start + (valueRange.endInclusive - start) * index / intervals).toFloat()
    }

    /**
     * Calculates the nearest value to the current [value] from the predefined step fractions.
     *
     * @return The nearest value to the current [value] based on the defined step fractions.
     */
    fun nearestValue(): Float = snapToNearestTickValue(value)
}

private fun fractionToOffset(fraction: Float, width: Int, density: Density): Float {
    val thumbRadius = with(density) { ThumbRadius.toPx() }
    return lerp(thumbRadius, width - thumbRadius, fraction)
}

@Stable
private fun offsetToFraction(offset: Offset, width: Int, density: Density): Float {
    val thumbRadius = with(density) { ThumbRadius.toPx() }
    val span = width - thumbRadius - thumbRadius
    return if (span > 0f) ((offset.x - thumbRadius) / span).coerceIn(0f, 1f) else 0f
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

    @Composable
    private fun accentColor(state: SliderState): Color = when {
        state.isDragging -> FluentTheme.colors.fillAccent.tertiary
        LocalSliderHovered.current -> FluentTheme.colors.fillAccent.secondary
        else -> FluentTheme.colors.fillAccent.default
    }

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
        color: Color = accentColor(state),
        disabledColor: Color = FluentTheme.colors.fillAccent.disabled,
        shape: Shape = CircleShape
    ) {
        val vertical = LocalVerticalSlider.current
        val reversed = LocalSliderReversed.current
        val fill = if (enabled) color else disabledColor
        val thickness = if (vertical) Modifier.requiredWidth(4.dp) else Modifier.requiredHeight(4.dp)
        Canvas(modifier.fillMaxSize().then(thickness)) {
            // Reading the fraction here keeps the track's layout fixed throughout a drag.
            val length = (if (vertical) size.height else size.width).toInt()
            val filled = fractionToOffset(state.rawFraction, length, this).roundToInt().coerceIn(0, length)
            val inverted = reversed xor (vertical || layoutDirection == LayoutDirection.Rtl)
            val start = if (inverted) (length - filled).toFloat() else 0f
            val bounds = if (vertical) Size(size.width, filled.toFloat()) else Size(filled.toFloat(), size.height)
            val origin = if (vertical) Offset(0f, start) else Offset(start, 0f)
            if (shape === CircleShape) {
                drawRoundRect(fill, origin, bounds, CornerRadius(bounds.minDimension / 2f))
            } else {
                translate(origin.x, origin.y) {
                    drawOutline(shape.createOutline(bounds, layoutDirection, this), fill)
                }
            }
        }
    }

    private val MinimumTickSpacing = 20.dp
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
     * @param disabledColor the color of this rail when disabled, default `controlStrong.disabled`.
     * @param border optional outline around the rail.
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
        disabledColor: Color = FluentTheme.colors.controlStrong.disabled,
        border: BorderStroke? = null,
        shape: Shape = CircleShape,
        tickSteps: Int = state.steps
    ) {
        val vertical = LocalVerticalSlider.current
        val drawTicks = showTick && tickSteps > 0
        // Keep tick marks in the same display list as the rail while the track and thumb move.
        // A plain rail is only one shape, so avoid allocating a layer for it.
        Box(if (drawTicks) modifier.graphicsLayer() else modifier, propagateMinConstraints = true) {
            val color = if (enabled) color else disabledColor

            Layer(
                modifier = if (vertical) Modifier.requiredWidth(4.dp) else Modifier.requiredHeight(4.dp),
                shape = shape,
                color = color,
                border = border,
                backgroundSizing = BackgroundSizing.InnerBorderEdge,
                content = {}
            )

            if (drawTicks) Tick(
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
        val reversed = LocalSliderReversed.current
        Canvas(modifier) {
            val length = if (vertical) size.height else size.width
            val center = (if (vertical) size.width else size.height) / 2f
            val gap = TickGap.toPx()
            val height = TickHeight.toPx()
            val span = length - ThumbSize.toPx()
            if (span <= 0f || tickSteps !in 0 until Int.MAX_VALUE) return@Canvas
            val intervals = tickSteps + 1
            val stride = ceil(MinimumTickSpacing.toPx() * intervals / span).toInt().coerceAtLeast(1)
            val inverted = reversed xor (vertical || layoutDirection == LayoutDirection.Rtl)
            for (i in 0..intervals step stride) {
                val offset = ThumbRadius.toPx() + span * (i.toFloat() / intervals)
                val pos = if (inverted) length - offset else offset
                fun point(distance: Float) = if (vertical) Offset(center + distance, pos)
                    else Offset(pos, center + distance)
                drawLine(color, point(gap), point(gap + height))
                if (showTopTick) drawLine(color, point(-gap), point(-gap - height))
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
        color: Color = accentColor(state),
        draggingColor: Color = FluentTheme.colors.fillAccent.tertiary,
        disabledColor: Color = FluentTheme.colors.fillAccent.disabled
    ) {
        val interactions = interactionSource.collectVisualInteractions()

        val vertical = LocalVerticalSlider.current
        val reversed = LocalSliderReversed.current
        val keyboardFocus = LocalSliderKeyboardFocus.current
        val anchor = remember { SliderTooltipAnchor() }
        // Focus can change without a new placement. Check the latest coordinates as the tooltip opens.
        val tooltipVisible = if (enabled && (state.isDragging || keyboardFocus)) {
            remember { mutableStateOf(anchor.isVisible) }
        } else null
        Layer(
            modifier = modifier
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                    val width = constraints.maxWidth
                    val height = constraints.maxHeight
                    val length = if (vertical) height else width
                    val density = this
                    layout(width, height) {
                        val fraction = if (reversed) 1f - state.rawFraction else state.rawFraction
                        val center = fractionToOffset(fraction, length, density)
                        val x = if (vertical) width / 2f else center
                        val y = if (vertical) height - center else height / 2f
                        placeable.placeRelative(
                            (x - placeable.width / 2f).roundToInt(),
                            (y - placeable.height / 2f).roundToInt()
                        )
                    }
                }
                .requiredSize(ThumbSizeWithBorder)
                .onGloballyPositioned {
                    anchor.coordinates = it
                    tooltipVisible?.value = anchor.isVisible
                }
                .hoverable(interactionSource, enabled),
            shape = shape,
            color = ringColor,
            border = border,
            backgroundSizing = BackgroundSizing.InnerBorderEdge
        ) {
            Box(contentAlignment = Alignment.Center) {
                val active = enabled && (interactions.isPressed || state.isDragging)
                val hovered = enabled && interactions.isHovered
                val scale by animateFloatAsState(
                    targetValue = when {
                        active -> InnerThumbPressedSize / InnerThumbSize
                        hovered -> InnerThumbHoverSize / InnerThumbSize
                        else -> 1f
                    },
                    animationSpec = tween(
                        durationMillis = if (active || hovered) 250 else 167,
                        easing = FluentEasing.FastInvokeEasing
                    )
                )
                val fill = when {
                    !enabled -> disabledColor
                    active -> draggingColor
                    else -> color
                }
                Box(
                    Modifier.size(InnerThumbSize)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .background(fill, shape)
                )
            }
            if (tooltipVisible?.value == true) {
                Popup(
                    properties = PopupProperties(focusable = false),
                    popupPositionProvider = rememberTooltipPositionProvider(
                        state = null,
                        placement = if (vertical) TooltipPlacement.Start else TooltipPlacement.Top
                    ),
                    content = {
                        TooltipBoxDefaults.Tooltip(
                            visibleState = remember { MutableTransitionState(true) },
                            content = { label(state) }
                        )
                    }
                )
            }
        }
    }

    /**
     * A composable function that displays a tooltip for a slider.
     *
     * @param state The [SliderState] object that holds the current state of the slider.
     * @param snap Use the step precision and show the snapped value for pointer input.
     */
    @Composable
    fun Tooltip(state: SliderState, snap: Boolean = state.snap) {
        Text(state.tooltipText(snap))
    }
}

private class SliderTooltipAnchor {
    // Remember the latest location without publishing scroll updates to composition.
    var coordinates: LayoutCoordinates? = null
    val isVisible: Boolean
        get() = coordinates?.let { it.isAttached && !it.boundsInRoot().isEmpty } == true
}

internal fun SliderState.tooltipText(snap: Boolean = this.snap): String {
    val discrete = snap && steps > 0
    val number = if (discrete && !this.snap) nearestValue() else value
    if (!number.isFinite() || abs(number) >= 1e14f) return number.toString()

    // Use the step's decimal precision, capped at four digits. Continuous sliders omit trailing zeros.
    val step = (valueRange.endInclusive.toDouble() - valueRange.start) / (steps + 1)
    var places = 0
    var scale = 1
    while (places < 4 && (!discrete || abs(step * scale - round(step * scale)) > 0.00001)) {
        places++
        scale *= 10
    }
    val scaled = (abs(number.toDouble()) * scale).roundToLong()
    val sign = if (number < 0 && scaled != 0L) "-" else ""
    val whole = sign + (scaled / scale)
    if (places == 0) return whole
    val digits = (scaled % scale).toString().padStart(places, '0')
    val fraction = if (discrete) digits else digits.trimEnd('0')
    return if (fraction.isEmpty()) whole else "$whole.$fraction"
}

private val ThumbSize = 20.dp
private val ThumbSizeWithBorder = ThumbSize + 2.dp
private val ThumbRadius = ThumbSize / 2
private val InnerThumbSize = 12.dp
private val InnerThumbHoverSize = 14.dp
private val InnerThumbPressedSize = 10.dp
