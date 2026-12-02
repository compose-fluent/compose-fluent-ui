package io.github.composefluent.background

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.AbsoluteCutCornerShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.translate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.composefluent.FluentTheme
import io.github.composefluent.LocalContentAlpha
import io.github.composefluent.LocalContentColor
import io.github.composefluent.ProvideTextStyle
import kotlin.math.ceil
import kotlin.math.sqrt

/**
 * Defines constants that specify how far an element's background extends in relation to the element's border.
 */
enum class BackgroundSizing {
    /**
     * The element's background extends to the inner edge of the border, but does not extend under the border.
     */
    InnerBorderEdge,

    /**
     * The element's background extends under the border to its outer edge, and is visible if the border is transparent.
     */
    OuterBorderEdge
}

@Deprecated(
    message = "Use backgroundSizing",
    replaceWith = ReplaceWith(
        expression = "Layer(modifier=modifier,shape=shape,color=color,contentColor=contentColor,border=border,backgroundSizing=if (outsideBorder) BackgroundSizing.InnerBorderEdge else BackgroundSizing.OuterBorderEdge,elevation=elevation,content=content)",
        imports = arrayOf("io.github.composefluent.background.BackgroundSizing")
    )
)
@Composable
fun Layer(
    modifier: Modifier = Modifier,
    shape: Shape = FluentTheme.shapes.control,
    color: Color = FluentTheme.colors.background.layer.default,
    contentColor: Color = FluentTheme.colors.text.text.primary,
    border: BorderStroke? = BorderStroke(1.dp, FluentTheme.colors.stroke.card.default),
    outsideBorder: Boolean,
    elevation: Dp = 0.dp,
    content: @Composable () -> Unit
) {
    Layer(
        modifier = modifier,
        shape = shape,
        color = color,
        contentColor = contentColor,
        border = border,
        elevation = elevation,
        backgroundSizing = if (outsideBorder) {
            BackgroundSizing.InnerBorderEdge
        } else {
            BackgroundSizing.OuterBorderEdge
        },
        content = content
    )
}

/**
 * A composable that provides a layered background with customizable shape, color, border, and elevation.
 *
 * @param modifier The [Modifier] to be applied to the layer.
 * @param shape The [Shape] of the layer's background. Defaults to [FluentTheme.shapes.control].
 * @param color The background [Color] of the layer. Defaults to [FluentTheme.colors.background.layer.default].
 * @param contentColor The preferred [Color] for content inside this layer. Defaults to [FluentTheme.colors.text.text.primary].
 * @param border The [BorderStroke] to draw around the layer. If null, no border will be drawn. Defaults to a 1.dp border with [FluentTheme.colors.stroke.card.default].
 * @param backgroundSizing Specifies how the background extends in relation to the border. See [BackgroundSizing] for options. Defaults to [BackgroundSizing.OuterBorderEdge].
 * @param elevation The elevation of the layer, which affects the shadow. Defaults to 0.dp.
 * @param content The composable content to be placed inside the layer.
 */
@Composable
fun Layer(
    modifier: Modifier = Modifier,
    shape: Shape = FluentTheme.shapes.control,
    color: Color = FluentTheme.colors.background.layer.default,
    contentColor: Color = FluentTheme.colors.text.text.primary,
    border: BorderStroke? = BorderStroke(1.dp, FluentTheme.colors.stroke.card.default),
    backgroundSizing: BackgroundSizing = BackgroundSizing.OuterBorderEdge,
    elevation: Dp = 0.dp,
    content: @Composable () -> Unit
) {
    Layer(
        modifier = modifier,
        shape = shape,
        color = color,
        contentColor = contentColor,
        border = border,
        backgroundSizing = backgroundSizing,
        elevation = elevation,
        clipContent = false,
        content = content
    )
}

