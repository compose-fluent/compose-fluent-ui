package io.github.composefluent.component

import androidx.compose.runtime.Composable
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
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.util.fastMap
import androidx.compose.ui.util.fastMaxOfOrNull

// Popup rows are unweighted and share one width. Unlike a general Column, we
// don't need to query every row's intrinsic height to distribute vertical space.
@Composable
internal fun PopupItemColumn(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier, measurePolicy = PopupItemMeasurePolicy)
}

private object PopupItemMeasurePolicy : MeasurePolicy {
    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        measurables.fastMaxOfOrNull { it.maxIntrinsicWidth(Constraints.Infinity) } ?: 0

    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints) =
        with(constraints) {
            val width = if (hasFixedWidth) maxWidth else constrainWidth(
                measurables.fastMaxOfOrNull { it.maxIntrinsicWidth(Constraints.Infinity) } ?: 0
            )
            val rowConstraints = Constraints(maxWidth = width)
            var height = 0
            val rows = measurables.fastMap { item ->
                val row = item.measure(rowConstraints)
                height += row.height
                row
            }
            layout(width, constrainHeight(height)) {
                var y = 0
                rows.fastForEach { row ->
                    row.placeRelative(0, y)
                    y += row.height
                }
            }
        }
}
