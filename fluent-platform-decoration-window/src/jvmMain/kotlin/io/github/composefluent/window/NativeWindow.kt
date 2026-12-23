package io.github.composefluent.window

import io.github.composefluent.platform.NativeLibraryLoader
import io.github.composefluent.window.windows.WindowCallbacks

internal object NativeWindow {
    val loaded = NativeLibraryLoader.load("window", javaClass)

    // Windows
    external fun install(handle: Long, callbacks: WindowCallbacks): Boolean
    external fun setBackdrop(handle: Long, type: Int, darkMode: Boolean): Boolean
    external fun setFullScreen(handle: Long, enabled: Boolean, manageBounds: Boolean)
    external fun uninstall(handle: Long)
    external fun frameAccent(): Int
    external fun windowCommand(handle: Long, index: Int)
    external fun captionString(id: Int): String?
    external fun xamlCaptionString(id: Int): String?
    external fun tooltipSettings(): IntArray
    external fun tooltipScreenInfo(handle: Long): IntArray?
    external fun popupScreenInfo(handle: Long, x: Int, y: Int): IntArray?
    // 0 = opaque fallback, 1 = acrylic fallback, 2 = Composition.
    external fun preparePopup(handle: Long, id: Long, darkMode: Boolean, menu: Boolean): Int
    // -1 = done, otherwise repaint the entire frame in the returned fallback mode.
    // Application tooltips pass their canvas-relative top center. Other popups pass a screen origin.
    external fun drawPopup(handle: Long, id: Long, x: Int, y: Int, width: Int, height: Int,
                           pixels: Long, stride: Int, menu: Boolean, top: Int, bottom: Int): Int
    external fun closePopup(handle: Long, id: Long)
    external fun popupOpacity(handle: Long, id: Long, alpha: Int)
    external fun needsTopBorder(handle: Long): Boolean
    external fun setCanvasInset(handle: Long, canvas: Long, enabled: Boolean): Int
    external fun clearFrameRow(handle: Long)
    external fun hideCaptionFill(handle: Long)

    // macOS
    external fun observeMacColors(listener: Runnable)
    external fun setMacBackdrop(handle: Long, material: Int, dark: Boolean): Boolean
    external fun macButtonsOnRight(): Boolean
}
