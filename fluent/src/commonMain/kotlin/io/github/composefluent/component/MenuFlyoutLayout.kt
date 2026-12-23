package io.github.composefluent.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp

private val ColumnGap = 12.dp
private val SelectionSize = 16.dp

internal data class MenuSlots(val iconX: Int, val labelX: Int, val trailingWidth: Int)

// A menu's widest label and widest accelerator can occur in different rows.
// Collect their preferred sizes during the existing intrinsic width pass, before
// constraining the labels. This scratch space belongs to one menu, never to a frame.
internal class MenuColumns {
    var slots by mutableStateOf(MenuSlots(0, 0, 0))
        private set

    var check = 0
    var icon = 0
    var label = 0
    var trailing = 0

    // Publish only the final widths, so cached rows also update when the
    // available width stays fixed and another item changes its icon or shortcut.
    fun publish() {
        slots = MenuSlots(check, check + icon, trailing)
    }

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
        val rowConstraints = Constraints.fixedWidth(width)
        columns.publish()
        var totalHeight = 0
        val rows = items.map { item ->
            item.measure(rowConstraints).also { totalHeight += it.height }
        }
        layout(width, constraints.constrainHeight(totalHeight)) {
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
    color: ListItemColor
) {
    val policy = remember(columns, selection != null, icon != null) {
        MenuRowPolicy(columns, selection != null, icon != null)
    }
    Layout(modifier = modifier, measurePolicy = policy, content = {
        if (selection != null) Box(Modifier.size(SelectionSize), contentAlignment = Alignment.Center) { selection() }
        if (icon != null) Box(Modifier.size(ListItemDefaults.iconSize)) { icon() }
        Box { text() }
        if (trailing != null) Box { ListItemTrailing(color, trailing) }
    })
}

private class MenuRowPolicy(
    val columns: MenuColumns,
    val hasSelection: Boolean,
    val hasIcon: Boolean
) : MeasurePolicy {
    private val iconIndex = if (hasSelection) 1 else 0
    private val labelIndex = if (hasIcon) iconIndex + 1 else iconIndex

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int {
        // Only the label and optional shortcut have variable widths.
        val gap = ColumnGap.roundToPx()
        if (hasSelection) columns.check = SelectionSize.roundToPx() + gap
        if (hasIcon) columns.icon = ListItemDefaults.iconSize.roundToPx() + gap
        columns.label = maxOf(columns.label, measurables[labelIndex].maxIntrinsicWidth(height))
        val shortcut = measurables.getOrNull(labelIndex + 1)?.maxIntrinsicWidth(height) ?: 0
        if (shortcut > 0) columns.trailing = maxOf(columns.trailing, shortcut + gap)
        return columns.check + columns.icon + columns.label + columns.trailing
    }

    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints) =
        with(constraints) {
            val loose = copy(minWidth = 0, minHeight = 0)
            val gap = ColumnGap.roundToPx()
            val check = if (hasSelection) measurables[0].measure(loose) else null
            val icon = if (hasIcon) measurables[iconIndex].measure(loose) else null
            val (iconX, labelX, trailingWidth) = columns.slots
            val available = (maxWidth - labelX).coerceAtLeast(0)
            val shortcutWidth = (trailingWidth - gap).coerceIn(0, available)
            val shortcut = measurables.getOrNull(labelIndex + 1)?.measure(loose.copy(maxWidth = shortcutWidth))
            val label = measurables[labelIndex].measure(loose.copy(maxWidth = (available - trailingWidth).coerceAtLeast(0)))
            val height = constrainHeight(maxOf(check?.height ?: 0, icon?.height ?: 0, label.height, shortcut?.height ?: 0))
            val shortcutX = maxWidth - shortcutWidth
            layout(maxWidth, height) {
                check?.placeRelative(0, (height - check.height) / 2)
                icon?.placeRelative(iconX, (height - icon.height) / 2)
                label.placeRelative(labelX, (height - label.height) / 2)
                shortcut?.placeRelative(shortcutX, (height - shortcut.height) / 2)
            }
        }
}
