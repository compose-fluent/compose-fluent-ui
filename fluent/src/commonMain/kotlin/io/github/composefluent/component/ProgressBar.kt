package io.github.composefluent.component

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import io.github.composefluent.FluentTheme
import io.github.composefluent.animation.FluentDuration

/**
 * A determinate progress bar that displays progress from `0f` to `1f`.
 *
 * @param progress The current progress, a value between `0f` (0%) and `1f` (100%).
 * @param modifier Modifier for styling and layout.
 * @param color The color of the progress track. Defaults to the accent color of the current theme.
 */
@Composable
fun ProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = FluentTheme.colors.fillAccent.default
) {
    Box(
        modifier = modifier.defaultMinSize(minWidth = 130.dp, minHeight = 3.dp),
        propagateMinConstraints = true,
        contentAlignment = Alignment.CenterStart
    ) {
        Rail()
        Box(Modifier.matchParentSize()) {
            Track(progress, color)
        }
    }
}

@Composable
private fun Rail() {
    Box(Modifier.requiredHeight(1.dp).background(FluentTheme.colors.controlStrong.default, CircleShape))
}

private val TrackWidth = 3.dp

@Composable
private fun Track(
    progress: Float,
    color: Color
) {
    Canvas(Modifier.fillMaxSize()) {
        if (progress > 0f) {
            val half = (TrackWidth / 2).toPx()
            drawLine(
                color,
                start = Offset(half, half),
                strokeWidth = TrackWidth.toPx(),
                end = Offset(progress * (size.width - half), half),
                cap = StrokeCap.Round
            )
        }
    }
}

private val LongWidth = 100.dp
private val ShortWidth = 50.dp
private val Easing = CubicBezierEasing(0.5f, 0f, 0.5f, 1.0f)

/**
 * An indeterminate progress bar that displays a continuous, looping animation.
 * This component indicates ongoing activity without specifying a completion percentage.
 *
 * The animation consists of two moving segments: a long bar and a short bar, which loop across the width of the component.
 *
 * @param modifier The modifier to apply to this layout.
 * @param color The color of the moving segments. Defaults to `FluentTheme.colors.fillAccent.default`.
 */
@Composable
fun ProgressBar(
    modifier: Modifier = Modifier,
    color: Color = FluentTheme.colors.fillAccent.default
) = ProgressBar(active = true, modifier = modifier, color = color)

/**
 * An indeterminate [ProgressBar] whose animation can be paused without losing its position.
 *
 * @param active Whether the animation may run. Set this to false when an ancestor hides
 * the indicator with alpha alone. Clipping and transparent [color] are handled automatically.
 * @param modifier The modifier applied to the bar.
 * @param color The color of the moving segments.
 */
@Composable
fun ProgressBar(
    active: Boolean,
    modifier: Modifier = Modifier,
    color: Color = FluentTheme.colors.fillAccent.default
) {
    Box(
        modifier.defaultMinSize(minWidth = 130.dp, minHeight = 3.dp),
        contentAlignment = Alignment.CenterStart,
        propagateMinConstraints = true
    ) {
        // TODO: In Fluent Design Specification, the undetermined ProgressBar has a rail. But the rail does not present in WinUI3 Gallery
        // Rail()
        Box(Modifier.matchParentSize()) {
            IndeterminateProgressCanvas(
                modifier = Modifier.fillMaxSize().clip(CircleShape),
                active = active && color.alpha > 0f
            ) { phase ->
                val progress = Easing.transform(phase)
                val trackWidth = TrackWidth.toPx()
                val half = trackWidth / 2

                val shortWidthPx = ShortWidth.toPx()
                val longWidthPx = LongWidth.toPx()

                val preWidth = shortWidthPx + size.width + longWidthPx
                val totalWidth = size.width + preWidth

                val shortOffset = (progress * totalWidth + longWidthPx + size.width) - preWidth
                val shortStart = half + shortOffset
                val shortEnd = shortStart + shortWidthPx - half

                val longOffset = (progress * totalWidth) - preWidth
                val longStart = half + longOffset
                val longEnd = longStart + longWidthPx - half

                // Short
                drawLine(
                    color,
                    start = Offset(shortStart, half),
                    strokeWidth = TrackWidth.toPx(),
                    end = Offset(shortEnd, half),
                    cap = StrokeCap.Round
                )

                // Long
                drawLine(
                    color,
                    start = Offset(longStart, half),
                    strokeWidth = TrackWidth.toPx(),
                    end = Offset(longEnd, half),
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

// One linear cycle covers the entire bar animation or three revolutions of a ring.
// Keep the size and drawing node mounted, but release the frame clock while clipped.
@Composable
internal fun IndeterminateProgressCanvas(
    modifier: Modifier,
    active: Boolean = true,
    draw: DrawScope.(phase: Float) -> Unit
) {
    val phase = remember { ProgressPhase() }
    val tick = if (active && phase.visible) {
        val animation = rememberInfiniteTransition().animateFloat(
            0f, 1f,
            infiniteRepeatable(tween(FluentDuration.VeryLongDuration * 3, easing = LinearEasing))
        )
        DisposableEffect(animation) {
            onDispose { phase.start = phase.at(animation.value) }
        }
        animation
    } else null
    Canvas(modifier.onGloballyPositioned {
        // Include clipping by scrollable ancestors as well as the root window.
        phase.visible = !it.boundsInWindow(clipBounds = true).isEmpty
    }) {
        draw(phase.at(tick?.value))
    }
}

private class ProgressPhase {
    var visible by mutableStateOf(true)
    var start = 0f

    fun at(tick: Float?): Float = when (tick) {
        null -> start
        // With system animations disabled, InfiniteTransition snaps to its target.
        // Keep this value distinct from zero while an indicator is paused.
        1f -> 1f
        else -> (start + tick) % 1f
    }
}
