package io.github.composefluent.window.windows

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.nativeCanvas
import org.jetbrains.skia.Image
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import io.github.composefluent.window.NativeWindow
import io.github.composefluent.window.PopupFadeOut
import io.github.composefluent.window.MenuReveal
import io.github.composefluent.window.WindowMenuItem
import io.github.composefluent.window.WindowsMenuStyle
import io.github.composefluent.window.drawWindowsMenuHighlight
import io.github.composefluent.window.drawWindowsMenuSymbols
import kotlin.math.roundToInt

// Keep this order in sync with windowCommands in windows.c.
internal enum class WindowCommand(val icon: Action?) {
    Restore(Action.Restore), Move(null), Size(null), Minimize(Action.Minimize),
    Maximize(Action.Maximize), Close(Action.Close)
}

internal class WindowMenuRequest(
    val position: IntOffset,
    val workArea: IntRect,
    val keyboard: Boolean,
    val labels: Array<String>,
    val enabledMask: Int
)

internal class WindowMenuLayout(
    private val items: List<WindowMenuItem>, private val row: Int, private val pad: Int, private val line: Int, maxHeight: Int
) {
    val tops = IntArray(items.size)
    private val fullHeight: Int
    val height: Int
    var scroll by mutableIntStateOf(0)
        private set

    init {
        var y = pad
        items.forEachIndexed { index, item ->
            if (item.separatorBefore) y += line
            tops[index] = y
            y += row
        }
        fullHeight = y + pad
        height = minOf(fullHeight, maxHeight.coerceAtLeast(1))
    }

    private fun lastTopAtOrBefore(y: Int): Int {
        val found = tops.binarySearch(y)
        return if (found >= 0) found else -found - 2
    }

    // A separator immediately above a row can be visible even if the row is not.
    fun visibleIndices(offset: Int): IntRange {
        val first = lastTopAtOrBefore(offset - row) + 1
        val last = lastTopAtOrBefore(offset + height + line - 1)
        return first..last
    }

    fun at(y: Int): WindowMenuItem? {
        val index = lastTopAtOrBefore(y)
        return if (index >= 0 && y < tops[index] + row) items[index] else null
    }

    fun wheel(direction: Int) {
        scroll = (scroll + direction * row).coerceIn(0, fullHeight - height)
    }

    fun reveal(item: WindowMenuItem) {
        val top = tops[items.indexOf(item)]
        scroll = maxOf(top + row + pad - height, minOf(scroll, top - pad)).coerceIn(0, fullHeight - height)
    }
}

internal abstract class RevealingMenuInput : WindowPopupInput {
    private var revealing = false
    private var topOffset = 0
    private var pendingHover: IntOffset? = null

    fun updateReveal(inProgress: Boolean, offsetFromFinalTop: Int) {
        revealing = inProgress
        topOffset = offsetFromFinalTop
        if (!revealing) pendingHover?.let { pointer(it.x, it.y, 0) }
    }

    fun cancelHover() { pendingHover = null }

    final override fun pointer(x: Int, y: Int, action: Int) {
        // Resizing under a stationary cursor generates mouse moves. Defer only
        // hover, keeping the cursor relative to the fully opened menu.
        if (action == 0 && revealing) {
            pendingHover = IntOffset(x, y + topOffset)
            return
        }
        cancelHover()
        dispatch(x, y, action)
    }

    protected abstract fun dispatch(x: Int, y: Int, action: Int)
}

internal class WindowMenuState(val items: List<WindowMenuItem>, keyboard: Boolean) : RevealingMenuInput() {
    var layout: WindowMenuLayout? = null
    var selected by mutableStateOf(if (keyboard) next(null, 1) else null)
    var pressed by mutableStateOf<WindowMenuItem?>(null)
    var closing by mutableStateOf(false)
    var command: WindowMenuItem? = null
    var hitTest: (Int, Int) -> WindowMenuItem? = { _, _ -> null }

    fun mnemonic(key: Char) = items.firstOrNull {
        it.enabled && it.mnemonic?.uppercaseChar() == key.uppercaseChar()
    }

    fun next(current: WindowMenuItem?, step: Int): WindowMenuItem? {
        val start = current?.let(items::indexOf) ?: if (step > 0) -1 else 0
        for (i in 1..items.size) {
            val candidate = items[(start + step * i + items.size) % items.size]
            if (candidate.enabled) return candidate
        }
        return null
    }

