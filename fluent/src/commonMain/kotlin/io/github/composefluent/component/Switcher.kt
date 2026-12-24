package io.github.composefluent.component

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.DeferredTransitionState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.rememberDeferredTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.composefluent.FluentTheme
import io.github.composefluent.LocalContentColor
import io.github.composefluent.LocalTextStyle
import io.github.composefluent.animation.FluentDuration
import io.github.composefluent.animation.FluentEasing
import io.github.composefluent.scheme.PentaVisualScheme
import io.github.composefluent.scheme.VisualState
import io.github.composefluent.scheme.collectVisualState
import kotlin.math.roundToInt

private val KnobTravel = 20.dp
private val PressedInset = 3.dp
// WinUI's RepositionThemeAnimation moves the host independently of the 83 ms shape change.
private val KnobReposition = tween<Float>(367, easing = CubicBezierEasing(0.1f, 0.9f, 0.2f, 1f))
private val KnobResize = tween<Dp>(FluentDuration.QuickDuration, easing = FluentEasing.FastInvokeEasing)
private val SwitchFade = tween<Float>(FluentDuration.QuickDuration, easing = FluentEasing.FadeInFadeOutEasing)

/**
 * A composable function that renders a Switcher UI element.
 *
 * @param checked The current checked state of the Switcher.
 * @param onCheckStateChange A callback function invoked when the checked state changes.
 *   It receives the new checked state as a parameter.
 * @param text An optional text label to display alongside the Switcher.
 * @param modifier Modifier applied to the entire switch, including its header and label.
 * @param header Optional content above the switch.
 * @param onContent Content next to the switch when on, replacing [text]. Both custom labels
 * are measured for stable sizing. Hoist persistent state because hidden content leaves composition.
 * @param offContent Content next to the switch when off, replacing [text].
 * @param textBefore Whether to display the text label before the Switcher (true) or after (false). Defaults to false.
 * @param enabled Whether the Switcher is enabled (true) or disabled (false). Defaults to true.
 * @param styles The visual styles to apply to the Switcher, defined by [SwitcherStyleScheme].
 *   Defaults to selected styles if [checked] is true, or default styles otherwise.
 * @param interactionSource The [MutableInteractionSource] representing the stream of [androidx.compose.foundation.interaction.Interaction]s
 * for this Switcher. You can create and pass in your own remembered [MutableInteractionSource] if you want to observe
 * the Switcher's interactions in your custom UI.
 */
@Composable
fun Switcher(
    checked: Boolean,
    onCheckStateChange: (checked: Boolean) -> Unit,
    text: String? = null,
    textBefore: Boolean = false,
    enabled: Boolean = true,
    styles: SwitcherStyleScheme = if (checked) {
        SwitcherDefaults.selectedSwitcherStyle()
    } else {
        SwitcherDefaults.defaultSwitcherStyle()
    },
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
    onContent: (@Composable () -> Unit)? = null,
    offContent: (@Composable () -> Unit)? = null
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val currentOnChange by rememberUpdatedState(onCheckStateChange)
    val motion = remember { SwitcherMotion(checked, styles) }
    val visualState = interactionSource.collectVisualState(!enabled)
    val state = if (motion.dragging) VisualState.Pressed else visualState
    val restingFraction = if (checked) 1f else 0f
    val hasLabel = onContent != null || offContent != null || text != null
    val focus = rememberKeyboardFocus()
    val input = Modifier
        .keyboardFocusOutline(focus, horizontalGap = 6.dp, verticalGap = (-3).dp)
        .onPreviewKeyEvent { enabled && (it.key == Key.Enter || it.key == Key.NumPadEnter) }
        .toggleable(
            value = checked,
            indication = null,
            interactionSource = interactionSource,
            role = Role.Switch,
            enabled = enabled,
            onValueChange = onCheckStateChange
        )
        .pointerInput(checked, enabled, rtl) {
            if (!enabled) return@pointerInput
            val travel = KnobTravel.toPx() * if (rtl) -1 else 1
            var startX = 0f
            try {
                detectDragGestures(
                    orientationLock = Orientation.Horizontal,
                    onDragStart = { down, _, _ -> startX = down.position.x },
                    onDrag = { change, _ ->
                        val delta = (change.position.x - startX) / travel
                        motion.dragTo(restingFraction + delta)
                    },
                    onDragCancel = { motion.release() },
                    onDragEnd = {
                        val release = motion.fraction
                        val target = if (checked) release > 0.5f else release >= 0.5f
                        motion.release()
                        if (target != checked) currentOnChange(target)
                    }
                )
            } finally {
                motion.release()
            }
        }
    CompositionLocalProvider(LocalContentColor provides styles.schemeFor(state).labelColor) {
        Column(modifier = modifier) {
            if (header != null) Box(Modifier.padding(bottom = 4.dp)) { header() }
            Row(modifier = input.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                if (textBefore && hasLabel) {
                    SwitcherLabel(checked, text, onContent, offContent)
                    Spacer(Modifier.width(12.dp))
                }
                SwitcherTrack(checked, state, styles, motion, rtl)
                if (!textBefore && hasLabel) {
                    Spacer(Modifier.width(12.dp))
                    SwitcherLabel(checked, text, onContent, offContent)
                }
            }
        }
    }
}

