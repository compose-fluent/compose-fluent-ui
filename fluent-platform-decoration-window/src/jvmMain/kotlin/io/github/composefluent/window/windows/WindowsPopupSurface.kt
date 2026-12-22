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
import kotlin.math.ceil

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
