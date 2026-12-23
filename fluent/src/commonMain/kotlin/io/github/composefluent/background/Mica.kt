package io.github.composefluent.background

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntSize
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.LocalHazePerformanceMode
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.FluentTheme
import io.github.composefluent.LocalContentColor

/**
 * A composable that applies the Mica background effect.
 *
 * This function provides a basic Mica background using the `mica.base` color from the Fluent theme.
 * It also sets the content color to the primary text color from the Fluent theme.
 *
 * @param modifier The modifier to be applied to the Mica background.
 * @param content The composable content to be displayed on top of the Mica background.
 */
@Composable
fun Mica(modifier: Modifier, content: @Composable () -> Unit) {
    Box(modifier.background(FluentTheme.colors.background.mica.base)) {
        CompositionLocalProvider(LocalContentColor provides FluentTheme.colors.text.text.primary) {
            content()
        }
    }
}

/**
 * A composable that creates a Mica effect, providing a translucent, layered appearance.
 *
 * This function renders the content on top of a blurred background, creating the Mica effect.
 *
 * @param background The composable to be used as the background. This will be blurred to create the Mica effect.
 * @param modifier The modifier to be applied to the root container.
 * @param content The content to be displayed on top of the Mica effect.
 */
@Composable
fun Mica(
    background: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier,
        propagateMinConstraints = true
    ) {
        val hazeState = remember { HazeState() }
        Box(
            propagateMinConstraints = true,
            modifier = Modifier.matchParentSize().hazeSource(state = hazeState)
        ) {
            background()
        }
        Box(
            modifier = Modifier.fillMaxSize().hazeBlur(
                input = remember(hazeState) { HazeInput.Sources(hazeState) },
                style = MaterialDefaults.mica().style
            )
        ) {
            CompositionLocalProvider(
                LocalContentColor provides FluentTheme.colors.text.text.primary
            ) {
                content()
            }
        }
    }
}

/**
 * Mica for a static brush. Replace the brush when its appearance changes.
 * Animated backgrounds should use the composable background overload.
 */
@ExperimentalFluentApi
@Composable
fun Mica(background: Brush, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxSize()) {
        var pixels by remember { mutableStateOf(IntSize.Zero) }
        Box(Modifier.matchParentSize().onSizeChanged { pixels = it }) {
            key(background, MaterialDefaults.mica(), LocalDensity.current, LocalLayoutDirection.current,
                LocalHazePerformanceMode.current) {
                StaticMicaBackdrop(background, pixels)
            }
        }
        CompositionLocalProvider(LocalContentColor provides FluentTheme.colors.text.text.primary) {
            Box(Modifier.fillMaxSize()) { content() }
        }
    }
}

// Keep at most one RGBA snapshot per surface, up to 32 MiB at four bytes per pixel.
private const val MaxSnapshotPixels = 8_388_608L

@Composable
private fun StaticMicaBackdrop(background: Brush, pixels: IntSize) {
    var snapshot by remember(pixels) { mutableStateOf<ImageBitmap?>(null) }
    val image = snapshot
    if (image != null) {
        Spacer(Modifier.fillMaxSize().drawBehind { drawImage(image) })
        return
    }
    val capture = if (pixels.width.toLong() * pixels.height in 1L..MaxSnapshotPixels && supportMaterial()) {
        val layer = rememberGraphicsLayer()
        LaunchedEffect(pixels) {
            // Wait for placement and the initial Haze capture. Resizing cancels pending snapshots.
            repeat(3) { withFrameNanos { } }
            if (layer.size == pixels) snapshot = layer.toImageBitmap()
        }
        Modifier.drawWithContent {
            layer.record { this@drawWithContent.drawContent() }
            drawLayer(layer)
        }
    } else Modifier
    Mica(
        modifier = capture,
        background = { Box(Modifier.fillMaxSize().background(background)) }
    ) {}
}