// Only the knob layer observes the continuously changing fraction. Gesture boundaries and
// the controlled checked state determine when to interrupt or start the settle animation.
@Stable
private class SwitcherMotion(checked: Boolean, styles: SwitcherStyleScheme) {
    // Keep both crossfades on one timeline. While a drag is pending the current
    // scheme stays visible. Only the caller's checked state can commit a switch.
    val layers = DeferredTransitionState(checked to styles)
    var fraction by mutableFloatStateOf(if (checked) 1f else 0f)
        private set
    val dragging: Boolean get() = layers.pendingTargetState != null
    var releaseCount by mutableIntStateOf(0)
        private set

    fun dragTo(position: Float) {
        if (!dragging) {
            val (checked, styles) = layers.targetState
            layers.defer(!checked to styles)
        }
        fraction = position.coerceIn(0f, 1f)
    }

    fun release() {
        if (dragging) {
            layers.animateTo(layers.targetState)
            // A short drag can start and end between two frames.
            releaseCount++
        }
    }

    suspend fun settle(checked: Boolean) {
        val release = releaseCount
        val target = if (checked) 1f else 0f
        if (fraction != target) {
            animate(fraction, target, animationSpec = KnobReposition) { value, _ ->
                if (!dragging && release == releaseCount) fraction = value
            }
        }
    }
}

@Composable
private fun SwitcherTrack(
    checked: Boolean,
    state: VisualState,
    styles: SwitcherStyleScheme,
    motion: SwitcherMotion,
    rtl: Boolean
) {
    val style = styles.schemeFor(state)
    if (!motion.dragging) {
        motion.layers.animateTo(checked to styles)
        LaunchedEffect(checked, motion.releaseCount) { motion.settle(checked) }
    }
    val layers = rememberDeferredTransition(motion.layers)
    Box(Modifier.size(40.dp, 20.dp)) {
        // Fade the whole track (including the stroke) separately from the moving knob.
        layers.Crossfade(Modifier.matchParentSize(), animationSpec = SwitchFade) { (isOn, scheme) ->
            val layer = scheme.schemeFor(state)
            val animatedFill = if (isOn) null else animateColorAsState(
                layer.fillColor,
                if (state == VisualState.Default) snap()
                else tween(FluentDuration.QuickDuration, easing = FluentEasing.FadeInFadeOutEasing)
            )
            Canvas(Modifier.fillMaxSize().border(1.dp, layer.borderBrush, CircleShape)) {
                drawRoundRect(
                    color = animatedFill?.value ?: layer.fillColor,
                    cornerRadius = CornerRadius(size.minDimension / 2)
                )
            }
        }
        val height by animateDpAsState(style.controlSize.height, KnobResize)
        val width by animateDpAsState(style.controlSize.width, KnobResize)

        // WinUI translates a fixed 20 dp host. The pressed knob stretches
        // towards the opposite end inside that host without reducing travel.
        val freeSpace = KnobTravel - style.controlSize.width
        val inset by animateDpAsState(
            when {
                state != VisualState.Pressed -> freeSpace / 2
                checked -> freeSpace - PressedInset
                else -> PressedInset
            },
            KnobResize
        )

        fun Density.knobSize(size: Size) = Size(
            width.roundToPx().toFloat().coerceIn(0f, size.width),
            height.roundToPx().toFloat().coerceIn(0f, size.height)
        )

        // Translate both layers together, keeping the pixel rounding of CenterStart and placeRelative.
        val knob = Modifier.matchParentSize().graphicsLayer {
            val bounds = knobSize(size)
            val start = (inset + KnobTravel * motion.fraction).roundToPx().toFloat()
            translationX = if (rtl) size.width - bounds.width - start else start
            translationY = ((size.height - bounds.height) / 2).roundToInt().toFloat()
        }
        layers.Crossfade(knob, animationSpec = SwitchFade) { (_, scheme) ->
            val color = scheme.schemeFor(state).controlColor
            Canvas(Modifier.fillMaxSize()) {
                val bounds = knobSize(size)
                drawRoundRect(color, size = bounds, cornerRadius = CornerRadius(bounds.minDimension / 2))
            }
        }
    }
}