    override fun dispatch(x: Int, y: Int, action: Int) {
        if (closing) return
        if (action == 4 || action == 5) {
            layout?.wheel(if (action == 4) -1 else 1)
            selected = null
            return
        }
        val item = if (action == 3) null else hitTest(x, y)?.takeIf { it.enabled }
        selected = item
        when (action) {
            1 -> pressed = item
            2 -> {
                if (item != null && pressed == item) dismiss(item)
                pressed = null
            }
            3 -> pressed = null
        }
    }

    fun dismiss(item: WindowMenuItem? = null) {
        if (closing || item?.enabled == false) return
        command = item
        closing = true
    }

    fun key(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown || closing) return true
        cancelHover()
        when (event.key) {
            Key.Escape -> dismiss()
            Key.F4 -> if (event.isAltPressed) items.firstOrNull { it.command == WindowCommand.Close }?.let(::dismiss)
            Key.DirectionDown -> selected = next(selected, 1)
            Key.DirectionUp -> selected = next(selected, -1)
            Key.MoveHome -> selected = next(null, 1)
            Key.MoveEnd -> selected = next(null, -1)
            Key.Enter, Key.NumPadEnter, Key.Spacebar -> selected?.let(::dismiss)
            else -> mnemonic(event.key.nativeKeyCode.toChar())?.let(::dismiss)
        }
        selected?.let { layout?.reveal(it) }
        return true
    }
}

internal class WindowMenuPosition(
    point: IntOffset, work: IntRect, val size: IntSize, val direction: LayoutDirection = LayoutDirection.Ltr
) {
    val above = point.y + size.height > work.bottom && point.y - work.top > work.bottom - point.y
    private val opensLeft = if (direction == LayoutDirection.Rtl) point.x - size.width >= work.left
        else point.x + size.width > work.right
    val x = (if (opensLeft) point.x - size.width else point.x)
        .coerceIn(work.left, maxOf(work.left, work.right - size.width))
    val y = (if (above) point.y - size.height else point.y)
        .coerceIn(work.top, maxOf(work.top, work.bottom - size.height))

    fun top(visibleHeight: Int) = if (above) y + size.height - visibleHeight else y
    fun contentOffset(visibleHeight: Int) = if (above) 0 else visibleHeight - size.height

    fun fromStart(offset: Float, width: Int = 0): Float =
        if (direction == LayoutDirection.Rtl) size.width - offset - width else offset
}

