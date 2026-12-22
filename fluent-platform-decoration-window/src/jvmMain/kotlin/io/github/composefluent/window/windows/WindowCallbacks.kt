package io.github.composefluent.window.windows

import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import io.github.composefluent.window.CaptionHitTest
import java.awt.EventQueue

internal class WindowCallbacks(
    private val owner: LayoutHitTestOwner,
    private val onColorsChanged: () -> Unit
) {
    var maximizeInteraction by mutableIntStateOf(0)
        private set

    fun maximizeState(state: Int) {
        maximizeInteraction = state
    }

    var menu by mutableStateOf<WindowMenuRequest?>(null)

    fun windowMenu(screen: IntArray, keyboard: Boolean, labels: Array<String>, enabled: Int): Boolean {
        if (labels.size != WindowCommand.entries.size || caption.isEmpty) return false
        val position = IntOffset(screen[0], screen[1] + if (keyboard) caption.bottom.toInt() else 0)
        menu = WindowMenuRequest(position, IntRect(screen[2], screen[3], screen[4], screen[5]), keyboard, labels, enabled)
        return true
    }

    fun menuPointer(x: Int, y: Int, action: Int) {
        val request = menu ?: return
        EventQueue.invokeLater { if (menu === request) request.state?.pointer(x, y, action) }
    }

    @JvmField @Volatile var rtl = false
    @Volatile var caption = Rect.Zero
    @Volatile var maximize = Rect.Zero
    @Volatile var controls = Rect.Zero
    @Volatile var captionHitTest: (Offset) -> CaptionHitTest = { CaptionHitTest.Auto }
    val regions = CaptionRegions()

    // Called by the AWT native window procedure. Never wait for the EDT here.
    fun colorsChanged() = onColorsChanged()

    fun hitTest(x: Int, y: Int): Int {
        val point = Offset(x.toFloat(), y.toFloat())
        if (menu != null) return HTCLIENT
        if (point !in caption) return HTCLIENT
        if (point in maximize) return HTMAXBUTTON
        if (point in controls) return HTCLIENT
        return when (regions.at(point) ?: captionHitTest(point)) {
            CaptionHitTest.Drag -> HTCAPTION
            CaptionHitTest.Client -> HTCLIENT
            CaptionHitTest.Auto -> if (owner.hitTest(point.x, point.y)) HTCLIENT else HTCAPTION
        }
    }

    private companion object {
        const val HTCLIENT = 1
        const val HTCAPTION = 2
        const val HTMAXBUTTON = 9
    }
}
