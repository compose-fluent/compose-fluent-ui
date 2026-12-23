package io.github.composefluent.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.LayerOutsets
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.VerticalAlignmentLine
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.composefluent.animation.FluentEasing
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal enum class FlyoutMotion(val closedRatio: Float) {
    Popup(0f), Menu(0.5f), Submenu(0.67f), ComboBox(0.5f)
}

private val PopupEasing = CubicBezierEasing(0.1f, 0.9f, 0.2f, 1f)
private const val PopupDuration = 367
internal const val FlyoutFadeDuration = 83
private const val SplitOpenDuration = 250
// Fade the full-size shadow from rest. Low elevations draw a stroke instead of a shadow.
private val ComboBoxShadowEasing = CubicBezierEasing(0.25f, 0f, 0.33f, 1f)

// The presenter shrinks inside a popup that always reports its final size.
internal val MenuFullHeight = HorizontalAlignmentLine(::maxOf)
internal val MenuFullWidth = VerticalAlignmentLine(::maxOf)

@Composable
internal fun rememberFlyoutAnimation(
    motion: FlyoutMotion,
    provider: FlyoutPositionProvider,
    visible: Boolean
): FlyoutAnimation {
    val direction = LocalLayoutDirection.current
    val animation = remember(motion, provider, direction) { FlyoutAnimation(motion, provider, direction) }
    // Cancelling on dismissal freezes the current reveal while AnimatedVisibility fades out.
    LaunchedEffect(animation, visible) {
        if (visible) animation.open()
    }
    return animation
}

internal class FlyoutAnimation(
    val motion: FlyoutMotion,
    private val provider: FlyoutPositionProvider,
    private val layoutDirection: LayoutDirection
) {
    private val progress = Animatable(0f)
    private val shadowOpacity = if (motion == FlyoutMotion.ComboBox) Animatable(0f) else null

    suspend fun open() = coroutineScope {
        if (shadowOpacity != null) {
            snapshotFlow { provider.applyAnimation }.first { it }
            // WinUI delays the drop shadow until the split clip has finished opening.
            launch {
                shadowOpacity.animateTo(1f, tween(500, delayMillis = SplitOpenDuration, easing = ComboBoxShadowEasing))
            }
        }
        progress.animateTo(
            1f,
            if (motion == FlyoutMotion.Popup) tween(PopupDuration, easing = LinearEasing)
            else tween(SplitOpenDuration, easing = FluentEasing.FastInvokeEasing)
        )
    }

    // Explicit side placements reveal from the anchor edge. Cascading menus
    // still open vertically even though their presenter sits beside the parent.
    private val horizontalSign: Int
        get() {
            val start = if (layoutDirection == LayoutDirection.Ltr) 1 else -1
            return when (provider.targetPlacement) {
                FlyoutPlacement.Start, FlyoutPlacement.StartAlignedTop, FlyoutPlacement.StartAlignedBottom -> start
                FlyoutPlacement.End, FlyoutPlacement.EndAlignedTop, FlyoutPlacement.EndAlignedBottom -> -start
                else -> 0
            }
        }

    val horizontal: Boolean
        get() = motion == FlyoutMotion.Menu && !provider.isAutoPlacement && horizontalSign != 0

    val opensLeft: Boolean get() = horizontalSign > 0

    val opensUp: Boolean
        get() = when (provider.targetPlacement) {
            FlyoutPlacement.Top, FlyoutPlacement.TopAlignedStart, FlyoutPlacement.TopAlignedEnd -> true
            FlyoutPlacement.StartAlignedBottom, FlyoutPlacement.EndAlignedBottom -> motion == FlyoutMotion.Submenu
            else -> false
        }

    fun hiddenExtent(size: Int, minimum: Int): Int =
        (size * motion.closedRatio * (1f - progress.value)).roundToInt().coerceAtMost(size - minimum)

    // WinUI SplitOpen expands a clip around the anchor, leaving item positions fixed.
    // When the anchor is near an edge, compensate for the part of the clip outside the popup.
    private fun Modifier.splitClip() = drawWithContent {
        val height = size.height.roundToInt()
        val origin = (provider as ComboBoxPositionProvider).revealOriginY.toFloat()
        val offset = abs(origin - height / 2f)
        val initial = maxOf(height * motion.closedRatio / 2f, offset)
        val full = height / 2f + offset
        val radius = initial + (full - initial) * progress.value
        val top = (origin - radius).roundToInt().coerceIn(0, height)
        val bottom = (origin + radius).roundToInt().coerceIn(top, height)
        clipRect(top = top.toFloat(), bottom = bottom.toFloat()) {
            this@drawWithContent.drawContent()
        }
    }

    val comboBoxShadowAlpha: Float get() = checkNotNull(shadowOpacity).value

    // Resolve the direction during placement, after Popup has measured the content.
    fun modifier(elevation: Dp, closing: State<Float>): Modifier {
        val shadowBounds = LayerOutsets(elevation * 2)
        val surface = Modifier.graphicsLayer {
            outsets = shadowBounds
            alpha = if (motion == FlyoutMotion.ComboBox && !provider.applyAnimation) {
                0f
            } else {
                1f - closing.value
            }
            if (motion != FlyoutMotion.Popup) return@graphicsLayer
            val fraction = progress.value
            val elapsed = fraction * PopupDuration
            alpha *= ((elapsed - FlyoutFadeDuration) / FlyoutFadeDuration).coerceIn(0f, 1f)
            val distance = 50.dp.toPx() * (1f - PopupEasing.transform(fraction))
            val placement = provider.targetPlacement
            translationX = horizontalSign * distance
            translationY = when (placement) {
                FlyoutPlacement.Top, FlyoutPlacement.TopAlignedStart, FlyoutPlacement.TopAlignedEnd -> distance
                FlyoutPlacement.Bottom, FlyoutPlacement.BottomAlignedStart, FlyoutPlacement.BottomAlignedEnd -> -distance
                else -> 0f
            }
        }
        if (motion == FlyoutMotion.Popup) return surface
        if (motion == FlyoutMotion.ComboBox) return surface.splitClip()
        return surface.layout { measurable, constraints ->
            val surface = measurable.measure(constraints)
            val width = surface[MenuFullWidth]
            val height = surface[MenuFullHeight]
            layout(width, height) {
                val y = if (opensUp) height - surface.height else 0
                surface.place(if (opensLeft) width - surface.width else 0, y)
            }
        }
    }
}
