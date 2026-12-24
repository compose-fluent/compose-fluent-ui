package io.github.composefluent.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import io.github.composefluent.layout.overflow.OverflowActionScope

// Keep exact, shared intrinsic sizing for short menus. Above roughly one desktop
// viewport of standard rows, measure only the rows encountered while scrolling.
internal const val EagerPopupItemLimit = 32

@Composable
internal fun OverflowActionScope.LazyOverflowItems(
    padding: PaddingValues = PaddingValues(),
    footer: (@Composable () -> Unit)? = null
) {
    LazyPopupItems(
        count = overflowItemCount,
        key = ::overflowItemKey,
        contentType = ::overflowItemContentType,
        padding = padding,
        footer = footer
    ) { overflowItem(it) }
}

private enum class PopupSlot { Footer }

@Composable
internal fun LazyPopupItems(
    count: Int,
    key: ((Int) -> Any)?,
    contentType: (Int) -> Any?,
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(),
    arrangement: Arrangement.Vertical = Arrangement.Top,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable (Int) -> Unit
) {
    val state = rememberLazyListState()
    val density = LocalDensity.current
    var widest by remember(density) { mutableStateOf(0.dp) }
    // Grow to fit newly visible labels without shrinking when a wide label scrolls away.
    val row = Modifier.widthIn(min = widest).width(IntrinsicSize.Max).onSizeChanged {
        val width = with(density) { it.width.toDp() }
        if (width > widest) widest = width
    }
    LazyColumn(
        state = state,
        modifier = modifier.scrollbar(state),
        contentPadding = padding,
        verticalArrangement = arrangement
    ) {
        items(count, key, contentType) { index ->
            Column(row) { content(index) }
        }
        if (footer != null) {
            item(key = PopupSlot.Footer) { Column(row) { footer() } }
        }
    }
}
