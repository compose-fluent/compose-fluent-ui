package io.github.composefluent.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.composefluent.ExperimentalFluentApi

/**
 * A dropdown menu.
 *
 * A dropdown menu displays a list of actions. It is typically used in conjunction with a button
 * or other control that triggers its display.
 *
 * @param expanded Whether the menu is currently expanded and visible.
 * @param onDismissRequest Called when the user requests to dismiss the menu, such as by clicking
 * outside the menu's bounds.
 * @param modifier The modifier to be applied to the menu.
 * @param onPreviewKeyEvent Called when a key event is received by the menu, before it is dispatched
 * to the focusable content. Return true to consume the event.
 * @param onKeyEvent Called when a key event is received by the menu, after it is dispatched to
 * the focusable content. Return true to consume the event.
 * @param offset The offset of the menu relative to the element that triggered its display.
 * @param content The content of the menu, typically a [Column] of [DropdownMenuItem]s.
 */
@Composable
fun DropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    onPreviewKeyEvent: ((KeyEvent) -> Boolean) = { false },
    onKeyEvent: ((KeyEvent) -> Boolean) = { false },
    offset: DpOffset = DpOffset(0.dp, 0.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    DropdownSurface(expanded, onDismissRequest, onPreviewKeyEvent, onKeyEvent, offset) {
        Column(
            modifier = modifier.width(IntrinsicSize.Max).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            content = content
        )
    }
}

/** A dropdown that composes rows on demand and sizes itself to the widest row seen so far. */
@ExperimentalFluentApi
@Composable
fun LazyDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    itemCount: Int,
    modifier: Modifier = Modifier,
    onPreviewKeyEvent: (KeyEvent) -> Boolean = { false },
    onKeyEvent: (KeyEvent) -> Boolean = { false },
    offset: DpOffset = DpOffset(0.dp, 0.dp),
    key: ((Int) -> Any)? = null,
    contentType: (Int) -> Any? = { null },
    content: @Composable (index: Int) -> Unit
) {
    DropdownSurface(expanded, onDismissRequest, onPreviewKeyEvent, onKeyEvent, offset) {
        LazyPopupItems(
            itemCount, key, contentType, modifier,
            arrangement = Arrangement.spacedBy(4.dp),
            content = content
        )
    }
}

@Composable
private fun DropdownSurface(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    onPreviewKeyEvent: (KeyEvent) -> Boolean,
    onKeyEvent: (KeyEvent) -> Boolean,
    offset: DpOffset,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    BasicFlyout(
        visible = expanded,
        onDismissRequest = onDismissRequest,
        onKeyEvent = onKeyEvent,
        onPreviewKeyEvent = onPreviewKeyEvent,
        clippingEnabled = true,
        motion = FlyoutMotion.Menu,
        positionProvider = remember(density, offset) { DropdownMenuPositionProvider(density, offset) },
        contentPadding = PaddingValues(4.dp),
        content = content
    )
}

internal class DropdownMenuPositionProvider(
    private val density: Density,
    private val offset: DpOffset
) : FlyoutPositionProvider(density, FlyoutPlacement.Bottom) {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val xCenter = (anchorBounds.right + anchorBounds.left) / 2
        val x = xCenter - (popupContentSize.width / 2)
        val gap = with(density) { 4.dp.roundToPx() }

        val topSpace = anchorBounds.top
        val bottomSpace = windowSize.height - anchorBounds.bottom
        val needSpace = popupContentSize.height + gap

        val popupToTop = bottomSpace < needSpace && topSpace >= needSpace

        targetPlacement = if (popupToTop) FlyoutPlacement.Top else FlyoutPlacement.Bottom
        applyAnimation = true
        val y = if (popupToTop) {
            anchorBounds.top - needSpace
        } else {
            anchorBounds.bottom + gap
        }
        with(density) {
            return IntOffset(x + offset.x.roundToPx(), y + offset.y.roundToPx())
        }
    }
}

/**
 * A single item within a [DropdownMenu].
 *
 * @param onClick The callback to be invoked when this menu item is clicked.
 * @param content The content of this menu item. This is a composable lambda that
 *  will be rendered inside a [Row].
 */
@Composable
fun DropdownMenuItem(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    SubtleButton(modifier = Modifier.defaultMinSize(minWidth = 100.dp), onClick = onClick, iconOnly = true, content = {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp), content = content)
    })
}
