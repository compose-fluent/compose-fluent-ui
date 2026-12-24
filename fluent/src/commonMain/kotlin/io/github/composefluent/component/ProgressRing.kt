package io.github.composefluent.component

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.composefluent.FluentTheme
import io.github.composefluent.animation.FluentDuration

/**
 * Defines the pre-defined sizes for the [ProgressRing].
 */
object ProgressRingSize {
    val Large = 64.dp
    val Medium = 32.dp
    val Small = 16.dp
}

/**
 * A composable function that creates a progress ring with a specified progress value.
 *
 * @param progress The progress value of the ring, ranging from 0.0 to 1.0.
 * @param modifier The modifier to be applied to the progress ring.
 * @param size The size of the progress ring. Defaults to [ProgressRingSize.Medium].
 * @param width The width of the progress ring's stroke. Defaults to 3/32 of the size.
 * @param color The color of the progress ring. Defaults to the accent color in the Fluent theme.
 */
@Composable
fun ProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = ProgressRingSize.Medium,
    width: Dp = size * 3 / 32,
    color: Color = FluentTheme.colors.fillAccent.default
) {
    ProgressRingCanvas(modifier, size, width) { stroke ->
        drawArc(color, -90f, progress * 360f, useCenter = false, style = stroke)
    }
}

/**
 * An indeterminate [ProgressRing] that animates a ring to show progress.
 *
 * @param modifier The modifier to be applied to the ProgressRing.
 * @param size The size of the ProgressRing. Default is [ProgressRingSize.Medium].
 * @param width The width of the ring stroke. Default is calculated based on the size.
 * @param color The color of the ring. Default is [FluentTheme.colors.fillAccent.default].
 */
@Composable
fun ProgressRing(
    modifier: Modifier = Modifier,
    size: Dp = ProgressRingSize.Medium,
    width: Dp = size * 3 / 32,
    color: Color = FluentTheme.colors.fillAccent.default
) {
    val transition = rememberInfiniteTransition()
    val length by transition.animateFloat(
        initialValue = 0f,
        targetValue = 180f,
        infiniteRepeatable(
            animation = tween(
                easing = LinearEasing,
                durationMillis = (FluentDuration.VeryLongDuration * 1.5f).toInt()
            ), repeatMode = RepeatMode.Reverse
        )
    )

    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        infiniteRepeatable(
            animation = tween(
                easing = LinearEasing,
                durationMillis = FluentDuration.VeryLongDuration
            )
        )
    )

    // Read both animated values during drawing so each frame only invalidates the canvas.
    ProgressRingCanvas(modifier, size, width) { stroke ->
        val sweep = length
        drawArc(color, progress - sweep - 90f, sweep, useCenter = false, style = stroke)
    }
}

@Composable
private fun ProgressRingCanvas(
    modifier: Modifier,
    size: Dp,
    width: Dp,
    draw: DrawScope.(Stroke) -> Unit
) {
    val density = LocalDensity.current
    val stroke = remember(density, width) {
        Stroke(with(density) { width.toPx() }, cap = StrokeCap.Round)
    }
    Box(modifier.size(size)) {
        Canvas(Modifier.fillMaxSize()) { draw(stroke) }
    }
}
