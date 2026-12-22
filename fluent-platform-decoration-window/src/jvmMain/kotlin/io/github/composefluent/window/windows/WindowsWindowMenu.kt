package io.github.composefluent.window.windows

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.nativeCanvas
import org.jetbrains.skia.Image
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import io.github.composefluent.window.NativeWindow
import io.github.composefluent.window.WindowMenuItem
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
) {
    var state: WindowMenuState? = null
}

internal class WindowMenuLayout(
    private val items: List<WindowMenuItem>, private val row: Int, private val pad: Int, line: Int, maxHeight: Int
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

    fun at(y: Int): WindowMenuItem? {
        val index = tops.indexOfLast { it <= y }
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

internal class WindowMenuState(val items: List<WindowMenuItem>, keyboard: Boolean) {
    var layout: WindowMenuLayout? = null
    var selected by mutableStateOf(if (keyboard) next(null, 1) else null)
    var pressed by mutableStateOf<WindowMenuItem?>(null)
    var closing by mutableStateOf(false)
    var command: WindowMenuItem? = null
    var hitTest: (Int, Int) -> WindowMenuItem? = { _, _ -> null }
    private var revealing = false
    private var topOffset = 0
    private var pendingHover: IntOffset? = null

    fun updateReveal(inProgress: Boolean, offsetFromFinalTop: Int) {
        revealing = inProgress
        topOffset = offsetFromFinalTop
        if (!revealing) pendingHover?.let { pointer(it.x, it.y, 0) }
    }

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

    fun pointer(x: Int, y: Int, action: Int) {
        if (closing) return
        // Resizing the popup generates mouse moves even under a stationary cursor.
        // Defer only hover, keeping the cursor relative to the fully opened menu.
        if (action == 0 && revealing) {
            pendingHover = IntOffset(x, y + topOffset)
            return
        }
        pendingHover = null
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
        pendingHover = null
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
    request: WindowMenuRequest,
    menu: WindowMenuState,
    handle: Long,
    font: FontFamily?,
    dark: Boolean,
    legacyFrame: Boolean,
    motion: Boolean,
    onDismiss: () -> Unit,
    onCommand: (WindowMenuItem) -> Unit
) {
    // Keep keyboard focus and light dismissal on the owner. The native popup
    // displays the Compose pixels and receives mouse input outside the frame.
    Popup(properties = PopupProperties(focusable = true), onDismissRequest = { menu.dismiss() },
        onPreviewKeyEvent = menu::key) { Spacer(Modifier.size(0.dp)) }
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
                alpha.animateTo(0f, tween(83, easing = LinearEasing)) {
                    NativeWindow.popupOpacity(handle, (255 * value).roundToInt(), menu = true)
                }
            }
            menu.command?.let(currentCommand) ?: currentDismiss()
        } else if (motion) {
            reveal.animateTo(1f, tween(250, easing = CubicBezierEasing(0f, 0f, 0f, 1f)))
        }
    }
    LaunchedEffect(handle, menu, dark, density, direction, font, measurer, legacyFrame) {
        val acrylic = NativeWindow.preparePopup(handle, dark, menu = true)
        NativeWindow.popupOpacity(handle, 255, menu = true)
        val ink = if (dark) Color.White else Color(0xe4000000)
        val disabled = if (dark) Color(0x5dffffff) else Color(0x5c000000)
        val entries = menu.items
        val maxWidth = request.workArea.width.coerceAtLeast(1)
        val iconAndCheck = entries.any { it.checked != null && it.icon != null }
        val labelX = with(density) { (if (iconAndCheck) 64.dp else 44.dp).roundToPx() }
        val trailing = with(density) { 16.dp.roundToPx() }
        val gap = with(density) { 12.dp.roundToPx() }
        val shortcuts = entries.map { item ->
            item.shortcut?.let {
                measurer.measure(it, TextStyle(
                    color = if (item.enabled) ink.copy(alpha = .66f) else disabled, fontSize = 12.sp,
                    fontWeight = if (item.command == WindowCommand.Close) FontWeight.Bold else FontWeight.Normal
                ), maxLines = 1, overflow = TextOverflow.Ellipsis, constraints = Constraints(maxWidth = maxWidth / 3))
            }
        }
        val labels = entries.mapIndexed { index, item ->
            val limit = maxWidth - labelX - trailing - (shortcuts[index]?.let { it.size.width + gap } ?: 0)
            measurer.measure(item.text, TextStyle(
                color = if (item.enabled) ink else disabled, fontSize = 14.sp,
                fontWeight = if (item.command == WindowCommand.Close) FontWeight.Bold else FontWeight.Normal
            ), maxLines = 1, overflow = TextOverflow.Ellipsis, constraints = Constraints(maxWidth = limit.coerceAtLeast(1)))
        }
        val icons = entries.map { item ->
            item.command?.icon?.let {
                measurer.measure(it.glyph.toString(), TextStyle(
                    color = if (item.enabled) ink else disabled, fontSize = 10.sp, fontFamily = font))
            }
        }
        val contentWidth = labels.indices.maxOf { i ->
            labels[i].size.width + (shortcuts[i]?.let { gap + it.size.width } ?: 0)
        }
        val width = maxOf(with(density) { 202.dp.roundToPx() }, labelX + contentWidth + trailing).coerceAtMost(maxWidth)
        val row = with(density) { maxOf(32.dp.roundToPx(), labels.maxOf { it.size.height } + 8.dp.roundToPx()) }
        val pad = with(density) { 3.dp.roundToPx() }
        val line = with(density) { 1.dp.roundToPx().coerceAtLeast(1) }
        val layout = WindowMenuLayout(entries, row, pad, line, request.workArea.height)
        val position = WindowMenuPosition(request.position, request.workArea, IntSize(width, layout.height), direction)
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
                            entries.forEachIndexed { index, item ->
                                val top = layout.tops[index] - scroll
                                if (top + row <= 0 || top - line >= layout.height) return@forEachIndexed
                                if (item.separatorBefore) {
                                    drawRect(if (dark) Color(0x15ffffff) else Color(0x0f000000),
                                        Offset(0f, (top - line).toFloat()), Size(size.width, line.toFloat()))
                                }
                                val center = top + row / 2
                                val iconX = position.fromStart(if (iconAndCheck) 40.dp.toPx() else 20.dp.toPx())
                                icons[index]?.let { drawText(it, topLeft = Offset(iconX - it.size.width / 2f,
                                    center - it.size.height / 2f)) }
                                item.icon?.let { painter ->
                                    val side = 16.dp.toPx()
                                    translate(iconX - side / 2f, center - side / 2f) {
                                        with(painter) { draw(Size(side, side), alpha = if (item.enabled) 1f else .36f) }
                                    }
                                }
                                if (item.checked == true) {
                                    val color = if (item.enabled) ink else disabled
                                    val checkX = position.fromStart(20.dp.toPx())
                                    val turn = Offset(checkX - 2.dp.toPx(), center + 4.dp.toPx())
                                    drawLine(color, Offset(checkX - 6.dp.toPx(), center.toFloat()), turn, 1.5.dp.toPx(), StrokeCap.Round)
                                    drawLine(color, turn, Offset(checkX + 6.dp.toPx(), center - 4.dp.toPx()), 1.5.dp.toPx(), StrokeCap.Round)
                                }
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
                        raster.draw(width, visible, top, bottom) {
                            drawWindowsPopupSurface(dark, if (legacyFrame) 0.dp else 8.dp) {
                                if (!acrylic) drawRect(if (dark) Color(0xff2c2c2c) else Color(0xfffcfcfc))
                                if (index >= 0) {
                                    val y = shift + layout.tops[index] - scroll
                                    val fill = if (dark) Color(0x0fffffff) else Color(0x09000000)
                                    drawRoundRect(if (pressed == selected) fill.copy(alpha = fill.alpha * .65f) else fill,
                                        Offset(5.dp.toPx(), y + 2.dp.toPx()), Size(size.width - 10.dp.toPx(), row - 4.dp.toPx()),
                                        CornerRadius(4.dp.toPx()))
                                }
                                drawContext.canvas.nativeCanvas.drawImage(checkNotNull(content), 0f, shift.toFloat())
                            }
                        }
                        raster.present(handle, position.x, position.top(visible), width, visible, true, top, bottom)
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