@Composable
internal fun WindowsWindowMenu(
    anchor: IntOffset,
    workArea: IntRect,
    menu: WindowMenuState,
    handle: Long,
    id: Long,
    callbacks: WindowCallbacks,
    font: FontFamily?,
    dark: Boolean,
    legacyFrame: Boolean,
    onDismiss: () -> Unit,
    onCommand: (WindowMenuItem) -> Unit
) {
    val motion = callbacks.tooltipSettings()[3] != 0
    WindowsMenuInput(handle, id, callbacks, menu, { menu.dismiss() }, menu::key)
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val measurer = rememberTextMeasurer()
    val reveal = remember { Animatable(if (motion) .5f else 1f) }
    val currentCommand by rememberUpdatedState(onCommand)
    val currentDismiss by rememberUpdatedState(onDismiss)
    LaunchedEffect(menu.closing) {
        if (menu.closing) {
            if (motion) {
                val alpha = Animatable(1f)
                alpha.animateTo(0f, PopupFadeOut) {
                    NativeWindow.popupOpacity(handle, id, (255 * value).roundToInt())
                }
            }
            menu.command?.let(currentCommand) ?: currentDismiss()
        } else if (motion) {
            reveal.animateTo(1f, MenuReveal)
        }
    }
    LaunchedEffect(handle, id, menu, anchor, workArea, dark, density, direction, font, measurer, legacyFrame) {
        val popup = WindowsPopupSurface(handle, id, dark, legacyFrame, menu = true)
        NativeWindow.popupOpacity(handle, id, 255)
        val entries = menu.items
        val maxWidth = workArea.width.coerceAtLeast(1)
        val iconAndCheck = entries.any { it.checked != null && it.icon != null }
        val labelX = with(density) { WindowsMenuStyle.labelStart(iconAndCheck).roundToPx() }
        val trailing = with(density) { WindowsMenuStyle.trailing.roundToPx() }
        val gap = with(density) { WindowsMenuStyle.shortcutGap.roundToPx() }
        val shortcuts = entries.map { item ->
            item.shortcut?.let {
                measurer.measure(
                    it, WindowsMenuStyle.shortcutStyle(dark, item.enabled, item.command == WindowCommand.Close),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, constraints = Constraints(maxWidth = maxWidth / 3)
                )
            }
        }
        val labels = entries.mapIndexed { index, item ->
            val limit = maxWidth - labelX - trailing - (shortcuts[index]?.let { it.size.width + gap } ?: 0)
            measurer.measure(
                item.text, WindowsMenuStyle.labelStyle(dark, item.enabled, item.command == WindowCommand.Close),
                maxLines = 1, overflow = TextOverflow.Ellipsis, constraints = Constraints(maxWidth = limit.coerceAtLeast(1))
            )
        }
        val icons = entries.map { item ->
            item.command?.icon?.let {
                measurer.measure(it.glyph.toString(), TextStyle(
                    color = WindowsMenuStyle.ink(dark, item.enabled), fontSize = 10.sp, fontFamily = font))
            }
        }
        val contentWidth = labels.indices.maxOf { i ->
            labels[i].size.width + (shortcuts[i]?.let { gap + it.size.width } ?: 0)
        }
        val width = maxOf(with(density) { WindowsMenuStyle.minWidth.roundToPx() }, labelX + contentWidth + trailing)
            .coerceAtMost(maxWidth)
        val row = with(density) {
            maxOf(WindowsMenuStyle.minHeight.roundToPx(),
                labels.maxOf { it.size.height } + (WindowsMenuStyle.verticalPadding * 2).roundToPx())
        }
        val pad = with(density) { 3.dp.roundToPx() }
        val line = with(density) { WindowsMenuStyle.line.roundToPx().coerceAtLeast(1) }
        val layout = WindowMenuLayout(entries, row, pad, line, workArea.height)
        val position = WindowMenuPosition(anchor, workArea, IntSize(width, layout.height), direction)
        menu.layout = layout
        PopupRaster(width, layout.height, density, direction).use { raster ->
            var content: Image? = null
            var lastScroll = -1
            var lastHeight = 0
            var lastIndex = -1
            try {
                snapshotFlow { Triple(reveal.value, menu.selected, menu.pressed) to layout.scroll }.collect { (frame, scroll) ->
                    val (progress, _, pressed) = frame
                    val visible = (layout.height * progress).roundToInt().coerceAtLeast(1)
                    val shift = position.contentOffset(visible)
                    menu.hitTest = { x, y ->
                        if (x in 0 until width && y in 0 until visible) layout.at(y - shift + scroll) else null
                    }
                    menu.updateReveal(progress < 1f, position.top(visible) - position.y)
                    val selected = menu.selected
                    val index = if (selected == null) -1 else entries.indexOf(selected)
                    val refresh = scroll != lastScroll
                    if (refresh) {
                        // Cache just the viewport, even for an arbitrarily long custom menu.
                        content?.close()
                        content = null
                        raster.draw {
                            for (index in layout.visibleIndices(scroll)) {
                                val item = entries[index]
                                val top = layout.tops[index] - scroll
                                if (item.separatorBefore) {
                                    drawRect(WindowsMenuStyle.separator(dark),
                                        Offset(0f, (top - line).toFloat()), Size(size.width, line.toFloat()))
                                }
                                val center = top + row / 2
                                drawWindowsMenuSymbols(center.toFloat(), dark, item.enabled, iconAndCheck,
                                    item.icon, item.checked == true, icons[index])
                                val label = labels[index]
                                drawText(label, topLeft = Offset(position.fromStart(labelX.toFloat(), label.size.width),
                                    center - label.size.height / 2f))
                                shortcuts[index]?.let { drawText(it, topLeft = Offset(
                                    position.fromStart(size.width - trailing - it.size.width, it.size.width),
                                    center - it.size.height / 2f)) }
                            }
                        }
                        content = raster.snapshot()
                        lastScroll = scroll
                    }
                    fun paint(top: Int, bottom: Int) {
                        popup.present(raster, position.x, position.top(visible), width, visible, top, bottom) {
                            if (index >= 0) {
                                val y = shift + layout.tops[index] - scroll
                                drawWindowsMenuHighlight(dark, pressed == selected, y.toFloat(), row.toFloat())
                            }
                            drawContext.canvas.nativeCanvas.drawImage(checkNotNull(content), 0f, shift.toFloat())
                        }
                    }
                    fun paintRow(i: Int) {
                        if (i < 0) return
                        val y = shift + layout.tops[i] - scroll
                        if (y < visible && y + row > 0) paint(maxOf(0, y), minOf(visible, y + row))
                    }
                    if (refresh || visible != lastHeight) paint(0, visible) else {
                        if (lastIndex != index) paintRow(lastIndex)
                        paintRow(index)
                    }
                    lastHeight = visible
                    lastIndex = index
                }
            } finally {
                content?.close()
            }
        }
    }
}
