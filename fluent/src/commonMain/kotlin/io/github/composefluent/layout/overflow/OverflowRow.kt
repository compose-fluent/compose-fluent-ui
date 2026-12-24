package io.github.composefluent.layout.overflow

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.layout.LazyLayout
import androidx.compose.foundation.lazy.layout.LazyLayoutMeasurePolicy
import androidx.compose.foundation.lazy.layout.LazyLayoutPrefetchState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.util.fastForEachIndexed
import io.github.composefluent.component.BasicFlyout
import io.github.composefluent.component.BasicFlyoutContainer
import io.github.composefluent.component.EagerPopupItemLimit
import io.github.composefluent.component.FlyoutContainerScope
import io.github.composefluent.component.LazyOverflowItems
import io.github.composefluent.component.scrollbar

/**
 * Common row logic for TopNav, BreadcrumbBar, CommandBar, etc.
 */

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun OverflowRow(
    modifier: Modifier = Modifier,
    overflow: OverflowPosition = OverflowPosition.End,
    state: OverflowRowState = rememberOverflowRowState(),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    overflowAction: @Composable OverflowActionScope.() -> Unit = {},
    contentPadding: PaddingValues = PaddingValues(),
    alwaysShowOverflowAction: Boolean = false,
    content: OverflowRowScope.() -> Unit
): OverflowActionScope {
    val contentState = rememberUpdatedState(content)
    val action = rememberUpdatedState(overflowAction)
    // The row and a separately hosted popup must see the same item provider.
    val scope = remember(state) {
        derivedStateOf(referentialEqualityPolicy()) {
            val intervals = OverflowRowIntervalContent(contentState.value)
            val current = OverflowActionScopeImpl(OverflowRowItemProvider(state, intervals), state)
            intervals.item("_overflow_action", "_overflow_action") {
                action.value.invoke(current)
            }
            current
        }
    }.value
    val itemProviderState = remember(scope) { { scope.provider } }
    LazyLayout(
        itemProvider = itemProviderState,
        prefetchState = remember { LazyLayoutPrefetchState() },
        measurePolicy = rememberOverflowRowItemMeasurePolicy(
            state,
            itemProviderState,
            overflow,
            horizontalArrangement,
            verticalAlignment,
            contentPadding,
            alwaysShowOverflowAction
        ),
        modifier = modifier
    )
    return scope
}

/**
 * Determines the position of the overflow action within the [OverflowRow].
 *
 * This enum defines where the overflow indicator (e.g., a three-dot button) should be
 * positioned relative to the other items in the row when there is not enough space to display
 * all items.
 *
 * - **Start**: The overflow action is placed at the start (left in LTR, right in RTL) of the row.
 *   Leading items are hidden, keeping the end of the row visible.
 * - **Center**: The overflow action is placed in the center of the row. Items that overflow will
 *   be hidden in the middle, keeping items visible at both ends.
 * - **End**: The overflow action is placed at the end (right in LTR, left in RTL) of the row.
 *   Trailing items are hidden, keeping the start of the row visible.
 */
enum class OverflowPosition {
    Start,
    Center,
    End
}

/**
 * Scope for the overflow action.
 *
 * This scope provides information about the items that are currently in the overflow and allows
 * rendering them.
 */
interface OverflowActionScope {

    /**
     * The number of items that are currently in the overflow.
     */
    val overflowItemCount: Int

    /**
     * Returns the key for the item at the specified [index] in the overflow menu.
     *
     * This key is used to uniquely identify the item when it's displayed in the
     * overflow menu (e.g., in a [LazyColumn]).
     *
     * @param index The index of the item within the overflow menu.
     * @return The unique key associated with the item at the given index.
     */
    fun overflowItemKey(index: Int): Any

    /**
     * Returns the content type for the item at the given [index] in the overflow area.
     * This is used by [LazyColumn] to optimize item recycling.
     *
     * @param index The index of the item in the overflow area.
     * @return The content type of the item, or `null` if there is no specific type.
     */
    fun overflowItemContentType(index: Int): Any?

    /**
     * Composable function to render an item within the overflow area.
     *
     * @param index The index of the item within the overflow area. This index is relative
     *              to the start of the overflow range, not the overall item list.
     */
    @Composable
    fun overflowItem(index: Int)
}

