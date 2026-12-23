package io.github.composefluent.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.VerticalAlignmentLine
import androidx.compose.ui.layout.VerticalRuler
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private val ContentStart = VerticalAlignmentLine(::minOf)
private val CheckEnd = VerticalAlignmentLine(::maxOf)
private val IconEnd = VerticalAlignmentLine(::maxOf)
private val ShortcutWidth = VerticalAlignmentLine(::maxOf)

// A menu's widest label and widest accelerator can occur in different rows.
// Collect their preferred sizes during the existing intrinsic width pass, before
// constraining the labels. This scratch space belongs to one menu, never to a frame.
internal class MenuColumns {
    // A nested menu must never consume its parent's rulers.
    val iconStart = VerticalRuler()
    val labelStart = VerticalRuler()
    val shortcutStart = VerticalRuler()

    var check = 0
    var icon = 0
    var label = 0
    var trailing = 0

    fun reset() {
        check = 0
        icon = 0
        label = 0
        trailing = 0
    }
}

@Composable
internal fun MenuFlyoutColumn(modifier: Modifier, content: @Composable MenuFlyoutScope.() -> Unit) {
    val columns = remember { MenuColumns() }
    val scope = remember { MenuFlyoutScopeImpl(columns) }
    Layout(content = { scope.content() }, modifier = modifier) { items, constraints ->
        columns.reset()
        val preferred = items.maxOfOrNull { it.maxIntrinsicWidth(Constraints.Infinity) } ?: 0
        val width = constraints.constrainWidth(preferred)
        val rows = items.map { it.measure(Constraints.fixedWidth(width)) }
        val height = constraints.constrainHeight(rows.sumOf { it.height })
        // Lines pass through the row's padding, border and optional submenu container.
        fun maxLine(line: AlignmentLine) = rows.maxOfOrNull { it[line] } ?: AlignmentLine.Unspecified
        val inset = maxLine(ContentStart).coerceAtLeast(0)
        val check = (maxLine(CheckEnd).coerceAtLeast(0) - inset).coerceAtLeast(0)
        val icon = (maxLine(IconEnd).coerceAtLeast(0) - inset).coerceAtLeast(0)
        val trailing = (maxLine(ShortcutWidth).coerceAtLeast(0) - inset).coerceAtLeast(0)
        layout(width, height, rulers = {
            columns.iconStart providesRelative (inset + check).toFloat()
            columns.labelStart providesRelative (inset + check + icon).toFloat()
            columns.shortcutStart providesRelative (width - inset - trailing).toFloat()
        }) {
            var y = 0
            rows.forEach {
                it.place(0, y)
                y += it.height
            }
        }
    }
}

@Composable
internal fun MenuItemRow(
    columns: MenuColumns,
    modifier: Modifier,
    selection: (@Composable () -> Unit)?,
    icon: (@Composable () -> Unit)?,
    text: @Composable () -> Unit,
    trailing: (@Composable () -> Unit)?,
) {
    val policy = remember(columns) { MenuRowPolicy(columns) }
    Layout(modifier = modifier, measurePolicy = policy, content = {
        Box(contentAlignment = Alignment.Center) {
            if (selection != null) Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) { selection() }
        }
        Box { if (icon != null) Box(Modifier.size(ListItemDefaults.iconSize)) { icon() } }
        Box { text() }
        Box { trailing?.invoke() }
    })
}

private class MenuRowPolicy(
    val columns: MenuColumns,
) : MeasurePolicy {
    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int {
        val gap = 12.dp.roundToPx()
        fun width(index: Int) = measurables[index].maxIntrinsicWidth(height)
        fun padded(index: Int) = width(index).let { if (it == 0) 0 else it + gap }
        columns.check = maxOf(columns.check, padded(0))
        columns.icon = maxOf(columns.icon, padded(1))
        columns.label = maxOf(columns.label, width(2))
        columns.trailing = maxOf(columns.trailing, padded(3))
        return columns.check + columns.icon + columns.label + columns.trailing
    }

    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints) =
        with(constraints) {
            val loose = copy(minWidth = 0, minHeight = 0)
            val gap = 12.dp.roundToPx()
            val check = measurables[0].measure(loose)
            val icon = measurables[1].measure(loose)
            val iconX = maxOf(columns.check, if (check.width > 0) check.width + gap else 0)
            val labelX = iconX + maxOf(columns.icon, if (icon.width > 0) icon.width + gap else 0)
            val available = (maxWidth - labelX).coerceAtLeast(0)
            val shortcutWidth = (columns.trailing - gap).coerceIn(0, available)
            val shortcut = measurables[3].measure(loose.copy(maxWidth = shortcutWidth))
            val label = measurables[2].measure(loose.copy(maxWidth = (available - columns.trailing).coerceAtLeast(0)))
            val height = constrainHeight(maxOf(check.height, icon.height, label.height, shortcut.height))
            val shortcutX = maxWidth - shortcutWidth
            val lines = mapOf<AlignmentLine, Int>(
                ContentStart to 0,
                CheckEnd to if (check.width == 0) 0 else check.width + gap,
                IconEnd to if (icon.width == 0) 0 else icon.width + gap,
                ShortcutWidth to shortcut.width
            )
            layout(maxWidth, height, alignmentLines = lines) {
                // Alignment-line queries can place rows before rulers are available.
                fun placeAt(child: Placeable, ruler: VerticalRuler, start: Int) {
                    val rtl = layoutDirection == LayoutDirection.Rtl
                    val fallback = if (rtl) maxWidth - start else start
                    val x = ruler.current(fallback.toFloat()).roundToInt()
                    val left = if (rtl) x - child.width else x
                    child.place(left, (height - child.height) / 2)
                }
                check.placeRelative(0, (height - check.height) / 2)
                placeAt(icon, columns.iconStart, iconX)
                placeAt(label, columns.labelStart, labelX)
                placeAt(shortcut, columns.shortcutStart, shortcutX)
            }
        }
}
