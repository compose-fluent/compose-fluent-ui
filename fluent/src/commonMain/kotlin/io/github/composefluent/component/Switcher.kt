package io.github.composefluent.component

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.composefluent.FluentTheme
import io.github.composefluent.LocalContentColor
import io.github.composefluent.animation.FluentDuration
import io.github.composefluent.animation.FluentEasing
import io.github.composefluent.scheme.PentaVisualScheme
import io.github.composefluent.scheme.VisualState
import io.github.composefluent.scheme.collectVisualState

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
 * @param onContent Content next to the switch when on, replacing [text].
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
    var dragFraction by remember(checked, enabled, rtl) { mutableStateOf<Float?>(null) }
    val visualState = interactionSource.collectVisualState(!enabled)
    val state = if (dragFraction != null) VisualState.Pressed else visualState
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
                        dragFraction = (restingFraction + delta).coerceIn(0f, 1f)
                    },
                    onDragCancel = { dragFraction = null },
                    onDragEnd = {
                        val release = dragFraction ?: restingFraction
                        val target = if (checked) release > 0.5f else release >= 0.5f
                        dragFraction = null
                        if (target != checked) currentOnChange(target)
                    }
                )
            } finally {
                dragFraction = null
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
                SwitcherTrack(checked, state, styles, dragFraction)
                if (!textBefore && hasLabel) {
                    Spacer(Modifier.width(12.dp))
                    SwitcherLabel(checked, text, onContent, offContent)
                }
            }
        }
    }
}

@Composable
private fun SwitcherTrack(
    checked: Boolean,
    state: VisualState,
    styles: SwitcherStyleScheme,
    position: Float?
) {
    val style = styles.schemeFor(state)
    val restingFraction = if (checked) 1f else 0f
    val knobFraction = remember { Animatable(restingFraction) }
    LaunchedEffect(position, restingFraction) {
        if (position != null) knobFraction.snapTo(position)
        else if (knobFraction.value != restingFraction) knobFraction.animateTo(restingFraction, KnobReposition)
    }
    val layers = checked to styles
    Box(
        modifier = Modifier.size(40.dp, 20.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        // Fade the whole track (including the stroke) separately from the moving knob.
        Crossfade(layers, Modifier.matchParentSize(), animationSpec = SwitchFade) { (isOn, scheme) ->
            val layer = scheme.schemeFor(state)
            val fillColor = if (isOn) layer.fillColor else animateColorAsState(
                layer.fillColor,
                if (state == VisualState.Default) snap()
                else tween(FluentDuration.QuickDuration, easing = FluentEasing.FadeInFadeOutEasing)
            ).value
            Box(
                Modifier.fillMaxSize()
                    .border(1.dp, layer.borderBrush, CircleShape)
                    .background(fillColor, CircleShape)
            )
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
        Crossfade(
            targetState = layers,
            modifier = Modifier.offset(x = inset + KnobTravel * (position ?: knobFraction.value))
                .size(width, height),
            animationSpec = SwitchFade
        ) { (_, scheme) ->
            Box(Modifier.fillMaxSize().background(scheme.schemeFor(state).controlColor, CircleShape))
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
    // Reserve the larger label's bounds, but place only the active slot so the other
    // cannot draw or intercept input.
    Layout(content = {
        Box { (offContent ?: fallback)() }
        Box { (onContent ?: fallback)() }
    }) { measurables, constraints ->
        val off = measurables[0].measure(constraints)
        val on = measurables[1].measure(constraints)
        val active = if (checked) on else off
        val height = maxOf(off.height, on.height)
        layout(maxOf(off.width, on.width), height) {
            active.placeRelative(0, (height - active.height) / 2)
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
