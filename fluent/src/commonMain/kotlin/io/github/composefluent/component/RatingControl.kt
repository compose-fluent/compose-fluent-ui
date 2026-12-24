package io.github.composefluent.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.composefluent.FluentTheme
import io.github.composefluent.LocalContentAlpha
import io.github.composefluent.LocalContentColor
import io.github.composefluent.ProvideTextStyle
import io.github.composefluent.scheme.PentaVisualScheme
import io.github.composefluent.scheme.VisualStateScheme
import io.github.composefluent.scheme.collectVisualInteractions
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive

/**
 * A composable function that creates a rating control, allowing users to select a rating from a set of stars.
 *
 * @param value The current rating value, ranging from 0f to [maxRating].
 * @param onValueChanged A callback function that is invoked when the rating value changes. It receives the new rating value as a parameter.
 * @param modifier Modifier for styling and layout of the rating control.
 * @param colors A [VisualStateScheme] that defines the colors used for different visual states of the rating control (e.g., default, hovered, pressed, disabled).
 * @param width The width of each individual star in the rating control.
 * @param interactionSource A [MutableInteractionSource] to handle user interactions with the rating control.
 * @param placeholderValue A value to display as a placeholder when the [value] is 0f. This allows for showing a default rating (e.g., an average rating).
 * @param maxRating The maximum rating value, which determines the number of stars displayed.
 * @param caption A composable function that displays additional information or a label associated with the rating control.
 * @param stepValue If true, the [onValueChanged] callback will provide integer rating values (e.g., 1, 2, 3). If false, it will provide floating-point values, allowing for fractional ratings (e.g., 1.5, 2.7).
 * @param isReadOnly If true, the user cannot interact with the rating control to change the [value]. It will be displayed as a static rating.
 * @param isClearEnabled If true, clicking on the currently selected star will clear the rating, setting the [value] to 0f.
 * @param disabled If true, the rating control will be disabled, preventing user interaction and displaying it in a disabled state.
 */
@Composable
fun RatingControl(
    value: Float,
    onValueChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
    colors: VisualStateScheme<RatingControlColor> = RatingControlDefaults.colors(),
    width: Dp = 16.dp,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    placeholderValue: Float = 0f,
    maxRating: Int = 5,
    caption: @Composable () -> Unit = {},
    stepValue: Boolean = true,
    isReadOnly: Boolean = false,
    isClearEnabled: Boolean = false,
    disabled: Boolean = false
) {
    val valueRange = 0f..maxRating.toFloat()
    require(value in valueRange) { "value is invalid" }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // Whole read-only ratings need no hit testing. Placeholders still change on hover.
    val singleRow = isReadOnly && value % 1f == 0f && (value != 0f || placeholderValue <= 0f) &&
        (value == 0f || value == maxRating.toFloat() || LocalFontIconFontFamily.current != null ||
            with(LocalDensity.current) {
                // A very small font scale lets fallback vectors extend past the entire gap.
                (width + 2.dp).roundToPx() - width.value.sp.roundToPx() <= ratingSpacing.roundToPx() * 2
            })
    val itemPositions = if (singleRow) null else remember(maxRating, rtl) {
        mutableStateListOf(*Array(maxRating) { Rect.Zero })
    }
    val hoveredX = if (isReadOnly || disabled) null else remember(interactionSource) {
        mutableStateOf<Float?>(null)
    }
    val interactions = interactionSource.collectVisualInteractions { event ->
        if (event is PressInteraction.Release && hoveredX != null && itemPositions != null) {
            val x = hoveredX.value ?: event.press.pressPosition.x
            val target = getValueByOffset(stepValue, x, itemPositions, rtl)
            onValueChanged(if (isClearEnabled && value == target) 0f else target)
        }
    }
    val color = colors.schemeFor(interactions.visualState(disabled))
    val isHovered = interactions.isHovered
    val displayPlaceholder = value == 0f && placeholderValue > 0f && !isHovered

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val hover = when {
            isReadOnly -> Modifier.hoverable(interactionSource, !disabled)
            hoveredX == null -> Modifier
            else -> Modifier.pointerInput(hoveredX) {
                val currentContext = currentCoroutineContext()
                awaitPointerEventScope {
                    while (currentContext.isActive) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        if (event.type == PointerEventType.Move) {
                            hoveredX.value = event.changes.first().position.x
                        } else if (event.type == PointerEventType.Exit) {
                            hoveredX.value = null
                        }
                    }
                }
            }
        }
        Box(
            modifier = modifier.then(hover)
                .clickable(
                    enabled = !disabled && !isReadOnly,
                    interactionSource = interactionSource,
                    onClick = {},
                    indication = null
                )
        ) {
            if (itemPositions == null) {
                ReadOnlyRatingStars(value.toInt(), maxRating, width, color)
                return@Box
            }
            val displayedValue by rememberUpdatedState(if (displayPlaceholder) placeholderValue else value)
            // Both clip layers use one hit test. Motion inside a discrete star keeps the same outline.
            val shapeFraction by remember(maxRating, rtl, stepValue, hoveredX) {
                derivedStateOf(structuralEqualityPolicy()) {
                    val rating = hoveredX?.value?.let { getValueByOffset(stepValue, it, itemPositions, rtl) }
                        ?: displayedValue
                    parseValueToFraction(itemPositions, rating)
                }
            }
            drawStar(
                color = color,
                width = width,
                maxRating = maxRating,
                selected = true,
                isHovered = isHovered,
                itemPositions = itemPositions,
                hasValue = value != 0f,
                displayPlaceholder = displayPlaceholder,
                modifier = Modifier.graphicsLayer {
                    clip = true
                    shape = RatingStarClipShape(true, shapeFraction)
                }
            )
            drawStar(
                color = color,
                width = width,
                maxRating = maxRating,
                selected = false,
                isHovered = isHovered,
                hasValue = value != 0f,
                displayPlaceholder = displayPlaceholder,
                modifier = Modifier.graphicsLayer {
                    clip = true
                    shape = RatingStarClipShape(false, shapeFraction)
                }
            )
        }
        ProvideTextStyle(
            FluentTheme.typography.caption.copy(color.captionColor)
        ) {
            CompositionLocalProvider(
                LocalContentColor provides color.captionColor
            ) {
                caption()
            }
        }

    }
}

