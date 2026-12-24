package io.github.composefluent.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.animation.FluentDuration
import kotlinx.coroutines.launch

/**
 * A composable function that creates a horizontal filter component with scrollable items.
 * It displays navigation buttons when the viewport has room for both buttons and a filter.
 *
 * @param modifier Modifier for styling and layout of the filter.
 * @param state The [ScrollState] to manage the horizontal scroll.
 * @param content The composable content (items) within the filter row.
 */
@Composable
fun LiteFilter(
    modifier: Modifier = Modifier,
    state: ScrollState = rememberScrollState(),
    content: @Composable RowScope.() -> Unit
) {
    LiteFilterLayout(modifier, state, { state.viewportSize }) { row ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = row.horizontalScroll(state),
            content = content
        )
    }
}

/**
 * A horizontally scrolling filter strip that composes items as they enter the viewport.
 * Narrow strips keep native scrolling and keyboard navigation without overlay buttons.
 */
@ExperimentalFluentApi
@Composable
fun LazyLiteFilter(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    content: LazyListScope.() -> Unit
) {
    LiteFilterLayout(modifier, state, { state.layoutInfo.viewportSize.width }) { row ->
        LazyRow(
            state = state,
            modifier = row,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            content = content
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LiteFilterLayout(
    modifier: Modifier,
    state: ScrollableState,
    viewportWidth: () -> Int,
    content: @Composable (Modifier) -> Unit
) {
    Box(modifier = modifier.heightIn(40.dp)) {
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val density = LocalDensity.current
        val inset = with(density) { ArrowInset.toPx() }
        // Below this width, leave room for the filters and use native scrolling.
        val minimumWidth = with(density) { (ArrowInset * 2 + buttonMinHeight).roundToPx() }
        var showButtons by remember(minimumWidth) { mutableStateOf(false) }
        val isPreviousVisible = showButtons && state.canScrollBackward
        val isNextVisible = showButtons && state.canScrollForward
        val start = if (isPreviousVisible) inset else 0f
        val end = if (isNextVisible) inset else 0f
        val left = if (rtl) end else start
        val right = if (rtl) start else end
        val parentSpec = LocalBringIntoViewSpec.current
        val viewport = remember(left, right, parentSpec, viewportWidth) {
            FilterViewport(left, right, parentSpec, viewportWidth)
        }
        val row = Modifier.align(Alignment.CenterStart)
            .onSizeChanged { showButtons = it.width >= minimumWidth }
        CompositionLocalProvider(LocalBringIntoViewSpec provides viewport) {
            content(if (left == 0f && right == 0f) row else row.clip(viewport))
        }

        val scope = rememberCoroutineScope()
        AnimatedVisibility(
            visible = isPreviousVisible,
            enter = fadeIn(animationSpec = tween(durationMillis = FluentDuration.ShortDuration)),
            exit = fadeOut(animationSpec = tween(durationMillis = FluentDuration.ShortDuration)),
            modifier = Modifier.padding(start = 2.dp).align(Alignment.CenterStart)
        ) {
            SubtleButton(
                onClick = { scope.launch { state.animateScrollBy(-viewportWidth() / 3f) } },
                content = {
                    FontIconSolid8(
                        type = if (rtl) FontIconPrimitive.CaretRight else FontIconPrimitive.CaretLeft,
                        contentDescription = null
                    )
                },
                iconOnly = true
            )
        }

        AnimatedVisibility(
            visible = isNextVisible,
            enter = fadeIn(animationSpec = tween(durationMillis = FluentDuration.ShortDuration)),
            exit = fadeOut(animationSpec = tween(durationMillis = FluentDuration.ShortDuration)),
            modifier = Modifier.padding(end = 2.dp).align(Alignment.CenterEnd)
        ) {
            SubtleButton(
                onClick = { scope.launch { state.animateScrollBy(viewportWidth() / 3f) } },
                content = {
                    FontIconSolid8(
                        type = if (rtl) FontIconPrimitive.CaretLeft else FontIconPrimitive.CaretRight,
                        contentDescription = null
                    )
                },
                iconOnly = true
            )
        }
    }
}

private val ArrowInset = 44.dp

// Use the same physical viewport for clipping and focus relocation in both scroll containers.
@OptIn(ExperimentalFoundationApi::class)
private class FilterViewport(
    private val left: Float,
    private val right: Float,
    private val parent: BringIntoViewSpec,
    private val viewportWidth: () -> Int
) : Shape, BringIntoViewSpec {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rectangle(Rect(left, 0f, (size.width - right).coerceAtLeast(left), size.height))

    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val visibleWidth = containerSize - left - right
        if (containerSize != viewportWidth().toFloat() || visibleWidth <= 0f) {
            return parent.calculateScrollDistance(offset, size, containerSize)
        }
        return parent.calculateScrollDistance(offset - left, size, visibleWidth)
    }
}
