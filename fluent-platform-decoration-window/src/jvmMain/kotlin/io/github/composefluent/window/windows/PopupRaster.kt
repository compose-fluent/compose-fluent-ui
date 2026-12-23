package io.github.composefluent.window.windows

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import io.github.composefluent.window.NativeWindow
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Pixmap
import org.jetbrains.skia.Surface
import java.lang.ref.Reference

/** One CPU surface per animation. Both Composition and GDI accept Skia's premultiplied BGRA. */
internal class PopupRaster(
    private val width: Int, private val height: Int,
    private val density: Density, private val direction: LayoutDirection
) : AutoCloseable {
    private val surface = Surface.makeRaster(ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.PREMUL))
    private val canvas = surface.canvas.asComposeCanvas()
    private val scope = CanvasDrawScope()
    private val pixels = Pixmap()

    fun draw(
        w: Int = width, h: Int = height, top: Int = 0, bottom: Int = h,
        content: DrawScope.() -> Unit
    ) {
        require(w in 1..width && h in 1..height && top in 0 until bottom && bottom <= h)
        scope.draw(density, direction, canvas, Size(w.toFloat(), h.toFloat())) {
            clipRect(0f, top.toFloat(), w.toFloat(), bottom.toFloat()) {
                drawRect(Color.Transparent, blendMode = BlendMode.Clear)
                content()
            }
        }
    }

    fun snapshot() = surface.makeImageSnapshot()

    fun present(handle: Long, id: Long, x: Int, y: Int, w: Int, h: Int, menu: Boolean, top: Int, bottom: Int): Int {
        require(w in 1..width && h in 1..height && top in 0 until bottom && bottom <= h)
        // A snapshot may have triggered copy-on-write. Borrow only for this synchronous blit.
        check(surface.peekPixels(pixels))
        try {
            return NativeWindow.drawPopup(handle, id, x, y, w, h, pixels.addr, pixels.rowBytes, menu, top, bottom)
        } finally {
            Reference.reachabilityFence(surface)
        }
    }

    override fun close() {
        pixels.close()
        surface.close()
    }
}