/**
 * A composable that provides a background layer with customizable shape, color, border, and elevation.
 *
 * @param modifier The [Modifier] to be applied to the layer.
 * @param shape The [Shape] of the layer's background. Defaults to `FluentTheme.shapes.control`.
 * @param color The background [Color] of the layer. Defaults to `FluentTheme.colors.background.layer.default`.
 * @param contentColor The default color for the content inside the layer. Defaults to `FluentTheme.colors.text.text.primary`.
 * @param border An optional [BorderStroke] to be drawn around the layer's background. Defaults to a 1.dp solid border using `FluentTheme.colors.stroke.card.default`.
 * @param backgroundSizing Determines how the background extends in relation to the border. Defaults to [BackgroundSizing.OuterBorderEdge].
 * @param clipContent If `true`, the content will be clipped to the layer's shape. Defaults to `false`.
 * @param elevation The elevation of the layer, used for shadow effects. Defaults to `0.dp`.
 * @param content The content to be displayed within the layer.
 */
@Composable
fun Layer(
    modifier: Modifier = Modifier,
    shape: Shape = FluentTheme.shapes.control,
    color: Color = FluentTheme.colors.background.layer.default,
    contentColor: Color = FluentTheme.colors.text.text.primary,
    border: BorderStroke? = BorderStroke(1.dp, FluentTheme.colors.stroke.card.default),
    backgroundSizing: BackgroundSizing = BackgroundSizing.OuterBorderEdge,
    clipContent: Boolean = false,
    elevation: Dp = 0.dp,
    content: @Composable () -> Unit
) {
    ProvideTextStyle(FluentTheme.typography.body.copy(color = contentColor)) {
        CompositionLocalProvider(
            LocalContentColor provides contentColor,
            LocalContentAlpha provides contentColor.alpha
        ) {
            Box(
                modifier = modifier.layer(
                    elevation,
                    shape,
                    border,
                    backgroundSizing,
                    color,
                    clipContent
                ),
                propagateMinConstraints = true
            ) {
                content()
            }
        }
    }
}

@Composable
private fun Modifier.layer(
    elevation: Dp,
    shape: Shape,
    border: BorderStroke?,
    backgroundSizing: BackgroundSizing,
    color: Color,
    clipContent: Boolean
) = then(
    Modifier
        .elevation(elevation = elevation, shape = shape)
        .then(
            if (border != null) {
                val backgroundShape =
                    if (backgroundSizing == BackgroundSizing.InnerBorderEdge && shape is CornerBasedShape) {
                        InnerBorderShape(shape, border.width)
                    } else {
                        shape
                    }
                Modifier.border(border, shape)
                    .background(color, backgroundShape)
                    .then(if (clipContent) Modifier.clip(backgroundShape) else Modifier)
            } else {
                Modifier.background(color, shape)
            }
        )
        .clip(shape)
)

/** The part of a corner-based shape inside a Compose border. */
@Immutable
internal data class InnerBorderShape(
    private val outer: CornerBasedShape,
    private val borderWidth: Dp
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        // Foundation rounds positive strokes up to whole pixels, including at fractional densities.
        val inset = when (borderWidth) {
            Dp.Hairline -> 1f
            Dp.Unspecified -> 0f
            else -> with(density) { ceil(borderWidth.toPx()) }
        }
        if (inset <= 0f) return outer.createOutline(size, layoutDirection, density)
        if (2 * inset >= size.minDimension) return Outline.Rectangle(Rect.Zero)

        val cornerInset = if (outer is CutCornerShape || outer is AbsoluteCutCornerShape) {
            (inset / sqrt(2f)).toInt().toFloat()
        } else {
            inset
        }
        fun insetCorner(corner: CornerSize) =
            CornerSize((corner.toPx(size, density) - cornerInset).coerceAtLeast(0f))

        val inner = outer.copy(
            topStart = insetCorner(outer.topStart),
            topEnd = insetCorner(outer.topEnd),
            bottomEnd = insetCorner(outer.bottomEnd),
            bottomStart = insetCorner(outer.bottomStart)
        )
        val innerSize = Size(size.width - 2 * inset, size.height - 2 * inset)
        val offset = Offset(inset, inset)
        return when (val outline = inner.createOutline(innerSize, layoutDirection, density)) {
            is Outline.Rectangle -> Outline.Rectangle(outline.rect.translate(offset))
            is Outline.Rounded -> Outline.Rounded(outline.roundRect.translate(offset))
            is Outline.Generic -> Outline.Generic(Path().apply { addPath(outline.path, offset) })
        }
    }
}