/**
 * A container for displaying overflow items in a flyout.
 *
 * This composable provides a flyout that appears when the overflow action button is clicked.
 * It displays the overflow items within a scrollable column inside the flyout.
 *
 * @param actionButton The composable that represents the overflow action button. When clicked,
 *        it triggers the flyout to be shown. The content of the action button will be passed to the
 *        [BasicFlyoutContainer] `content` param.
 */
@Composable
fun OverflowActionScope.OverflowFlyoutContainer(
    actionButton: @Composable FlyoutContainerScope.() -> Unit
) {
    BasicFlyoutContainer(
        flyout = {
            BasicFlyout(
                visible = isFlyoutVisible,
                onDismissRequest = { isFlyoutVisible = false },
                contentPadding = PaddingValues(),
                content = {
                    if (overflowItemCount > EagerPopupItemLimit) {
                        LazyOverflowItems(padding = PaddingValues(vertical = 3.dp))
                    } else {
                        val scrollState = rememberScrollState()
                        Column(
                            modifier = Modifier
                                .scrollbar(state = scrollState, orientation = Orientation.Vertical)
                                .verticalScroll(scrollState)
                                .width(IntrinsicSize.Max)
                                .padding(vertical = 3.dp)
                        ) {
                            repeat(overflowItemCount) {
                                overflowItem(it)
                            }
                        }
                    }
                }
            )
        },
        content = actionButton
    )
}

/**
 * A flyout container that displays the overflow items in a lazy column.
 *
 * This composable provides a container for overflow actions that are displayed within a flyout.
 * It uses a [LazyColumn] to display the overflow items, which enables efficient rendering of a large number of items.
 * The lazy column is scrollable and includes a scrollbar.
 *
 * @param actionButton The composable that triggers the display of the overflow flyout.
 *   This is typically a button or an icon that, when clicked, shows the overflow items.
 */
@Composable
fun OverflowActionScope.LazyOverflowFlyoutContainer(
    actionButton: @Composable FlyoutContainerScope.() -> Unit
) {
    BasicFlyoutContainer(
        flyout = {
            BasicFlyout(
                visible = isFlyoutVisible,
                onDismissRequest = { isFlyoutVisible = false },
                contentPadding = PaddingValues(),
                content = {
                    val listState = rememberLazyListState()
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(vertical = 3.dp),
                        modifier = Modifier.scrollbar(state = listState)
                            .widthIn(max = 120.dp)
                    ) {
                        items(
                            count = overflowItemCount,
                            key = ::overflowItemKey,
                            contentType = ::overflowItemContentType,
                        ) {
                            overflowItem(it)
                        }
                    }
                }
            )
        },
        content = actionButton
    )
}

