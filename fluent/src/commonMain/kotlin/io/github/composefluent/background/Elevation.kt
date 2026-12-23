package io.github.composefluent.background

import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LayerOutsets
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.composefluent.FluentTheme
import kotlin.math.ceil

/**
 * Applies an elevation effect to the composable.
 *
 * This function provides a way to add depth and visual hierarchy to UI elements.
 * It uses different approaches based on the elevation value.
 *
 * When the elevation is less than 1dp, no elevation is applied.
 * When the elevation is between 1dp and 3dp, a border with a color from the theme is applied.
 * - If the elevation is between 1dp and 2dp, a `SolidColor` is used for the border.
 * - If the elevation is between 2dp and 3dp, a provided [strokeShadow] brush is used for the border.
 * For elevation of 3dp or more, a more complex shadow effect using [platformElevation] is applied.
 *
 * @param elevation The desired elevation (depth) of the composable.
 * @param shape The shape of the composable, which affects how the shadow is drawn.
 * @param strokeShadow The brush to use for the border when elevation is between 2dp and 3dp.
 * It defaults to `FluentTheme.colors.borders.circle` if shape is [CircleShape] otherwise `FluentTheme.colors.borders.control`.
 * @param isDarkTheme A boolean indicating if dark mode is active, which influences the shadow color.
 * Defaults to `FluentTheme.colors.darkMode`.
 * @return A [Modifier] that applies the elevation effect.
 */
@Composable
fun Modifier.elevation(
    elevation: Dp,
    shape: Shape,
    strokeShadow: Brush = if (shape == CircleShape) {
        FluentTheme.colors.borders.circle
    } else {
        FluentTheme.colors.borders.control
    },
    isDarkTheme: Boolean = FluentTheme.colors.darkMode,
) = when {
    elevation.value < 1f -> this
    elevation.value < 3f -> border(
        width = 1.dp,
        brush = if (elevation.value < 2f) {
            SolidColor(FluentTheme.colors.stroke.card.default)
        } else {
            strokeShadow
        },
        shape = shape
    )

    else -> then(remember(shape, elevation, isDarkTheme) {
        Modifier.platformElevation(elevation, shape, isDarkTheme)
    })
}

internal fun Modifier.platformElevation(
    elevation: Dp,
    shape: Shape,
    isDarkTheme: Boolean,
    borderWidth: Dp = 1.dp,
): Modifier {
    if (elevation.value <= 2f) return this
    val spotColorOpacity: Float
    val ambientColorOpacity: Float
    when {
        isDarkTheme && elevation.value <= 32 -> {
            spotColorOpacity = 0.26f
            ambientColorOpacity = 0f
        }

        isDarkTheme -> {
            spotColorOpacity = 0.37f
            ambientColorOpacity = 0.37f
        }

        elevation.value <= 32 -> {
            spotColorOpacity = minOf(14f, elevation.value + 6) / 100
            ambientColorOpacity = 0f
        }

        else -> {
            spotColorOpacity = 0.19f
            ambientColorOpacity = 0.15f
        }
    }
    val spotColor = Color.Black.copy(alpha = spotColorOpacity.coerceIn(0f, 1f))
    val ambientColor = Color.Black.copy(alpha = ambientColorOpacity.coerceIn(0f, 1f))
    return if (!supportFluentElevation()) {
        shadow(
            elevation = elevation / 2,
            shape = shape,
            spotColor = spotColor,
            ambientColor = ambientColor
        )
    } else {
        drawWithCache {
            val inset = borderWidth.toPx()
            val inner = Size(size.width - 2 * inset, size.height - 2 * inset)
            if (inner.isEmpty()) return@drawWithCache onDrawWithContent { drawContent() }
            val outline = shape.createOutline(inner, layoutDirection, this)
            val heightPx = elevation.toPx()
            val patch = if (elevation == ElevationDefaults.cardRest ||
                elevation == ElevationDefaults.tooltip || elevation == ElevationDefaults.flyout
            ) {
                shadowPatch(outline, size, inset, heightPx, spotColor)
            } else null
            if (patch != null) {
                return@drawWithCache onDrawBehind { patch.draw(this) }
            }

            val path = Path().apply { addOutline(outline) }
            val spot = shadowPaint(spotColor, heightPx * 0.5f)
            val ambient = if (elevation.value > 32f) {
                shadowPaint(ambientColor, heightPx * 0.167f)
            } else null
            val ambientOffset = 2.dp.toPx()
            val render: DrawScope.() -> Unit = {
                translate(inset, inset) {
                    clipPath(path, ClipOp.Difference) {
                        translate(top = heightPx * 0.25f) { drawContext.canvas.drawPath(path, spot) }
                        if (ambient != null) {
                            translate(top = ambientOffset) { drawContext.canvas.drawPath(path, ambient) }
                        }
                    }
                }
            }
            if (ambient == null) {
                onDrawBehind(render)
            } else {
                // Record both shadows separately from changing dialog contents.
                val margin = ceil(heightPx * 1.25f + 4.dp.toPx()).toInt()
                val layer = obtainGraphicsLayer()
                layer.record(size = IntSize(size.width.toInt() + 2 * margin, size.height.toInt() + 2 * margin)) {
                    translate(margin.toFloat(), margin.toFloat()) { render() }
                }
                onDrawBehind { translate(-margin.toFloat(), -margin.toFloat()) { drawLayer(layer) } }
            }
        }
    }
}

internal fun shadowPaint(color: Color, radius: Float) = Paint().apply {
    this.color = color
    isAntiAlias = false
    applyShadowMaskFilter(radius)
}

// Three sigma of the directional blur plus a guard for rounding and small densities.
// Ambient shadows always fit inside this envelope at elevations above 32dp.
internal fun shadowOutsets(elevation: Dp): LayerOutsets {
    if (elevation <= 2.dp) return LayerOutsets(0.dp)
    if (!supportFluentElevation()) return LayerOutsets(elevation * 2)
    val extent = elevation + 4.dp
    val offset = elevation * 0.25f
    return LayerOutsets(extent, extent - offset, extent, extent + offset)
}

/**
 * Default elevation values for different UI components.
 *
 * These values represent the recommended elevation levels for various elements
 * in a Fluent Design system. Elevation is used to create a sense of depth and
 * hierarchy in the UI.
 *
 * The higher the elevation, the more prominent the element appears to be,
 * as if it's closer to the user's eye.
 *
 * - `layer`: Elevation for a basic background layer. Represents no elevation.
 * - `control`: Elevation for interactive controls like buttons and toggles.
 * - `cardRest`: Elevation for resting cards.
 * - `tooltip`: Elevation for tooltips.
 * - `flyout`: Elevation for flyout menus.
 * - `dialog`: Elevation for modal dialogs, representing the highest level of prominence.
 */
object ElevationDefaults {
    val layer: Dp = 0.dp
    val control: Dp = 2.dp
    val cardRest: Dp = 8.dp
    val tooltip: Dp = 16.dp
    val flyout: Dp = 32.dp
    val dialog: Dp = 128.dp
}

internal expect fun Paint.applyShadowMaskFilter(radius: Float)

internal expect fun supportFluentElevation(): Boolean
