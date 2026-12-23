package io.github.composefluent.window.windows

import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import io.github.composefluent.window.CaptionHitTest
import io.github.composefluent.window.NativeWindow
import java.awt.EventQueue
import java.util.concurrent.ConcurrentHashMap

internal fun interface WindowPopupInput {
    fun pointer(x: Int, y: Int, action: Int)
}

internal class WindowCallbacks(
    private val owner: LayoutHitTestOwner,
    private val onColorsChanged: () -> Unit
) {
    private var activeButton by mutableIntStateOf(0)
    private var interaction by mutableIntStateOf(0)
    var onCloseRequest: () -> Unit = {}
    var onExitFullScreenClick: () -> Unit = {}
    val overlay = FullScreenCaption()
    @Volatile var fullScreenHeight = 0f

    fun buttonState(hit: Int, state: Int) {
        activeButton = hit
        interaction = state
    }

    fun captionClick(hit: Int) {
        EventQueue.invokeLater {
            when (hit) {
                HTCLOSE -> onCloseRequest()
                HTOBJECT -> onExitFullScreenClick()
            }
        }
    }

    fun interactionFor(action: Action): Int = when (activeButton) {
        HTMINBUTTON -> if (action == Action.Minimize) interaction else 0
        HTMAXBUTTON -> if (action == Action.Maximize || action == Action.Restore) interaction else 0
        HTOBJECT -> if (action == Action.ExitFullScreen) interaction else 0
        HTCLOSE -> if (action == Action.Close) interaction else 0
        else -> 0
    }

    var menu by mutableStateOf<WindowMenuRequest?>(null)
    // The HWND thread queues input for the exact menu that received it. A disposed
    // or reopened menu must never consume a press from a previous instance.
    val menuTargets = ConcurrentHashMap<Long, WindowPopupInput>()

    fun windowMenu(screen: IntArray, keyboard: Boolean, labels: Array<String>, enabled: Int): Boolean {
        if (labels.size != WindowCommand.entries.size || caption.isEmpty) return false
        val position = IntOffset(screen[0], screen[1] + if (keyboard) caption.bottom.toInt() else 0)
        menu = WindowMenuRequest(position, IntRect(screen[2], screen[3], screen[4], screen[5]), keyboard, labels, enabled)
        return true
    }

    fun menuPointer(id: Long, x: Int, y: Int, action: Int) {
        val target = menuTargets[id] ?: return
        EventQueue.invokeLater { if (menuTargets[id] === target) target.pointer(x, y, action) }
    }

    @JvmField @Volatile var rtl = false
    // Only layout callbacks on the EDT publish geometry. The window thread
    // copies the rectangles on demand once per revision, never per mouse move.
    @JvmField @Volatile var hitRevision = 1
    @Volatile var caption = Rect.Zero
        set(value) { if (field != value) { field = value; hitRevision++ } }
    @Volatile var minimize = Rect.Zero
        set(value) { if (field != value) { field = value; hitRevision++ } }
    @Volatile var maximize = Rect.Zero
        set(value) { if (field != value) { field = value; hitRevision++ } }
    @Volatile var close = Rect.Zero
        set(value) { if (field != value) { field = value; hitRevision++ } }
    @Volatile var controls = Rect.Zero
        set(value) { if (field != value) { field = value; hitRevision++ } }
    @Volatile var captionHitTest: (Offset) -> CaptionHitTest = { CaptionHitTest.Auto }
    val regions = CaptionRegions()

    // Called by the AWT native window procedure. Never wait for the EDT here.
    @Volatile private var settings: IntArray? = null
    fun tooltipSettings(): IntArray = settings ?: NativeWindow.tooltipSettings().also { settings = it }

    fun colorsChanged() {
        settings = null
        onColorsChanged()
    }

    // Match the HitRect ordering in windows.c.
    fun hitGeometry(): FloatArray {
        val result = FloatArray(20)
        fun put(index: Int, rect: Rect) {
            result[index] = rect.left
            result[index + 1] = rect.top
            result[index + 2] = rect.right
            result[index + 3] = rect.bottom
        }
        put(0, caption)
        put(4, controls)
        put(8, minimize)
        put(12, maximize)
        put(16, close)
        return result
    }

    fun hitTest(x: Int, y: Int): Int {
        val point = Offset(x.toFloat(), y.toFloat())
        if (menu != null || menuTargets.isNotEmpty()) return HTCLIENT
        val height = fullScreenHeight
        if (height > 0) {
            overlay.move(point.y, height)
            if (!overlay.visible || point !in controls) return if (y == 0) HTBORDER else HTCLIENT
        } else if (point !in caption) return HTCLIENT
        if (point in minimize) return HTMINBUTTON
        // HTMAXBUTTON invites the shell's Snap flyout even without DefWindowProc.
        if (point in maximize) return if (height > 0) HTOBJECT else HTMAXBUTTON
        if (point in close) return HTCLOSE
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
        const val HTMINBUTTON = 8
        const val HTMAXBUTTON = 9
        const val HTBORDER = 18
        const val HTOBJECT = 19
        const val HTCLOSE = 20
    }
}
