package io.github.composefluent.window

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.composefluent.window.windows.LocalMenuKeyboardMode

private val LocalWindowsMenuDarkMode = staticCompositionLocalOf { false }
private val LocalRowsWithIconAndCheck = staticCompositionLocalOf<MutableIntState?> { null }

@Composable
internal fun WindowsMenuDefaults(darkMode: Boolean, content: @Composable () -> Unit) {
    val rowsWithIconAndCheck = remember { mutableIntStateOf(0) }
    CompositionLocalProvider(
        LocalWindowsMenuDarkMode provides darkMode,
        LocalRowsWithIconAndCheck provides rowsWithIconAndCheck,
        content = content
    )
}

/**
 * A menu row matching the Windows caption menu. Place rows and [WindowsMenuSeparator] in a
 * `Column(Modifier.width(IntrinsicSize.Max).padding(vertical = 3.dp))` inside [WindowsContextMenu].
 *
 * [shortcut] is a display hint. [isDefault] emphasizes the label and shortcut.
 * Supply [checked] for a toggle. Update the value and dismiss the menu in [onClick] as needed.
 */
@ExperimentalWindowApi
@Composable
fun WindowsMenuItem(
    text: String,
    modifier: Modifier = Modifier,
    icon: Painter? = null,
    shortcut: String? = null,
    checked: Boolean? = null,
    enabled: Boolean = true,
    isDefault: Boolean = false,
    onClick: () -> Unit
) {
    val dark = LocalWindowsMenuDarkMode.current
    val keyboardMode = LocalMenuKeyboardMode.current
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val focused by interactions.collectIsFocusedAsState()
    val pressed by interactions.collectIsPressedAsState()
    // As in the caption menu, reserve a separate check column for the entire
    // menu while any row has both an icon and a toggle, even if unchecked.
    val rowsWithIconAndCheck = LocalRowsWithIconAndCheck.current
    val needsBoth = icon != null && checked != null
    if (needsBoth && rowsWithIconAndCheck != null) {
        DisposableEffect(rowsWithIconAndCheck) {
            rowsWithIconAndCheck.intValue++
            onDispose { rowsWithIconAndCheck.intValue-- }
        }
    }
    val iconAndCheck = needsBoth || (rowsWithIconAndCheck?.intValue ?: 0) > 0
    val action = if (checked == null) {
        Modifier.clickable(interactions, indication = null, enabled = enabled, onClick = onClick)
    } else {
        Modifier.toggleable(checked, interactions, indication = null, enabled = enabled) { onClick() }
    }
    Row(
        modifier.widthIn(min = WindowsMenuStyle.minWidth).fillMaxWidth()
            .heightIn(min = WindowsMenuStyle.minHeight)
            .then(action)
            .drawBehind {
                // A click retains focus even after the pointer moves to another row.
                val highlighted = if (keyboardMode?.value == true) focused else hovered
                if (enabled && highlighted) {
                    drawWindowsMenuHighlight(dark, pressed, 0f, size.height)
                }
                drawWindowsMenuSymbols(size.height / 2f, dark, enabled, iconAndCheck, icon, checked == true)
            }
            .padding(start = WindowsMenuStyle.labelStart(iconAndCheck), end = WindowsMenuStyle.trailing)
            .padding(vertical = WindowsMenuStyle.verticalPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicText(
            text, Modifier.weight(1f), style = WindowsMenuStyle.labelStyle(dark, enabled, isDefault),
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        if (shortcut != null) {
            Spacer(Modifier.width(WindowsMenuStyle.shortcutGap))
            BasicText(
                shortcut, style = WindowsMenuStyle.shortcutStyle(dark, enabled, isDefault),
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** A full-width divider between groups of [WindowsMenuItem] rows in a [WindowsContextMenu]. */
@ExperimentalWindowApi
@Composable
fun WindowsMenuSeparator(modifier: Modifier = Modifier) {
    Spacer(modifier.fillMaxWidth().height(WindowsMenuStyle.line)
        .background(WindowsMenuStyle.separator(LocalWindowsMenuDarkMode.current)))
}

// The caption menu and application rows use the same metrics, colors and drawing primitives.
internal object WindowsMenuStyle {
    val minWidth = 202.dp
    val minHeight = 32.dp
    val verticalPadding = 4.dp
    val trailing = 16.dp
    val shortcutGap = 12.dp
    val line = 1.dp

    fun labelStart(iconAndCheck: Boolean) = if (iconAndCheck) 64.dp else 44.dp
    fun separator(dark: Boolean) = if (dark) Color(0x15ffffff) else Color(0x0f000000)
    fun ink(dark: Boolean, enabled: Boolean) = when {
        enabled -> if (dark) Color.White else Color(0xe4000000)
        dark -> Color(0x5dffffff)
        else -> Color(0x5c000000)
    }

    fun labelStyle(dark: Boolean, enabled: Boolean, isDefault: Boolean) = TextStyle(
        color = ink(dark, enabled), fontSize = 14.sp,
        fontWeight = if (isDefault) FontWeight.Bold else FontWeight.Normal
    )

    fun shortcutStyle(dark: Boolean, enabled: Boolean, isDefault: Boolean) = TextStyle(
        color = if (enabled) ink(dark, true).copy(alpha = .66f) else ink(dark, false), fontSize = 12.sp,
        fontWeight = if (isDefault) FontWeight.Bold else FontWeight.Normal
    )
}

internal fun DrawScope.drawWindowsMenuHighlight(dark: Boolean, pressed: Boolean, top: Float, height: Float) {
    val fill = if (dark) Color(0x0fffffff) else Color(0x09000000)
    drawRoundRect(
        if (pressed) fill.copy(alpha = fill.alpha * .65f) else fill,
        Offset(5.dp.toPx(), top + 2.dp.toPx()),
        Size(size.width - 10.dp.toPx(), height - 4.dp.toPx()), CornerRadius(4.dp.toPx())
    )
}

internal fun DrawScope.drawWindowsMenuSymbols(
    center: Float, dark: Boolean, enabled: Boolean, iconAndCheck: Boolean,
    icon: Painter?, checked: Boolean, glyph: TextLayoutResult? = null
) {
    fun fromStart(x: Float) = if (layoutDirection == LayoutDirection.Rtl) size.width - x else x
    val iconX = fromStart(if (iconAndCheck) 40.dp.toPx() else 20.dp.toPx())
    if (glyph != null) {
        drawText(glyph, topLeft = Offset(iconX - glyph.size.width / 2f, center - glyph.size.height / 2f))
    }
    if (icon != null) {
        val side = 16.dp.toPx()
        translate(iconX - side / 2f, center - side / 2f) {
            with(icon) { draw(Size(side, side), alpha = if (enabled) 1f else .36f) }
        }
    }
    if (checked) {
        val color = WindowsMenuStyle.ink(dark, enabled)
        val checkX = fromStart(20.dp.toPx())
        val turn = Offset(checkX - 2.dp.toPx(), center + 4.dp.toPx())
        drawLine(color, Offset(checkX - 6.dp.toPx(), center), turn, 1.5.dp.toPx(), StrokeCap.Round)
        drawLine(color, turn, Offset(checkX + 6.dp.toPx(), center - 4.dp.toPx()), 1.5.dp.toPx(), StrokeCap.Round)
    }
}