@Composable
private fun SwitcherLabel(
    checked: Boolean,
    text: String?,
    onContent: (@Composable () -> Unit)?,
    offContent: (@Composable () -> Unit)?
) {
    val fallback: @Composable () -> Unit = {
        if (text != null) Text(text = text, modifier = Modifier.offset(y = (-1).dp))
    }
    if (onContent == null && offContent == null) {
        fallback()
        return
    }
    // Measure both labels once to reserve the larger bounds. Only the visible label
    // needs to stay composed after the measurement, especially if it runs effects.
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val textStyle = LocalTextStyle.current
    val off = remember(offContent, text, density, direction, textStyle) { LabelSize() }
    val on = remember(onContent, text, density, direction, textStyle) { LabelSize() }

    Layout(content = {
        SwitcherLabelSlot(!checked, off, offContent ?: fallback)
        SwitcherLabelSlot(checked, on, onContent ?: fallback)
    }) { measurables, constraints ->
        val offLabel = measurables[0].measure(constraints)
        val onLabel = measurables[1].measure(constraints)
        val active = if (checked) onLabel else offLabel
        val height = maxOf(offLabel.height, onLabel.height)
        layout(maxOf(offLabel.width, onLabel.width), height) {
            // Ignore intrinsic measurement passes and recheck wrapped labels after a resize.
            off.update(constraints, offLabel, !checked)
            on.update(constraints, onLabel, checked)
            active.placeRelative(0, (height - active.height) / 2)
        }
    }
}

private class LabelSize {
    private var measuredWith: Constraints? = null

    var size by mutableStateOf<IntSize?>(null)
        private set
    var resizing by mutableStateOf(false)
        private set

    fun update(constraints: Constraints, label: Placeable, visible: Boolean) {
        // A cached spacer can't tell us how the content would wrap under new constraints.
        if (visible || resizing || size == null) {
            size = IntSize(label.width, label.height)
        }
        if (visible) {
            resizing = false
        } else if (measuredWith != null && constraints != measuredWith) {
            resizing = true
        }
        measuredWith = constraints
    }

    // Keep a single measurement composition during a continuous resize, then release its effects.
    suspend fun finishResize() {
        do {
            val previous = measuredWith
            withFrameNanos { }
        } while (measuredWith != previous)
        resizing = false
    }
}

@Composable
private fun SwitcherLabelSlot(visible: Boolean, measurement: LabelSize, content: @Composable () -> Unit) {
    val resizing = !visible && measurement.resizing
    if (resizing) LaunchedEffect(measurement) { measurement.finishResize() }
    val cached = if (visible || resizing) null else measurement.size
    if (cached == null) {
        Box { content() }
    } else {
        with(LocalDensity.current) {
            Spacer(Modifier.size(cached.width.toDp(), cached.height.toDp()))
        }
    }
}

/**
 * Contains the default values used for [Switcher].
 */
object SwitcherDefaults {