typealias RatingControlColorScheme = PentaVisualScheme<RatingControlColor>

/**
 * Represents the color scheme for the [RatingControl] component.
 *
 * @param color The color of the rating star when it's not selected.
 * @param selectedColor The color of the rating star when it's selected.
 * @param captionColor The color of the caption text displayed next to the rating stars.
 * @param placeholderColor The color of the rating star when it's used as a placeholder.
 */
@Immutable
data class RatingControlColor(
    val color: Color,
    val selectedColor: Color,
    val captionColor: Color,
    val placeholderColor: Color
)

/**
 * Contains the default values used for [RatingControl].
 */
object RatingControlDefaults {

    /**
     * Creates a [RatingControlColorScheme] with the default colors for a [RatingControl].
     *
     * @param default The default [RatingControlColor] to use.
     * @param hovered The [RatingControlColor] to use when the rating control is hovered.
     * @param pressed The [RatingControlColor] to use when the rating control is pressed.
     * @param disabled The [RatingControlColor] to use when the rating control is disabled.
     *
     * @return A [RatingControlColorScheme] that contains the specified colors.
     */
    @Composable
    @Stable
    fun colors(
        default: RatingControlColor = RatingControlColor(
            color = FluentTheme.colors.text.text.secondary,
            selectedColor = FluentTheme.colors.fillAccent.default,
            placeholderColor = FluentTheme.colors.text.text.primary,
            captionColor = FluentTheme.colors.text.text.secondary
        ),
        hovered: RatingControlColor = default.copy(
            selectedColor = FluentTheme.colors.fillAccent.default,
            placeholderColor = FluentTheme.colors.controlAlt.tertiary,
        ),
        pressed: RatingControlColor = default,
        disabled: RatingControlColor = default.copy(
            selectedColor = FluentTheme.colors.text.text.secondary
        )
    ) = RatingControlColorScheme(
        default = default,
        hovered = hovered,
        pressed = pressed,
        disabled = disabled
    )
}

/** parse value to rating control clip percent */
private fun parseValueToFraction(itemPositions: List<Rect>, value: Float): Float {
    val lastRect = itemPositions.lastOrNull() ?: return 0f
    val bounded = value.coerceIn(0f, itemPositions.size.toFloat())
    val currentValueInt = bounded.toInt()
    val currentValueFloat = bounded - currentValueInt
    return if (lastRect.right > 0) {
        if (currentValueFloat == 0f && currentValueInt > 0) {
            itemPositions[currentValueInt - 1].right / lastRect.right
        } else {
            val item = itemPositions[currentValueInt]
            (item.left + item.width * currentValueFloat) / lastRect.right
        }
    } else {
        0f
    }
}

