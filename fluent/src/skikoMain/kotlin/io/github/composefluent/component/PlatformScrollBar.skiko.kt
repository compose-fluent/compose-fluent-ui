package io.github.composefluent.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextFieldScrollState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import io.github.composefluent.animation.FluentDuration
import io.github.composefluent.animation.FluentEasing
import io.github.composefluent.scheme.collectVisualInteractions
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

actual typealias ScrollbarAdapter = androidx.compose.foundation.v2.ScrollbarAdapter

@Composable
internal fun rememberScrollbarHighlight(adapter: ScrollbarAdapter, active: Boolean): State<Boolean> =
    remember(adapter, active) {
        derivedStateOf { active && adapter.contentSize > adapter.viewportSize }
    }

@Composable
internal actual fun PlatformScrollBar(
    isVertical: Boolean,
    adapter: ScrollbarAdapter,
    modifier: Modifier,
    reverseLayout: Boolean,
    colors: ScrollbarColors
) {
    val interactionSource = remember {
        MutableInteractionSource()
    }
    val containerInteraction = remember {
        MutableInteractionSource()
    }
    val hovered by containerInteraction.collectIsHoveredAsState()
    var delayedHovered by remember(containerInteraction) {
        mutableStateOf(false)
    }
    LaunchedEffect(hovered) {
        if (delayedHovered != hovered) {
            delay(ScrollbarDefaults.hoverDurationMillis.toLong())
            delayedHovered = hovered
        }
    }
    val engaged = interactionSource.collectVisualInteractions().isPressedOrFocusedOrDragged
    val highlighted by rememberScrollbarHighlight(adapter, delayedHovered || engaged)

    val animationFraction = animateFloatAsState(
        targetValue = if (highlighted) {
            1f
        } else {
            0f
        },
        animationSpec = tween(FluentDuration.ShortDuration, easing = FluentEasing.FastInvokeEasing)
    )
    val thickness = lerp(
        ScrollbarDefaults.thickness,
        ScrollbarDefaults.thicknessHighlight,
        animationFraction.value
    )

    val style = ScrollbarStyle(
        thickness = thickness,
        unhoverColor = colors.contentColor,
        hoverColor = if (engaged) {
            colors.contentColorPressed
        } else {
            colors.contentColorHovered
        },
        hoverDurationMillis = FluentDuration.ShortDuration,
        shape = ScrollbarDefaults.shape,
        minimalHeight = ScrollbarDefaults.minimumThumbLength
    )

    val scrollScope = rememberCoroutineScope()
    val scrollbarScrollState = rememberScrollableState {
        scrollScope.launch {
            adapter.scrollTo(adapter.scrollOffset - it)
        }
        it
    }
    val trackColor = colors.backgroundColor.copy(animationFraction.value)
    if (isVertical) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.hoverable(containerInteraction)
                .width(ScrollbarDefaults.containerThickness)
                .background(
                    color = trackColor,
                    shape = CircleShape
                )
                .scrollable(
                    state = scrollbarScrollState,
                    orientation = Orientation.Vertical,
                    reverseDirection = reverseLayout
                )
        ) {
            Spacer(Modifier.height(2.dp))
            ScrollbarIndicatorSlot(
                adapter = adapter,
                isVertical = true,
                opacity = animationFraction,
                visible = highlighted,
                forward = true
            )
            // TODO: Use Acrylic as scrollbar's track 
            VerticalScrollbar(
                adapter = adapter,
                modifier = modifier.width(ScrollbarDefaults.thicknessHighlight)
                    .wrapContentWidth(Alignment.End)
                    .weight(1f),
                style = style,
                reverseLayout = reverseLayout,
                interactionSource = interactionSource
            )
            ScrollbarIndicatorSlot(
                adapter = adapter,
                isVertical = true,
                opacity = animationFraction,
                visible = highlighted
            )
            Spacer(Modifier.height(2.dp))
        }
    } else {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.hoverable(containerInteraction)
                .height(ScrollbarDefaults.containerThickness)
                .background(
                    color = trackColor,
                    shape = CircleShape
                )
                .scrollable(
                    state = scrollbarScrollState,
                    orientation = Orientation.Horizontal,
                    reverseDirection = reverseLayout
                )
        ) {
            Spacer(Modifier.width(2.dp))
            ScrollbarIndicatorSlot(
                adapter = adapter,
                isVertical = false,
                opacity = animationFraction,
                visible = highlighted,
                forward = true
            )
            HorizontalScrollbar(
                adapter = adapter,
                modifier = modifier.height(ScrollbarDefaults.thicknessHighlight)
                    .wrapContentHeight(Alignment.Bottom)
                    .weight(1f),
                style = style,
                reverseLayout = reverseLayout,
                interactionSource = interactionSource
            )
            ScrollbarIndicatorSlot(
                adapter = adapter,
                isVertical = false,
                opacity = animationFraction,
                visible = highlighted
            )
            Spacer(Modifier.width(2.dp))
        }
    }
}

@Composable
actual fun rememberScrollbarAdapter(
    state: ScrollState
): ScrollbarAdapter {
    return androidx.compose.foundation.rememberScrollbarAdapter(state)
}

//TODO move to CommonMain
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberScrollbarAdapter(
    state: TextFieldScrollState
): ScrollbarAdapter {
    return androidx.compose.foundation.rememberScrollbarAdapter(state)
}

@Composable
actual fun rememberScrollbarAdapter(
    state: LazyListState
): ScrollbarAdapter {
    return androidx.compose.foundation.rememberScrollbarAdapter(state)
}

@Composable
actual fun rememberScrollbarAdapter(
    state: LazyGridState
): ScrollbarAdapter {
    return androidx.compose.foundation.rememberScrollbarAdapter(state)
}
