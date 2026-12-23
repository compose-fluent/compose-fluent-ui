package io.github.composefluent.window.windows

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.composefluent.window.NativeWindow
import kotlin.math.ceil

internal class WindowsPopupSurface(
    private val handle: Long, private val id: Long, private val dark: Boolean,
    legacyFrame: Boolean, private val menu: Boolean
) {
    private var mode = NativeWindow.preparePopup(handle, id, dark, menu)
    private val fallbackRadius = if (legacyFrame) 0.dp else if (menu) 8.dp else 4.dp

    fun present(
        raster: PopupRaster, x: Int, y: Int, width: Int, height: Int, top: Int = 0, bottom: Int = height,
        content: DrawScope.() -> Unit
    ) {
        fun paint(first: Int, end: Int): Int {
            raster.draw(width, height, first, end) {
                if (mode == Composition) content() else drawWindowsPopupSurface(dark, fallbackRadius) {
                    if (mode == Opaque) drawRect(if (dark) Color(0xff2c2c2c) else Color(0xfffcfcfc))
                    content()
                }
            }
            return raster.present(handle, id, x, y, width, height, menu, first, end)
        }
        val fallback = paint(top, bottom)
        if (fallback >= 0) {
            // The replacement HWND has no previous rows, even if only the selection changed.
            mode = fallback
            paint(0, height)
        }
    }

    private companion object {
        const val Opaque = 0
        const val Composition = 2
    }
}

// Match Flyout's InnerBorderEdge geometry without depending on :fluent.
// DWM supplies the acrylic behind the bitmap, so the rim must mask it completely.
internal fun DrawScope.drawWindowsPopupSurface(dark: Boolean, cornerRadius: Dp, content: DrawScope.() -> Unit) {
    val edge = ceil(1.dp.toPx())
    val radius = cornerRadius.toPx()
    val outline = if (dark) Color(0xff242424) else Color(0xffd6d6d6)
    if (size.minDimension <= 2 * edge) {
        // The reveal animation starts with a single scanline.
        drawRoundRect(outline, cornerRadius = CornerRadius(radius))
        return
    }
    if (radius == 0f) {
        clipRect(edge, edge, size.width - edge, size.height - edge, block = content)
        drawRect(outline, Offset(edge / 2, edge / 2), Size(size.width - edge, size.height - edge),
            style = Stroke(width = edge))
        return
    }
    val inner = Path().apply {
        addRoundRect(RoundRect(edge, edge, size.width - edge, size.height - edge, CornerRadius(radius - edge)))
    }
    clipPath(inner, block = content)
    drawRoundRect(
        color = outline,
        topLeft = Offset(edge / 2, edge / 2),
        size = Size(size.width - edge, size.height - edge),
        cornerRadius = CornerRadius(radius - edge / 2),
        style = Stroke(width = edge)
    )
}