// Bounds are stored in logical order. A gap belongs to the preceding star.
private fun getValueByOffset(stepValue: Boolean, x: Float, itemPositions: List<Rect>, rtl: Boolean): Float {
    val end = itemPositions.lastOrNull()?.right ?: return 0f
    val offset = if (rtl) end - x else x
    if (offset < 0f || end <= 0f) return 0f
    if (offset >= end) return itemPositions.size.toFloat()
    val match = itemPositions.binarySearchBy(offset) { it.left }
    val index = if (match >= 0) match else -match - 2
    if (index < 0) return 0f
    val rect = itemPositions[index]
    return if (stepValue || rect.width <= 0f) index + 1f
    else index + ((offset - rect.left) / rect.width).coerceAtMost(1f)
}

@Composable
private fun ReadOnlyRatingStars(value: Int, maxRating: Int, width: Dp, color: RatingControlColor) {
    Row(Modifier.clipToBounds(), horizontalArrangement = Arrangement.spacedBy(ratingSpacing)) {
        repeat(maxRating) { index ->
            if (index == value - 1 && value < maxRating && LocalFontIconFontFamily.current == null) {
                // The fallback vector is 2 dp wider than the font size. Only the last filled
                // star can cross the split, and its overhang used to come from the outline row.
                Box {
                    RatingStar(true, width, color, Modifier.clipStarEdge(true))
                    RatingStar(false, width, color, Modifier.clipStarEdge(false))
                }
            } else {
                RatingStar(index < value, width, color)
            }
        }
    }
}

private fun Modifier.clipStarEdge(selected: Boolean) = drawWithContent {
    val ltr = layoutDirection == LayoutDirection.Ltr
    val split = if (ltr) size.width else 0f
    val gap = ratingSpacing.roundToPx().toFloat()
    clipRect(
        left = if (selected == ltr) -gap else split,
        right = if (selected == ltr) split else size.width + gap
    ) { this@drawWithContent.drawContent() }
}

@Composable
private fun RatingStar(selected: Boolean, width: Dp, color: RatingControlColor, modifier: Modifier = Modifier) {
    val tint = if (selected) color.selectedColor else color.color
    CompositionLocalProvider(LocalContentColor provides tint, LocalContentAlpha provides tint.alpha) {
        FontIcon(
            type = if (selected) FontIconPrimitive.FavoriteStarFull else FontIconPrimitive.RatingStar,
            contentDescription = null,
            size = FontIconSize(width.value),
            modifier = modifier
        )
    }
}

@Composable
private fun drawStar(
    color: RatingControlColor,
    width: Dp,
    maxRating: Int,
    selected: Boolean,
    isHovered: Boolean,
    displayPlaceholder: Boolean,
    hasValue: Boolean,
    modifier: Modifier = Modifier,
    itemPositions: MutableList<Rect>? = null
) {
    Row(horizontalArrangement = Arrangement.spacedBy(ratingSpacing), modifier = modifier) {
        val icon = if (selected) FontIconPrimitive.FavoriteStarFull else FontIconPrimitive.RatingStar
        val iconColor = when {
            !selected -> color.color
            (!hasValue && isHovered) || displayPlaceholder -> color.placeholderColor
            else -> color.selectedColor
        }
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        CompositionLocalProvider(
            LocalContentColor provides iconColor,
            LocalContentAlpha provides iconColor.alpha
        ) {
            repeat(maxRating) { index ->
                val position = if (itemPositions == null) Modifier else Modifier.onPlaced {
                    val x = it.positionInParent().x
                    val widthPx = it.size.width
                    val left = if (rtl) (it.parentLayoutCoordinates?.size?.width ?: 0) - x - widthPx else x
                    itemPositions[index] = Rect(left, 0f, left + widthPx, it.size.height.toFloat())
                }
                Box(modifier = position) {
                    FontIcon(
                        type = icon,
                        contentDescription = null,
                        size = FontIconSize(width.value)
                    )
                    if (isHovered && !hasValue && selected) {
                        CompositionLocalProvider(
                            LocalContentColor provides color.color,
                            LocalContentAlpha provides color.color.alpha
                        ) {
                            FontIcon(
                                type = FontIconPrimitive.RatingStar,
                                contentDescription = null,
                                size = FontIconSize(width.value)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Stable
private class RatingStarClipShape(
    private val isStart: Boolean,
    private val fraction: Float
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val rtl = layoutDirection == LayoutDirection.Rtl
        val split = size.width * if (rtl) 1 - fraction else fraction
        return if (isStart != rtl) Outline.Rectangle(Rect(0f, 0f, split, size.height))
        else Outline.Rectangle(Rect(split, 0f, size.width, size.height))
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        val otherShape = other as? RatingStarClipShape ?: return false
        return otherShape.isStart == isStart && otherShape.fraction == fraction
    }

    override fun hashCode(): Int {
        return 31 * fraction.hashCode() + isStart.hashCode()
    }
}

private val ratingSpacing = 4.dp
