package io.github.composefluent.window

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import kotlinx.coroutines.delay

internal val CaptionButtonWidth = 46.dp
internal val CaptionButtonHeight = 32.dp

internal enum class Action(val glyph: Char) {
    Minimize('\uE921'), Maximize('\uE922'), Restore('\uE923'), ExitFullScreen('\uE73F'), Close('\uE8BB')
}

internal data class CaptionStyle(
    val foreground: Color,
    val font: FontFamily? = null,
    val active: Boolean = true,
    val accent: Color = Color.Unspecified
) {
    val dark = foreground.luminance() > .5f
    val disabled = if (dark) Color(0x5DFFFFFF) else Color(0x5C000000)
    val secondary = if (dark) Color(0xC8FFFFFF) else Color(0x9B000000)
    val tertiary = if (dark) Color(0x8BFFFFFF) else Color(0x72000000)
    val hoverFill = if (dark) Color(0x0FFFFFFF) else Color(0x09000000)
    val pressFill = if (dark) Color(0x0BFFFFFF) else Color(0x06000000)
}

@Composable
internal fun CaptionButton(
    action: Action,
    style: CaptionStyle,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    nativeState: Int = 0,
    onClick: () -> Unit
) {
    val label = if (action == Action.ExitFullScreen) "Exit full screen" else action.name
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    val press by source.collectIsPressedAsState()
    val hovered = enabled && (hover || nativeState == 1)
    val pressed = enabled && (press || nativeState == 2)
    val accent = when (action) {
        Action.Close -> Color(0xFFC42B1C)
        else -> style.accent
    }
    val background = when {
        pressed -> if (accent != Color.Unspecified) accent.copy(alpha = .9f) else style.pressFill
        hovered -> if (accent != Color.Unspecified) accent else style.hoverFill
        else -> Color.Transparent
    }
    val ink = when {
        !enabled -> style.disabled
        pressed && accent != Color.Unspecified -> Color.White.copy(alpha = .7f)
        hovered && accent != Color.Unspecified -> Color.White
        pressed -> if (style.active) style.secondary else style.tertiary
        !style.active && !hovered -> style.disabled
        else -> style.foreground
    }
    val bounds = modifier.size(CaptionButtonWidth, CaptionButtonHeight).background(background)
    Box(
        bounds.clickable(source, null, enabled, label, Role.Button, onClick),
        contentAlignment = Alignment.Center
    ) {
        // The system owns the maximize/restore flyout. Do not cover it with a tooltip.
        if (hovered && !pressed && action != Action.Maximize && action != Action.Restore) {
            CaptionTooltip(label, style)
        }
        if (style.font != null) {
            BasicText(action.glyph.toString(), style = TextStyle(
                color = ink, fontFamily = style.font, fontSize = 10.sp
            ))
        } else {
            FallbackGlyph(action, ink)
        }
    }
}

@Composable
private fun CaptionTooltip(label: String, style: CaptionStyle) {
    val visible = remember { mutableStateOf(false) }
    LaunchedEffect(label) {
        delay(500)
        visible.value = true
    }
    if (!visible.value) return
    val offset = with(LocalDensity.current) { 36.dp.roundToPx() }
    Popup(alignment = Alignment.TopCenter, offset = IntOffset(0, offset)) {
        val shape = RoundedCornerShape(4.dp)
        BasicText(
            label, Modifier.shadow(4.dp, shape)
                .background(if (style.dark) Color(0xff2c2c2c) else Color(0xfff9f9f9), shape)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            style = TextStyle(color = style.foreground, fontSize = 12.sp, lineHeight = 16.sp)
        )
    }
}

@Composable
private fun FallbackGlyph(action: Action, ink: Color) {
    Canvas(Modifier.size(13.dp)) {
        val stroke = 1.dp.toPx().coerceAtLeast(1f)
        fun point(x: Int, y: Int) = center + Offset(x.dp.toPx(), y.dp.toPx())
        fun line(x: Int, y: Int, endX: Int, endY: Int) =
            drawLine(ink, point(x, y), point(endX, endY), stroke)
        when (action) {
            Action.Minimize -> line(-5, 0, 5, 0)
            Action.Maximize -> drawRect(ink, point(-5, -5), Size(10.dp.toPx(), 10.dp.toPx()), style = Stroke(stroke))
            Action.Restore -> {
                drawRect(ink, point(-5, -3), Size(8.dp.toPx(), 8.dp.toPx()), style = Stroke(stroke))
                line(-3, -3, -3, -5)
                line(-3, -5, 5, -5)
                line(5, -5, 5, 3)
                line(5, 3, 3, 3)
            }
            Action.ExitFullScreen -> {
                for (d in -1..1 step 2) {
                    line(d * 5, -d * 5, d, -d)
                    line(d, -d, d, -d * 5)
                    line(d, -d, d * 5, -d)
                }
            }
            Action.Close -> {
                line(-5, -5, 5, 5)
                line(-5, 5, 5, -5)
            }
        }
    }
}

@Composable
internal fun TitleBar(
    height: Dp,
    title: String,
    icon: Painter?,
    style: CaptionStyle,
    leading: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
    leadingSpace: Dp = 14.dp,
    controls: @Composable RowScope.() -> Unit = {}
) {
    Row(modifier.fillMaxWidth().height(height), verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) leading() else Spacer(Modifier.width(leadingSpace))
        if (icon != null) Image(icon, null, Modifier.padding(start = 6.dp).size(16.dp))
        BasicText(
            title, Modifier.weight(1f).padding(start = 16.dp),
            style = TextStyle(color = style.foreground, fontSize = 12.sp, lineHeight = 16.sp),
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        controls()
    }
}

@Composable
internal fun MacTitleBarFrame(
    fullscreen: Boolean,
    leading: (@Composable () -> Unit)?,
    title: String,
    icon: Painter?,
    captionBarHeight: Dp,
    foreground: Color,
    content: @Composable (WindowInsets, WindowInsets) -> Unit
) {
    Box {
        val buttons = if (fullscreen) WindowInsets(0) else WindowInsets(left = 80.dp)
        content(if (fullscreen) WindowInsets(0) else WindowInsets(top = captionBarHeight), buttons)
        if (fullscreen) return@Box
        TitleBar(captionBarHeight, title, icon, CaptionStyle(foreground), leading,
            Modifier.windowInsetsPadding(buttons), leadingSpace = 2.dp)
    }
}
