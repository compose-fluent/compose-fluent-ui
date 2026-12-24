package io.github.composefluent.background

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.concurrent.Volatile
import kotlin.math.ceil

// Only share immutable, fully rendered tiles. Concurrent cache misses may evict
// one another but cannot mutate an image being drawn. Bound retained RGBA tiles to 2 MiB.
private const val MaxCachedPixels = 512 * 1024
@Volatile private var patches = emptyList<ShadowPatch>()

internal fun shadowPatch(
    outline: Outline, size: Size, inset: Float, height: Float, color: Color
): ShadowPatch? {
    val bounds = outline.bounds
    if (bounds.left != 0f || bounds.top != 0f ||
        bounds.width != size.width - 2 * inset || bounds.height != size.height - 2 * inset
    ) return null
    val radius = when (outline) {
        is Outline.Rectangle -> 0f
        is Outline.Rounded -> with(outline.roundRect) {
            if (topLeftCornerRadius != topRightCornerRadius ||
                topLeftCornerRadius != bottomLeftCornerRadius ||
                topLeftCornerRadius != bottomRightCornerRadius ||
                topLeftCornerRadius.x != topLeftCornerRadius.y
            ) return null
            topLeftCornerRadius.x
        }
        else -> return null
    }
    // Leave the entire blur kernel between each corner and the stretchable strip.
    val spread = ceil(height + 3f).toInt()
    val cut = ceil(radius + inset).toInt() + spread
    val margin = spread + ceil(height * 0.25f).toInt()
    if (size.minDimension <= 2 * cut || cut + margin > 191) return null
    patches.firstOrNull {
        it.height == height && it.radius == radius && it.inset == inset && it.color == color
    }?.let { return it }
    val patch = ShadowPatch(height, radius, inset, color, cut, margin)
    val previous = patches
    patches = buildList {
        add(patch)
        var pixels = patch.pixelCount
        for (entry in previous) {
            if (this.size == 8 || pixels + entry.pixelCount > MaxCachedPixels) break
            add(entry)
            pixels += entry.pixelCount
        }
    }
    return patch
}

internal class ShadowPatch(
    val height: Float, val radius: Float, val inset: Float, val color: Color,
    private val cut: Int, private val margin: Int
) {
    private val edge = cut + margin
    private val side = edge * 2 + 1
    val pixelCount = side * side
    private val image = ImageBitmap(side, side)

    init {
        val start = margin + inset
        val end = side - start
        val rect = Rect(start, start, end, end)
        val path = Path().apply {
            if (radius == 0f) addRect(rect) else addRoundRect(RoundRect(rect, CornerRadius(radius)))
        }
        val canvas = Canvas(image)
        canvas.clipPath(path, ClipOp.Difference)
        canvas.translate(0f, height * 0.25f)
        canvas.drawPath(path, shadowPaint(color, height * 0.5f))
        image.prepareToDraw()
    }

    fun draw(scope: DrawScope) = with(scope) {
        val right = size.width.toInt() - cut
        val bottom = size.height.toInt() - cut
        for (y in 0..2) for (x in 0..2) {
            if (x == 1 && y == 1) continue
            drawImage(
                image,
                srcOffset = IntOffset(position(x, 0, edge, edge + 1), position(y, 0, edge, edge + 1)),
                srcSize = IntSize(if (x == 1) 1 else edge, if (y == 1) 1 else edge),
                dstOffset = IntOffset(position(x, -margin, cut, right), position(y, -margin, cut, bottom)),
                dstSize = IntSize(if (x == 1) right - cut else edge, if (y == 1) bottom - cut else edge),
                filterQuality = FilterQuality.None
            )
        }
    }

    private fun position(index: Int, first: Int, middle: Int, last: Int) =
        if (index == 0) first else if (index == 1) middle else last
}