private class OverflowActionScopeImpl(
    val provider: OverflowRowItemProvider,
    private val state: OverflowRowState
) : OverflowActionScope {

    override val overflowItemCount: Int
        get() {
            // After a data change the previous layout range can outlive its rows for one frame.
            // Exclude the final synthetic action even when all primary commands disappear.
            val range = state.overflowRange
            return (minOf(range.last, provider.itemCount - 2) - range.first + 1).coerceAtLeast(0)
        }

    override fun overflowItemContentType(index: Int): Any? {
        return provider.getContentType(state.overflowRange.first + index)
    }

    @Composable
    override fun overflowItem(index: Int) {
        val targetIndex = state.overflowRange.first + index
        return provider.Item(
            targetIndex,
            overflowItemKey(index),
            OverflowRowItemScope.OnOverflow
        )
    }

    override fun overflowItemKey(index: Int): Any {
        return provider.getKey(state.overflowRange.first + index)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun rememberOverflowRowItemMeasurePolicy(
    state: OverflowRowState,
    itemProviderLambda: () -> OverflowRowItemProvider,
    overflow: OverflowPosition,
    horizontalArrangement: Arrangement.Horizontal,
    verticalAlignment: Alignment.Vertical,
    contentPadding: PaddingValues,
    alwaysShowOverflowAction: Boolean
) = remember<LazyLayoutMeasurePolicy>(
    state,
    itemProviderLambda,
    overflow,
    horizontalArrangement,
    verticalAlignment,
    contentPadding,
    alwaysShowOverflowAction
) {
    LazyLayoutMeasurePolicy { constraints ->
        val itemCount = itemProviderLambda().itemCount - 1 // The last slot is the action.
        if (itemCount == 0 && !alwaysShowOverflowAction) {
            state.overflowRange = IntRange.EMPTY
            return@LazyLayoutMeasurePolicy layout(constraints.minWidth, constraints.minHeight) {}
        }

        val left = contentPadding.calculateLeftPadding(layoutDirection).roundToPx()
        val top = contentPadding.calculateTopPadding().roundToPx()
        val horizontalPadding = left + contentPadding.calculateRightPadding(layoutDirection).roundToPx()
        val verticalPadding = top + contentPadding.calculateBottomPadding().roundToPx()
        val itemConstraints = constraints.offset(-horizontalPadding, -verticalPadding)
            .copy(minWidth = 0, minHeight = 0)
        if (itemConstraints.maxWidth == 0 || itemConstraints.maxHeight == 0) {
            state.overflowRange = 0 until itemCount
            return@LazyLayoutMeasurePolicy layout(constraints.minWidth, constraints.minHeight) {}
        }

        fun measureAction() = compose(itemCount).firstOrNull()?.measure(itemConstraints)
        val spacing = horizontalArrangement.spacing.roundToPx()
        var action = if (alwaysShowOverflowAction) measureAction() else null
        val available = itemConstraints.maxWidth - (action?.let { it.width + spacing } ?: 0)
        val prefix = mutableListOf<Placeable>()
        val suffix = mutableListOf<Placeable>()
        var primaryWidth = 0

        // Try the preferred edge first. Center alternates edges, keeping a contiguous
        // overflow range. Spacing is charged between placed items, never after the last.
        fun fromEnd(index: Int) = when (overflow) {
            OverflowPosition.Start -> true
            OverflowPosition.Center -> index % 2 == 1
            OverflowPosition.End -> false
        }

        for (index in 0 until itemCount) {
            val gap = if (index == 0) 0 else spacing
            val remaining = available - primaryWidth - gap
            if (remaining <= 0) break
            val end = fromEnd(index)
            val itemIndex = if (end) itemCount - suffix.size - 1 else prefix.size
            val item = compose(itemIndex).first().measure(itemConstraints)
            if (item.width > remaining) break
            if (end) suffix.add(item) else prefix.add(item)
            primaryWidth += gap + item.width
        }

        if (!alwaysShowOverflowAction && prefix.size + suffix.size < itemCount) {
            // No secondary commands: avoid even composing More when all items fit.
            // Undo the last accepted items until the action also fits, including when
            // the primary items consumed exactly all the space with more still pending.
            action = measureAction()
            val actionWidth = action?.width
            if (actionWidth != null) {
                val limit = itemConstraints.maxWidth - actionWidth - spacing
                while (primaryWidth > limit && (prefix.isNotEmpty() || suffix.isNotEmpty())) {
                    val last = prefix.size + suffix.size - 1
                    val edge = if (fromEnd(last)) suffix else prefix
                    val removed = edge.removeAt(edge.lastIndex)
                    primaryWidth -= removed.width + if (last == 0) 0 else spacing
                }
            }
        }

        state.overflowRange = prefix.size until itemCount - suffix.size
        val onlyAction = prefix.isEmpty() && suffix.isEmpty()
        val contentWidth = primaryWidth + (action?.let { it.width + if (onlyAction) 0 else spacing } ?: 0)
        val visible = prefix
        if (action != null) visible.add(action)
        for (index in suffix.indices.reversed()) visible.add(suffix[index])

        val width = constraints.constrainWidth(contentWidth + horizontalPadding)
        val height = constraints.constrainHeight((visible.maxOfOrNull { it.height } ?: 0) + verticalPadding)
        val sizes = IntArray(visible.size) { visible[it].width }
        val positions = IntArray(sizes.size)
        if (onlyAction && alwaysShowOverflowAction && action != null) {
            positions[0] = Alignment.End.align(action.width, width - horizontalPadding, layoutDirection)
        } else if (visible.isNotEmpty()) {
            with(horizontalArrangement) {
                arrange(width - horizontalPadding, sizes, layoutDirection, positions)
            }
        }
        layout(width, height) {
            visible.fastForEachIndexed { index, item ->
                item.place(
                    left + positions[index],
                    top + verticalAlignment.align(item.height, height - verticalPadding)
                )
            }
        }
    }
}
