package io.github.composefluent.window

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.lerp
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

internal fun windowsCaptionLabels(): Map<Action, String> {
    val locale = Locale.getDefault(Locale.Category.DISPLAY)
    val exit = when {
        locale.language != "zh" -> "Exit full screen"
        locale.country in listOf("TW", "HK", "MO") -> "結束全螢幕"
        else -> "退出全屏"
    }
    // USER32 caption resources are undocumented. Always keep a fallback.
    return mapOf(
        Action.Minimize to (NativeWindow.captionString(900) ?: "Minimize"),
        Action.Maximize to (NativeWindow.captionString(901) ?: "Maximize"),
        Action.Restore to (NativeWindow.captionString(903) ?: "Restore Down"),
        Action.Close to (NativeWindow.captionString(905) ?: "Close"),
        Action.ExitFullScreen to exit
    )
}

internal fun Action.usesSnapFlyout(legacyFrame: Boolean, snapEnabled: Boolean) =
    !legacyFrame && snapEnabled && (this == Action.Maximize || this == Action.Restore)

internal fun tooltipDelay(hoverMs: Long, sinceCloseMs: Long): Long =
    if (sinceCloseMs < 200) hoverMs * 3 / 2 else hoverMs * 2

internal val CaptionSlideEasing = Easing { fraction ->
    val remaining = 1f - fraction
    1f - remaining * remaining * remaining
}

internal fun captionSlideOpacity(from: Float, fraction: Float, snapTarget: Boolean): Float {
    val alpha = from + (1f - from) * CaptionSlideEasing.transform(fraction)
    // Fade during the last third of the slide if the pointer stops over Snap.
    return if (snapTarget) alpha * ((1f - fraction) * 3f).coerceAtMost(1f) else alpha
}

private class TooltipPlacement {
    var anchor = IntOffset.Zero
    var width = 0
    var closedAt = 0L
    var opacity = 0f
    var animate = true
}

@Composable
internal fun WindowsCaptionTooltip(handle: Long, hints: CaptionHints, dark: Boolean, legacyFrame: Boolean) {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val measurer = rememberTextMeasurer()
    val placement = remember(handle) { TooltipPlacement() }
    val action = hints.hoveredAction
    DisposableEffect(handle) {
        onDispose { NativeWindow.hideTooltip(handle) }
    }
    LaunchedEffect(action, handle, dark, density, direction, measurer, legacyFrame) {
        fun opacity(value: Float) {
            placement.opacity = value
            NativeWindow.tooltipOpacity(handle, (value * 255).roundToInt())
        }
        suspend fun hide() {
            if (placement.width == 0) return
            if (placement.animate && placement.opacity > 0f) {
                animate(placement.opacity, 0f, animationSpec = tween(83, easing = LinearEasing)) { alpha, _ ->
                    opacity(alpha)
                }
            }
            NativeWindow.hideTooltip(handle)
            placement.width = 0
            placement.opacity = 0f
            placement.closedAt = System.nanoTime()
        }
        if (action == null) {
            // Allow exit and enter events delivered in adjacent frames to share the popup.
            if (placement.width != 0) delay(32)
            hide()
            return@LaunchedEffect
        }
        val (hover, seconds, snap, motion) = NativeWindow.tooltipSettings()
        placement.animate = motion != 0
        val snapTarget = action.usesSnapFlyout(legacyFrame, snap != 0)
        // Never open over Snap. An already visible tip may pass through this button.
        if (snapTarget && (placement.width == 0 || !placement.animate)) {
            hide()
            return@LaunchedEffect
        }
        if (placement.width == 0) {
            val elapsed = (System.nanoTime() - placement.closedAt) / 1_000_000
            delay(tooltipDelay(hover.toLong(), elapsed))
        }
        val cursor = NativeWindow.tooltipAnchor(handle)
        if (cursor == 0L) {
            hide()
            return@LaunchedEffect
        }
        val target = IntOffset((cursor shr 32).toInt(), cursor.toInt() + with(density) { 20.dp.roundToPx() })
        val acrylic = NativeWindow.prepareTooltip(handle, dark)
        val fill = if (dark) Color(0xff2c2c2c) else Color(0xfffcfcfc)
        val stroke = if (dark) Color(0x33000000) else Color(0x0f000000)
        val ink = if (dark) Color.White else Color(0xe4000000)
        val text = measurer.measure(hints.labels.getValue(action),
            style = TextStyle(color = ink, fontSize = 12.sp, lineHeight = 16.sp), maxLines = 1)
        // WinUI ToolTipBorderPadding is 9,6,9,8 inside a 1 DIP surface stroke.
        val width = text.size.width + with(density) { 20.dp.roundToPx() }
        val height = text.size.height + with(density) { 16.dp.roundToPx() }
        val start = placement.anchor
        val initialWidth = placement.width
        val scope = CanvasDrawScope()
        fun draw(progress: Float) {
            val anchor = lerp(start, target, progress)
            val w = (initialWidth + (width - initialWidth) * progress).roundToInt()
            val bitmap = ImageBitmap(w, height)
            scope.draw(density, direction, Canvas(bitmap), Size(w.toFloat(), height.toFloat())) {
                val line = 1.dp.toPx()
                val radius = 4.dp.toPx()
                if (!acrylic) drawRect(fill)
                drawRoundRect(stroke, Offset(line / 2, line / 2), Size(w - line, height - line),
                    CornerRadius(radius - line / 2), style = Stroke(line))
                drawText(text, topLeft = Offset((w - text.size.width) / 2f, 7.dp.roundToPx().toFloat()))
            }
            val pixels = IntArray(w * height)
            bitmap.readPixels(pixels)
            NativeWindow.drawTooltip(handle, anchor.x, anchor.y, w, height, pixels)
            placement.anchor = anchor
            placement.width = w
        }
        if (!placement.animate) {
            opacity(1f)
            draw(1f)
        } else if (initialWidth == 0) {
            opacity(0f)
            draw(1f)
            animate(0f, 1f, animationSpec = tween(150, easing = LinearEasing)) { alpha, _ -> opacity(alpha) }
        } else {
            // Cancellation leaves the last rendered position and width for the next button.
            val fromAlpha = placement.opacity
            animate(0f, 1f, animationSpec = tween(250, easing = LinearEasing)) { fraction, _ ->
                val alpha = captionSlideOpacity(fromAlpha, fraction, snapTarget)
                if (placement.opacity != alpha) opacity(alpha)
                draw(CaptionSlideEasing.transform(fraction))
            }
        }
        if (!snapTarget) delay(seconds * 1000L)
        hide()
    }
}
