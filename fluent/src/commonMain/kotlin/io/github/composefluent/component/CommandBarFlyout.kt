package io.github.composefluent.component

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.composefluent.animation.FluentDuration
import io.github.composefluent.animation.FluentEasing
import io.github.composefluent.layout.FixedWidthLayout
import io.github.composefluent.layout.alignLast
import io.github.composefluent.layout.overflow.OverflowActionScope
import io.github.composefluent.layout.overflow.OverflowRow
import io.github.composefluent.layout.overflow.OverflowRowScope
import io.github.composefluent.layout.overflow.rememberOverflowRowState
import kotlin.math.roundToInt

/**
 * A flyout that displays a command bar.
 *
 * @param visible Whether the flyout is visible.
 * @param onDismissRequest Called when the user requests to dismiss the flyout.
 * @param expanded Whether the flyout is expanded to show the secondary items.
 * @param onExpandedChanged Called when the expanded state changes.
 * @param modifier The modifier to apply to the flyout.
 * @param secondary The content to display in the secondary area when the flyout is expanded.
 *  the parameter [hasOverFlowItem] is true when [content] has items that overflow.
 * @param spacing The spacing between items in the command bar.
 * @param positionProvider The position provider for the flyout.
 * @param content The primary content to display in the command bar.
 */
@Composable
fun CommandBarFlyout(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    expanded: Boolean,
    onExpandedChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    secondary: (@Composable MenuFlyoutScope.(hasOverFlowItem: Boolean) -> Unit)? = null,
    spacing: Dp = 4.dp,
    positionProvider: FlyoutPositionProvider = rememberFlyoutPositionProvider(
        initialPlacement = FlyoutPlacement.BottomAlignedEnd,
        adaptivePlacement = true
    ),
    content: OverflowRowScope.() -> Unit
) {
    BasicCommandBarFlyout(
        visible = visible,
        onDismissRequest = onDismissRequest,
        expanded = expanded,
        onExpandedChanged = onExpandedChanged,
        modifier = modifier,
        secondary = secondary,
        spacing = spacing,
        positionProvider = positionProvider,
        content = content,
        isLarge = false
    )
}

/**
 * A large command bar flyout.
 *
 * @param visible Whether the flyout is visible.
 * @param onDismissRequest Called when the user requests to dismiss the flyout.
 * @param expanded Whether the secondary content of the flyout is expanded.
 * @param onExpandedChanged Called when the expanded state changes.
 * @param modifier The modifier to be applied to the flyout.
 * @param secondary The secondary content to be displayed in the flyout.
 * The lambda receives a boolean indicating if there's any overflow items.
 * @param spacing The spacing between items in the flyout.
 * @param positionProvider The position provider for the flyout.
 * @param content The primary content of the flyout.
 */
@Composable
fun LargeCommandBarFlyout(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    expanded: Boolean,
    onExpandedChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    secondary: (@Composable MenuFlyoutScope.(hasOverFlowItem: Boolean) -> Unit)? = null,
    spacing: Dp = 4.dp,
    positionProvider: FlyoutPositionProvider = rememberFlyoutPositionProvider(
        initialPlacement = FlyoutPlacement.BottomAlignedEnd,
        adaptivePlacement = true
    ),
    content: OverflowRowScope.() -> Unit
) {
    BasicCommandBarFlyout(
        visible = visible,
        onDismissRequest = onDismissRequest,
        expanded = expanded,
        onExpandedChanged = onExpandedChanged,
        modifier = modifier,
        secondary = secondary,
        spacing = spacing,
        positionProvider = positionProvider,
        content = content,
        isLarge = true
    )
}

@Composable
private fun BasicCommandBarFlyout(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    expanded: Boolean,
    onExpandedChanged: (Boolean) -> Unit,
    modifier: Modifier,
    secondary: (@Composable MenuFlyoutScope.(hasOverFlowItem: Boolean) -> Unit)? = null,
    spacing: Dp ,
    positionProvider: FlyoutPositionProvider,
    isLarge: Boolean,
    content: OverflowRowScope.() -> Unit
) {
    val state = rememberOverflowRowState()
    val scope = remember(content) { mutableStateOf<OverflowActionScope?>(null) }
    BasicFlyout(
        modifier = modifier,
        visible = visible,
        onDismissRequest = onDismissRequest,
        positionProvider = positionProvider,
        contentPadding = PaddingValues()
    ) {
        val menuFlyoutScope = remember { MenuFlyoutScopeImpl() }
        val arrangement = Arrangement.spacedBy(spacing, Alignment.Start)
        val headerHeight = if (isLarge) {
            CommandBarDefaults.CommandBarLargeHeight
        } else {
            CommandBarDefaults.CommandBarStandardHeight
        }
        val transition = updateTransition(expanded, label = "Command bar expansion")
        val fraction = transition.animateFloat(transitionSpec = { expandSpec() }) { if (it) 1f else 0f }
        // Measure the complete bar at its target width. Only the outer viewport
        // changes height, so opening More does not re-query every item's width.
        Layout(modifier = Modifier.clipToBounds(), content = {
            FixedWidthLayout(
                header = {
                    OverflowRow(
                        state = state,
                        horizontalArrangement = if (!state.overflowRange.isEmpty() || secondary != null) {
                            Arrangement.alignLast(arrangement, Alignment.End)
                        } else {
                            arrangement
                        },
                        overflowAction = {
                            CommandBarMoreButton(isLarge) {
                                onExpandedChanged(!expanded)
                            }
                            SideEffect {
                                scope.value = this@OverflowRow
                            }
                        },
                        content = content,
                        alwaysShowOverflowAction = secondary != null,
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .height(headerHeight)
                            .animateContentSize(expandSpec())
                    )
                },
                content = {
                    if (transition.currentState || transition.targetState || transition.isRunning) {
                        val reveal = Modifier.clipToBounds().layout { measurable, constraints ->
                            val panel = measurable.measure(constraints)
                            layout(panel.width, panel.height) {
                                panel.place(0, (panel.height * fraction.value).roundToInt() - panel.height)
                            }
                        }
                        PopupItemColumn(reveal.padding(bottom = 3.dp)) {
                            MenuFlyoutSeparator(modifier = Modifier.padding(horizontal = 1.dp))
                            scope.value?.apply {
                                repeat(overflowItemCount) { overflowItem(it) }
                            }
                            secondary?.invoke(menuFlyoutScope, !state.overflowRange.isEmpty())
                        }
                    }
                }
            )
        }) { children, constraints ->
            val bar = children.single().measure(constraints)
            val header = minOf(headerHeight.roundToPx(), bar.height)
            val visibleHeight = header + ((bar.height - header) * fraction.value).roundToInt()
            layout(bar.width, visibleHeight) { bar.place(0, 0) }
        }
    }
}

private fun <T> expandSpec() =
    tween<T>(FluentDuration.ShortDuration, easing = FluentEasing.FastInvokeEasing)