    /**
     * Creates a default [SwitcherStyleScheme] for the [Switcher] component.
     *
     * This function defines the visual appearance of the [Switcher] in its different states:
     * default, hovered, pressed, and disabled. It uses the [FluentTheme] for styling.
     *
     * @param default The [SwitcherStyle] for the default state.
     * @param hovered The [SwitcherStyle] for the hovered state.
     * @param pressed The [SwitcherStyle] for the pressed state.
     * @param disabled The [SwitcherStyle] for the disabled state.
     * @return A [SwitcherStyleScheme] containing the styles for each state.
     */
    @Stable
    @Composable
    fun defaultSwitcherStyle(
        default: SwitcherStyle = SwitcherStyle(
            fillColor = FluentTheme.colors.controlAlt.secondary,
            labelColor = FluentTheme.colors.text.text.primary,
            controlColor = FluentTheme.colors.text.text.secondary,
            controlSize = DpSize(width = 12.dp, height = 12.dp),
            borderBrush = SolidColor(FluentTheme.colors.stroke.controlStrong.default)
        ),
        hovered: SwitcherStyle = default.copy(
            fillColor = FluentTheme.colors.controlAlt.tertiary,
            controlSize = DpSize(width = 14.dp, height = 14.dp)
        ),
        pressed: SwitcherStyle = default.copy(
            fillColor = FluentTheme.colors.controlAlt.quaternary,
            controlSize = DpSize(width = 17.dp, height = 14.dp)
        ),
        disabled: SwitcherStyle = default.copy(
            fillColor = FluentTheme.colors.controlAlt.disabled,
            borderBrush = SolidColor(FluentTheme.colors.stroke.controlStrong.disabled),
            controlColor = FluentTheme.colors.text.text.disabled,
            labelColor = FluentTheme.colors.text.text.disabled
        )
    ) = SwitcherStyleScheme(
        default = default,
        hovered = hovered,
        pressed = pressed,
        disabled = disabled
    )

    /**
     * Creates a [SwitcherStyleScheme] for a selected state of the [Switcher].
     *
     * This function defines the visual styles for the [Switcher] when it's in a selected state.
     * It allows customization of the appearance based on different interaction states (default, hovered, pressed, disabled).
     *
     * @param default The default [SwitcherStyle] applied when no specific interaction is occurring.
     * @param hovered The [SwitcherStyle] applied when the switcher is hovered over.
     * @param pressed The [SwitcherStyle] applied when the switcher is pressed.
     * @param disabled The [SwitcherStyle] applied when the switcher is disabled.
     * @return A [SwitcherStyleScheme] containing the styles for each state.
     */
    @Stable
    @Composable
    fun selectedSwitcherStyle(
        default: SwitcherStyle = SwitcherStyle(
            fillColor = FluentTheme.colors.fillAccent.default,
            labelColor = FluentTheme.colors.text.text.primary,
            controlColor = FluentTheme.colors.text.onAccent.primary,
            controlSize = DpSize(width = 12.dp, height = 12.dp),
            borderBrush = SolidColor(Color.Transparent)
        ),
        hovered: SwitcherStyle = default.copy(
            fillColor = FluentTheme.colors.fillAccent.secondary,
            controlSize = DpSize(width = 14.dp, height = 14.dp)
        ),
        pressed: SwitcherStyle = default.copy(
            fillColor = FluentTheme.colors.fillAccent.tertiary,
            controlSize = DpSize(width = 17.dp, height = 14.dp)
        ),
        disabled: SwitcherStyle = default.copy(
            fillColor = FluentTheme.colors.fillAccent.disabled,
            controlColor = FluentTheme.colors.text.onAccent.disabled,
            labelColor = FluentTheme.colors.text.text.disabled
        )
    ) = SwitcherStyleScheme(
        default = default,
        hovered = hovered,
        pressed = pressed,
        disabled = disabled
    )
}

typealias SwitcherStyleScheme = PentaVisualScheme<SwitcherStyle>

/**
 * Represents the visual style of a [Switcher].
 *
 * @property fillColor The fill color of the switcher's background.
 * @property labelColor The color of the text label associated with the switcher.
 * @property controlColor The color of the movable control within the switcher.
 * @property controlSize The size of the movable control within the switcher.
 * @property borderBrush The brush used to draw the border around the switcher's background.
 */
data class SwitcherStyle(
    val fillColor: Color,
    val labelColor: Color,
    val controlColor: Color,
    val controlSize: DpSize,
    val borderBrush: Brush
)
