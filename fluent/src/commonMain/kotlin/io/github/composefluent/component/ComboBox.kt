package io.github.composefluent.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.selectAll
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.snapshots.SnapshotStateObserver
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEachIndexed
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.FluentTheme
import io.github.composefluent.LocalCompactMode
import io.github.composefluent.ProvideTextStyle
import io.github.composefluent.background.BackgroundSizing
import io.github.composefluent.scheme.PentaVisualScheme
import io.github.composefluent.scheme.VisualState
import io.github.composefluent.scheme.VisualStateScheme
import io.github.composefluent.scheme.collectVisualState
import io.github.composefluent.scheme.map
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield

/**
 * Colors used to render a ComboBox in one visual state.
 *
 * Supply instances through [ComboBoxDefaults.colors] or [ComboBoxDefaults.editableColors]
 * to customize the colors for each interaction state.
 *
 * @property headerColor Color of the optional header displayed above the control.
 * @property placeholderColor Color of placeholder content when no value is displayed.
 * @property contentColor Color of the selected value or editable text.
 * @property fillColor Background color of the closed control.
 * @property borderBrush Brush used to draw the control border.
 */
@Stable
data class ComboBoxColors(
    val headerColor: Color,
    val placeholderColor: Color,
    val contentColor: Color,
    val fillColor: Color,
    val borderBrush: Brush,
)

/** Default color schemes for ComboBox components. */
object ComboBoxDefaults {

    /**
     * Creates the color scheme used by [ComboBox] and [LazyComboBox].
     *
     * @param default Colors used when the control has no active interaction.
     * @param hovered Colors used while the pointer is over the control.
     * @param pressed Colors used while the control is pressed.
     * @param disabled Colors used when the control is disabled.
     * @return A visual-state scheme containing the supplied colors.
     */
    @Stable
    @Composable
    fun colors(
        default: ComboBoxColors = ComboBoxColors(
            headerColor = FluentTheme.colors.text.text.primary,
            placeholderColor = FluentTheme.colors.text.text.secondary,
            contentColor = FluentTheme.colors.text.text.primary,
            fillColor = FluentTheme.colors.control.default,
            borderBrush = FluentTheme.colors.borders.control,
        ),
        hovered: ComboBoxColors = ComboBoxColors(
            headerColor = FluentTheme.colors.text.text.primary,
            placeholderColor = FluentTheme.colors.text.text.secondary,
            contentColor = FluentTheme.colors.text.text.primary,
            fillColor = FluentTheme.colors.control.secondary,
            borderBrush = FluentTheme.colors.borders.control,
        ),
        pressed: ComboBoxColors = ComboBoxColors(
            headerColor = FluentTheme.colors.text.text.primary,
            placeholderColor = FluentTheme.colors.text.text.tertiary,
            contentColor = FluentTheme.colors.text.text.secondary,
            fillColor = FluentTheme.colors.control.tertiary,
            borderBrush = SolidColor(FluentTheme.colors.stroke.control.default),
        ),
        disabled: ComboBoxColors = ComboBoxColors(
            headerColor = FluentTheme.colors.text.text.primary,
            placeholderColor = FluentTheme.colors.text.text.disabled,
            contentColor = FluentTheme.colors.text.text.disabled,
            fillColor = FluentTheme.colors.control.disabled,
            borderBrush = SolidColor(FluentTheme.colors.stroke.control.default),
        ),
    ) = PentaVisualScheme(
        default = default,
        hovered = hovered,
        pressed = pressed,
        disabled = disabled,
    )

    /**
     * Creates the color scheme used by [EditableComboBox] and [LazyEditableComboBox].
     *
     * @param default Colors used when the control has no active interaction.
     * @param hovered Colors used while the pointer is over the control.
     * @param pressed Colors used while the control is pressed.
     * @param disabled Colors used when the control is disabled.
     * @param focused Colors used while the text field has input focus.
     * @return A visual-state scheme containing the supplied colors.
     */
    @Stable
    @Composable
    fun editableColors(
        default: ComboBoxColors = ComboBoxColors(
            headerColor = FluentTheme.colors.text.text.primary,
            placeholderColor = FluentTheme.colors.text.text.secondary,
            contentColor = FluentTheme.colors.text.text.primary,
            fillColor = FluentTheme.colors.control.default,
            borderBrush = FluentTheme.colors.borders.control,
        ),
        hovered: ComboBoxColors = ComboBoxColors(
            headerColor = FluentTheme.colors.text.text.primary,
            placeholderColor = FluentTheme.colors.text.text.secondary,
            contentColor = FluentTheme.colors.text.text.primary,
            fillColor = FluentTheme.colors.control.secondary,
            borderBrush = FluentTheme.colors.borders.control,
        ),
        pressed: ComboBoxColors = ComboBoxColors(
            headerColor = FluentTheme.colors.text.text.primary,
            placeholderColor = FluentTheme.colors.text.text.tertiary,
            contentColor = FluentTheme.colors.text.text.secondary,
            fillColor = FluentTheme.colors.control.tertiary,
            borderBrush = SolidColor(FluentTheme.colors.stroke.control.default),
        ),
        disabled: ComboBoxColors = ComboBoxColors(
            headerColor = FluentTheme.colors.text.text.primary,
            placeholderColor = FluentTheme.colors.text.text.disabled,
            contentColor = FluentTheme.colors.text.text.disabled,
            fillColor = FluentTheme.colors.control.disabled,
            borderBrush = SolidColor(FluentTheme.colors.stroke.control.default),
        ),
        focused: ComboBoxColors = ComboBoxColors(
            headerColor = FluentTheme.colors.text.text.primary,
            placeholderColor = FluentTheme.colors.text.text.primary,
            contentColor = FluentTheme.colors.text.text.primary,
            fillColor = FluentTheme.colors.control.inputActive,
            borderBrush = FluentTheme.colors.borders.control,
        ),
    ) = PentaVisualScheme(
        default = default,
        hovered = hovered,
        pressed = pressed,
        disabled = disabled,
        focused = focused,
    )
}

/**
 * Displays a non-editable drop-down list from which the user can select one item.
 *
 * The closed control displays [placeholder] when [selected] is `null`, or the selected item's
 * [content] otherwise. The popup aligns the selection with the closed control when space permits.
 * Short lists size to all items. Large lists compose visible rows and grow to accommodate wider
 * labels as they appear. Use [LazyComboBox] to provide stable keys or content types.
 *
 * @param T Type of each item in [items].
 * @param items Items displayed in the popup.
 * @param selected Index of the selected item, or `null` when no item is selected. A non-null
 * value must be a valid index in [items].
 * @param onSelectionChange Called with the selected index and item after an item is clicked.
 * @param modifier Modifier applied to the component, including its optional header.
 * @param header Optional composable displayed above the closed control.
 * @param placeholder Optional composable displayed when [selected] is `null`.
 * @param disabled Whether the control ignores user interaction and uses disabled colors.
 * @param compactItem Whether popup items use compact ListItem sizing.
 * @param colorScheme Colors resolved for the control's current visual state.
 * @param interaction Optional interaction source used by the closed control.
 * @param content Composable representation of an item. It receives the item's index and value
 * and is used by both the closed control and popup.
 */
@Composable
fun <T> ComboBox(
    items: List<T>,
    selected: Int?,
    onSelectionChange: (index: Int, item: T) -> Unit,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    disabled: Boolean = false,
    compactItem: Boolean = false,
    colorScheme: VisualStateScheme<ComboBoxColors> = ComboBoxDefaults.colors(),
    interaction: MutableInteractionSource? = null,
    content: @Composable (index: Int, item: T) -> Unit
) {
    ComboBoxImpl(
        items = items,
        selected = selected,
        onSelectionChange = onSelectionChange,
        modifier = modifier,
        header = header,
        placeholder = placeholder,
        disabled = disabled,
        compactItem = compactItem,
        interaction = interaction,
        colorScheme = colorScheme,
        lazyPopup = items.size > EagerPopupItemLimit,
        key = null,
        contentType = DefaultComboBoxContentType,
        content = content
    )
}

@Composable
private fun <T> ComboBoxField(
    expanded: Boolean,
    placeholder: (@Composable () -> Unit)?,
    placeholderColor: Color,
    colorScheme: VisualStateScheme<ComboBoxColors>,
    selected: Int?,
    content: @Composable (index: Int, item: T) -> Unit,
    disabled: Boolean,
    onClick: () -> Unit,
    onSizeChanged: (size: IntSize) -> Unit,
    items: List<T>,
    interaction: MutableInteractionSource,
    modifier: Modifier,
) {

    DropDownButton(
        interaction = interaction,
        buttonColors = colorScheme.map { ButtonColor(fillColor, contentColor, borderBrush) },
        modifier = modifier
            .defaultMinSize(ComboBoxMinWidth)
            .onSizeChanged(onSizeChanged),
        onClick = onClick,
        disabled = disabled,
        contentArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.comboBoxContentOpacity(expanded),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selected != null) {
                content(selected, items[selected])
            } else {
                if (placeholder != null) {
                    ProvideTextStyle(
                        value = FluentTheme.typography.body.merge(placeholderColor),
                        content = placeholder
                    )
                }
            }
        }
    }
}

// The closed ContentPresenter cross-fades with the popup. The glyph and the
// editable TextBox are separate template parts and keep their own opacity.
@Composable
internal fun Modifier.comboBoxContentOpacity(expanded: Boolean): Modifier {
    if (!expanded) return this
    val opacity = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        opacity.animateTo(0.5f, tween(FlyoutFadeDuration, easing = LinearEasing))
    }
    return graphicsLayer { alpha = opacity.value }
}

@Composable
private fun ComboBoxLayout(
    modifier: Modifier,
    header: (@Composable () -> Unit)?,
    disabled: Boolean,
    focusedFirst: Boolean,
    showPlaceholder: Boolean,
    compactItem: Boolean,
    interaction: MutableInteractionSource?,
    colorScheme: VisualStateScheme<ComboBoxColors>,
    popup: @Composable () -> Unit,
    field: @Composable (placeholderColor: Color, interactionSource: MutableInteractionSource) -> Unit,
) {

    val targetInteraction = interaction ?: remember { MutableInteractionSource() }
    // The Button or TextField already observes the same source for its own colors.
    val colors = if (header != null || showPlaceholder) {
        colorScheme.schemeFor(targetInteraction.collectVisualState(disabled, focusedFirst))
    } else null
    Column(modifier) {
        if (header != null) {
            ProvideTextStyle(
                value = FluentTheme.typography.body.merge(checkNotNull(colors).headerColor),
                content = header,
            )
            Spacer(Modifier.height(8.dp))
        }
        Box {
            field(colors?.placeholderColor ?: Color.Unspecified, targetInteraction)
            CompositionLocalProvider(
                LocalCompactMode provides compactItem
            ) {
                popup()
            }
        }
    }
}

/**
 * String-based convenience overload retained for source compatibility.
 *
 * @param modifier Modifier applied to the component, including its optional header.
 * @param header Optional text displayed above the closed control.
 * @param placeholder Optional text displayed when [selected] is `null`.
 * @param disabled Whether the control ignores user interaction and uses disabled colors.
 * @param items Strings displayed in the popup.
 * @param selected Index of the selected item, or `null` when no item is selected.
 * @param onSelectionChange Called with the selected index and value after an item is clicked.
 */
@Deprecated(
    message = "Use the generic ComboBox overload with composable header, placeholder, and item content."
)
@Composable
fun ComboBox(
    modifier: Modifier = Modifier,
    header: String? = null,
    placeholder: String? = null,
    disabled: Boolean = false,
    items: List<String>,
    selected: Int?,
    onSelectionChange: (index: Int, item: String) -> Unit
) {
    ComboBox(
        items = items,
        selected = selected,
        onSelectionChange = onSelectionChange,
        modifier = modifier,
        header = header?.let { value -> { Text(value) } },
        placeholder = placeholder?.let { value -> { Text(value) } },
        disabled = disabled,
        content = { _, item -> Text(item, overflow = TextOverflow.Ellipsis) }
    )
}

/**
 * Represents the colors used for an item in a ComboBox.
 *
 * @property fillColor The background color of the item.
 * @property contentColor The color of the text or other content within the item.
 */
@Deprecated(
    message = "Use ListItemColor instead.",
    replaceWith = ReplaceWith(
        expression = "ListItemColor",
        imports = ["io.github.composefluent.component.ListItemColor"]
    )
)
data class ItemColor(
    val fillColor: Color,
    val contentColor: Color
)

/**
 * A selectable item used by [ComboBox]. This overload is equivalent to [ListItem].
 *
 * @param selected Whether this item is currently selected.
 * @param onSelectedChanged Called with the requested selection state when the item is clicked.
 * @param text Primary composable content displayed by the item.
 * @param modifier Modifier applied to the item.
 * @param selectionType Visual treatment used to indicate selection.
 * @param icon Optional leading icon.
 * @param trailing Optional content displayed after [text].
 * @param interaction Optional interaction source used by the item.
 * @param enabled Whether the item accepts user interaction.
 * @param colors Colors resolved for the item's current visual state.
 */
@Composable
fun ComboBoxItem(
    selected: Boolean,
    onSelectedChanged: (Boolean) -> Unit,
    text: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    selectionType: ListItemSelectionType = ListItemSelectionType.Standard,
    icon: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    interaction: MutableInteractionSource? = null,
    enabled: Boolean = true,
    colors: VisualStateScheme<ListItemColor> = if (selected) {
        ListItemDefaults.selectedListItemColors()
    } else {
        ListItemDefaults.defaultListItemColors()
    },
) {
    ListItem(
        selected = selected,
        onSelectedChanged = onSelectedChanged,
        text = text,
        modifier = modifier,
        selectionType = selectionType,
        icon = icon,
        trailing = trailing,
        interaction = interaction,
        enabled = enabled,
        colors = colors
    )
}

/**
 * String-based ComboBox item retained for source compatibility.
 *
 * @param selected Whether this item is currently selected.
 * @param label Text displayed by the item.
 * @param onClick Called when the item is clicked.
 */
@Deprecated(
    message = "Use the ComboBoxItem overload with composable text content."
)
@Composable
fun ComboBoxItem(
    selected: Boolean,
    label: String,
    onClick: () -> Unit
) {
    ComboBoxItem(
        selected = selected,
        onSelectedChanged = { onClick() },
        text = { Text(label) }
    )
}

/**
 * Scope for the content of a ComboBox.
 *
 * This scope provides functions to define the items within a [ComboBox].
 *
 * @param T Type of the items represented by this scope.
 */
interface ComboBoxScope<T> {
    /**
     * Adds an item to the ComboBox.
     *
     * @param key A unique key identifying this item. It is reserved for future item management.
     * @param content The composable content to display for this item. It receives the item as a parameter.
     */
    fun Item(key: String, content: @Composable (item: T) -> Unit)

    /**
     * A [ComboBoxScope] item representing a string.
     *
     * @param label The string to display for this item.
     */
    fun StringItem(label: String)
}

private val ComboBoxPopupContentPadding = 4.dp

internal fun comboBoxPopupVerticalRange(
    windowHeight: Int,
    popupHeight: Int,
    preferredPadding: Int
): IntRange {
    val availablePosition = (windowHeight - popupHeight).coerceAtLeast(0)
    val windowPadding = preferredPadding.coerceAtMost(availablePosition / 2)
    return windowPadding..(availablePosition - windowPadding)
}

@Stable
internal abstract class ComboBoxPositionProvider(density: Density) : FlyoutPositionProvider(density) {
    var revealOriginY by mutableIntStateOf(0)
        protected set
}

@Composable
private fun ComboBoxPopupSurface(
    positionProvider: ComboBoxPositionProvider,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = FluentTheme.shapes.overlay,
    content: @Composable () -> Unit
) {
    BasicFlyout(
        visible = true,
        motion = FlyoutMotion.ComboBox,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        shape = shape,
        contentPadding = PaddingValues(vertical = ComboBoxPopupContentPadding),
        positionProvider = positionProvider,
        content = content
    )
}

@Composable
internal fun ComboBoxPopup(
    expanded: Boolean,
    minWidth: Dp,
    maxHeight: Dp,
    hasSelectedItem: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    itemSize: Modifier = Modifier.heightIn(max = maxHeight),
    content: @Composable ComboBoxPopupScope.() -> Unit
) {
    if (!expanded) return

    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    val positionProvider = remember(density, scrollState) {
        ComboBoxPopupPositionProvider(
            density = density,
            scrollState = scrollState,
            hasSelectedItem = hasSelectedItem
        )
    }
    val scope = remember(positionProvider, scrollState) {
        ComboBoxPopupScopeImpl { top, bottom ->
            if (scrollState.value == 0) {
                positionProvider.selectedItemTop = top
                positionProvider.selectedItemBottom = bottom
            }
        }
    }

    LaunchedEffect(positionProvider) {
        snapshotFlow { positionProvider.requestedScrollDelta }.collect { requestedDelta ->
            if (requestedDelta != 0) {
                val delta = positionProvider.consumeScrollRequest(requestedDelta)
                if (delta != 0) scrollState.scrollBy(delta.toFloat())
            }
        }
    }

    ComboBoxPopupSurface(
        positionProvider = positionProvider,
        onDismissRequest = onDismissRequest,
        modifier = modifier
    ) {
        PopupItemColumn(
            modifier = Modifier
                .widthIn(min = minWidth.coerceAtLeast(0.dp))
                .then(itemSize)
                .scrollbar(scrollState, Orientation.Vertical)
                .verticalScroll(scrollState),
            content = { scope.content() }
        )
    }
}

@Stable
internal interface ComboBoxPopupScope {
    @Composable
    fun Item(
        selected: Boolean,
        content: @Composable () -> Unit
    )
}

private class ComboBoxPopupScopeImpl(
    private val onSelectedItemPositioned: (top: Int, bottom: Int) -> Unit
) : ComboBoxPopupScope {
    @Composable
    override fun Item(
        selected: Boolean,
        content: @Composable () -> Unit
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (selected) {
                        Modifier.onGloballyPositioned { coordinates ->
                            val top = coordinates.positionInParent().y.roundToInt()
                            onSelectedItemPositioned(top, top + coordinates.size.height)
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
            content()
        }
    }
}

@Stable
private class ComboBoxPopupPositionProvider(
    density: Density,
    private val scrollState: ScrollState,
    private val hasSelectedItem: Boolean
) : ComboBoxPositionProvider(density) {
    private val contentPadding = with(density) { ComboBoxPopupContentPadding.roundToPx() }
    private val windowPadding = with(density) { flyoutDefaultPadding.roundToPx() }

    var requestedScrollDelta by mutableIntStateOf(0)
        private set

    var selectedItemTop by mutableIntStateOf(Int.MIN_VALUE)
    var selectedItemBottom by mutableIntStateOf(Int.MIN_VALUE)

    private var lockedPopupY by mutableIntStateOf(Int.MIN_VALUE)

    fun consumeScrollRequest(requestedDelta: Int): Int {
        if (requestedScrollDelta != requestedDelta) return 0
        requestedScrollDelta = 0
        return requestedDelta
    }

    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val selectedItemMeasured = this.selectedItemTop != Int.MIN_VALUE
        val selectedItemPositioned = !hasSelectedItem || selectedItemMeasured
        val selectedItemTop = if (selectedItemMeasured) {
            this.selectedItemTop
        } else {
            0
        }
        val selectedItemBottom = if (selectedItemMeasured) {
            this.selectedItemBottom
        } else {
            popupContentSize.height
        }
        val selectedItemCenter = if (selectedItemMeasured) {
            (selectedItemTop + selectedItemBottom) / 2 + contentPadding
        } else {
            popupContentSize.height / 2
        }
        val maxScroll = scrollState.maxValue
        val popupVerticalRange = comboBoxPopupVerticalRange(
            windowHeight = windowSize.height,
            popupHeight = popupContentSize.height,
            preferredPadding = windowPadding
        )
        val anchorCenterY = anchorBounds.center.y

        val popupY = if (lockedPopupY != Int.MIN_VALUE) {
            lockedPopupY.coerceIn(popupVerticalRange)
        } else {
            val unscrolledY = anchorCenterY - selectedItemCenter
            val viewportHeight = (popupContentSize.height - contentPadding * 2).coerceAtLeast(0)
            val minScrollForVisibility = if (selectedItemMeasured) {
                (selectedItemBottom - viewportHeight).coerceAtLeast(0)
            } else {
                0
            }
            val maxScrollForVisibility = if (selectedItemMeasured) {
                selectedItemTop.coerceAtMost(maxScroll)
            } else {
                maxScroll
            }
            val minScrollForPosition = popupVerticalRange.first - unscrolledY
            val maxScrollForPosition = popupVerticalRange.last - unscrolledY
            val minScroll = maxOf(0, minScrollForVisibility, minScrollForPosition)
            val maxScrollForConstraints = minOf(maxScroll, maxScrollForVisibility, maxScrollForPosition)
            val desiredScrollOffset = if (minScroll <= maxScrollForConstraints) {
                minScroll
            } else if (minScrollForVisibility > maxScrollForConstraints) {
                minScrollForVisibility.coerceIn(0, maxScroll)
            } else {
                minScrollForPosition.coerceIn(0, maxScroll)
            }
            val initialPopupY = (unscrolledY + desiredScrollOffset).coerceIn(popupVerticalRange)
            val scrollDelta = desiredScrollOffset - scrollState.value

            when {
                !selectedItemPositioned || scrollState.viewportSize == 0 -> {
                    requestedScrollDelta = 0
                    applyAnimation = false
                }

                scrollDelta != 0 -> {
                    if (requestedScrollDelta == 0) requestedScrollDelta = scrollDelta
                    applyAnimation = false
                }

                else -> {
                    requestedScrollDelta = 0
                    lockedPopupY = initialPopupY
                    applyAnimation = true
                }
            }
            initialPopupY
        }

        val popupX = (anchorBounds.center.x - popupContentSize.width / 2).let { idealX ->
            if (popupContentSize.width >= windowSize.width) 0
            else idealX.coerceIn(0, windowSize.width - popupContentSize.width)
        }

        revealOriginY = (anchorCenterY - popupY).coerceIn(0, popupContentSize.height)
        targetPlacement = FlyoutPlacement.Full
        if (lockedPopupY != Int.MIN_VALUE) applyAnimation = true

        return IntOffset(popupX, popupY)
    }
}

/**
 * A lazy variant of [ComboBox] for large data sets.
 *
 * Only visible items are composed. The popup grows to fit the widest item seen while open,
 * while never becoming narrower than the closed control.
 *
 * @param T Type of each item in [items].
 * @param items Items made available to the lazy popup.
 * @param selected Index of the selected item, or `null` when no item is selected. A non-null
 * value must be a valid index in [items].
 * @param onSelectionChange Called with the selected index and item after an item is clicked.
 * @param modifier Modifier applied to the component, including its optional header.
 * @param header Optional composable displayed above the closed control.
 * @param placeholder Optional composable displayed when [selected] is `null`.
 * @param disabled Whether the control ignores user interaction and uses disabled colors.
 * @param compactItem Whether popup items use compact ListItem sizing.
 * @param interaction Optional interaction source used by the closed control.
 * @param colorScheme Colors resolved for the control's current visual state.
 * @param key Optional stable and unique key factory for lazy items.
 * @param contentType Factory describing the content type of each lazy item so compatible
 * compositions can be reused efficiently.
 * @param content Composable representation of an item. It receives the item's index and value
 * and is used by both the closed control and popup.
 */
@Composable
fun <T> LazyComboBox(
    items: List<T>,
    selected: Int?,
    onSelectionChange: (index: Int, item: T) -> Unit,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    disabled: Boolean = false,
    compactItem: Boolean = false,
    interaction: MutableInteractionSource? = null,
    colorScheme: VisualStateScheme<ComboBoxColors> = ComboBoxDefaults.colors(),
    key: ((index: Int, item: T) -> Any)? = null,
    contentType: (index: Int, item: T) -> Any? = DefaultComboBoxContentType,
    content: @Composable (index: Int, item: T) -> Unit
) {
    ComboBoxImpl(
        items = items,
        selected = selected,
        onSelectionChange = onSelectionChange,
        modifier = modifier,
        header = header,
        placeholder = placeholder,
        disabled = disabled,
        compactItem = compactItem,
        interaction = interaction,
        colorScheme = colorScheme,
        lazyPopup = true,
        key = key,
        contentType = contentType,
        content = content
    )
}

@OptIn(ExperimentalFluentApi::class)
@Composable
private fun <T> ComboBoxImpl(
    items: List<T>,
    selected: Int?,
    onSelectionChange: (index: Int, item: T) -> Unit,
    modifier: Modifier,
    header: (@Composable () -> Unit)?,
    placeholder: (@Composable () -> Unit)?,
    disabled: Boolean,
    compactItem: Boolean,
    interaction: MutableInteractionSource?,
    colorScheme: VisualStateScheme<ComboBoxColors>,
    lazyPopup: Boolean,
    key: ((index: Int, item: T) -> Any)?,
    contentType: (index: Int, item: T) -> Any?,
    content: @Composable (index: Int, item: T) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var controlSize by remember { mutableStateOf(IntSize.Zero) }
    val anchor = rememberFlyoutAnchorScope(flyoutDefaultPadding)
    val density = LocalDensity.current
    val selectedIndex = selected?.takeIf(items.indices::contains)

    ComboBoxLayout(
        modifier = modifier,
        header = header,
        compactItem = compactItem,
        colorScheme = colorScheme,
        disabled = disabled,
        focusedFirst = false,
        showPlaceholder = selected == null && placeholder != null,
        interaction = interaction,
        popup = popup@{
            if (!expanded) return@popup
            val minWidth = with(density) { controlSize.width.toDp() }
            val itemSize = with(anchor) { Modifier.flyoutSize() }
            val select: (Int, T) -> Unit = { index, item ->
                onSelectionChange(index, item)
                expanded = false
            }
            if (lazyPopup) {
                LazyComboBoxPopup(
                    expanded = true,
                    minWidth = minWidth,
                    maxHeight = Dp.Infinity,
                    itemSize = itemSize,
                    items = items,
                    selectedIndex = selectedIndex,
                    key = key,
                    contentType = contentType,
                    onItemSelected = select,
                    onDismissRequest = { expanded = false },
                    content = content
                )
            } else {
                ComboBoxPopup(
                    expanded = true,
                    minWidth = minWidth,
                    maxHeight = Dp.Infinity,
                    itemSize = itemSize,
                    hasSelectedItem = selectedIndex != null,
                    onDismissRequest = { expanded = false }
                ) {
                    items.fastForEachIndexed { index, item ->
                        Item(selected = index == selectedIndex) {
                            ComboBoxItem(
                                selected = index == selectedIndex,
                                onSelectedChanged = { select(index, item) },
                                text = { content(index, item) }
                            )
                        }
                    }
                }
            }
        },
        field = { placeholderColor, interaction ->
            ComboBoxField(
                expanded = expanded,
                placeholder = placeholder,
                placeholderColor = placeholderColor,
                selected = selected,
                content = content,
                disabled = disabled,
                onClick = { expanded = true },
                onSizeChanged = { controlSize = it },
                items = items,
                interaction = interaction,
                colorScheme = colorScheme,
                modifier = with(anchor) { Modifier.flyoutAnchor() },
            )
        }
    )
}

@Composable
internal fun <T> LazyComboBoxPopup(
    expanded: Boolean,
    minWidth: Dp,
    maxHeight: Dp,
    items: List<T>,
    selectedIndex: Int?,
    key: ((index: Int, item: T) -> Any)?,
    contentType: (index: Int, item: T) -> Any?,
    onItemSelected: (index: Int, item: T) -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    itemSize: Modifier = Modifier.heightIn(max = maxHeight),
    content: @Composable (index: Int, item: T) -> Unit
) {
    if (!expanded) return

    val density = LocalDensity.current
    val initialIndex = selectedIndex ?: 0
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val minWidthPx = with(density) { minWidth.roundToPx() }
    var popupWidthPx by remember(minWidthPx) { mutableIntStateOf(minWidthPx) }
    val positionProvider = remember(density, listState) {
        LazyComboBoxPopupPositionProvider(density, listState, selectedIndex)
    }

    LaunchedEffect(positionProvider) {
        val index = selectedIndex ?: run {
            positionProvider.initialListPositioned = true
            return@LaunchedEffect
        }
        val selectedItem = snapshotFlow {
            listState.layoutInfo.takeIf { it.viewportSize.height > 0 }
                ?.visibleItemsInfo
                ?.firstOrNull { it.index == index }
        }.first { it != null } ?: return@LaunchedEffect
        val viewportHeight = listState.layoutInfo.viewportSize.height
        val targetTop = ((viewportHeight - selectedItem.size) / 2).coerceAtLeast(0)
        listState.scrollToItem(index, scrollOffset = -targetTop)
        positionProvider.initialListPositioned = true
    }

    LaunchedEffect(positionProvider) {
        snapshotFlow { positionProvider.requestedScrollDelta }.collect { requestedDelta ->
            if (requestedDelta != 0) {
                val delta = positionProvider.consumeScrollRequest(requestedDelta)
                if (delta != 0) listState.scrollBy(delta.toFloat())
            }
        }
    }

    ComboBoxPopupSurface(
        positionProvider = positionProvider,
        onDismissRequest = onDismissRequest,
        modifier = modifier
    ) {
        LazyComboBoxItems(
            items = items,
            selectedIndex = selectedIndex,
            listState = listState,
            key = key,
            contentType = contentType,
            onItemSelected = onItemSelected,
            modifier = Modifier
                .width(with(density) { popupWidthPx.toDp() })
                .then(itemSize),
            onIntrinsicWidthChanged = { width ->
                if (width > popupWidthPx) popupWidthPx = width
            },
            content = content
        )
    }
}

// LazyColumn may ask for a row's type repeatedly before composing it. With the
// default type those queries should not fetch a virtual or sequential list item.
private val DefaultComboBoxContentType: (Int, Any?) -> Any? = { _, _ -> null }

@Composable
private fun <T> LazyComboBoxItems(
    items: List<T>,
    selectedIndex: Int?,
    listState: LazyListState,
    key: ((index: Int, item: T) -> Any)?,
    contentType: (index: Int, item: T) -> Any?,
    onItemSelected: (index: Int, item: T) -> Unit,
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    onIntrinsicWidthChanged: ((Int) -> Unit)? = null,
    content: @Composable (index: Int, item: T) -> Unit
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth().scrollbar(listState, Orientation.Vertical),
        state = listState,
        verticalArrangement = verticalArrangement
    ) {
        items(
            count = items.size,
            key = key?.let { itemKey -> { index -> itemKey(index, items[index]) } },
            contentType = if (contentType === DefaultComboBoxContentType) {
                { _ -> null }
            } else {
                { index -> contentType(index, items[index]) }
            }
        ) { index ->
            val item = items[index]
            val itemContent: @Composable () -> Unit = {
                ComboBoxItem(
                    selected = index == selectedIndex,
                    onSelectedChanged = { onItemSelected(index, item) },
                    text = { content(index, item) }
                )
            }
            if (onIntrinsicWidthChanged != null) {
                LazyComboBoxMeasuredItem(
                    onIntrinsicWidthChanged = onIntrinsicWidthChanged,
                    content = itemContent
                )
            } else {
                itemContent()
            }
        }
    }
}

@Composable
private fun LazyComboBoxMeasuredItem(
    onIntrinsicWidthChanged: (Int) -> Unit,
    content: @Composable () -> Unit
) {
    Layout(
        modifier = Modifier,
        content = content
    ) { measurables, constraints ->
        val measurable = measurables.single()
        onIntrinsicWidthChanged(measurable.maxIntrinsicWidth(Constraints.Infinity))
        val width = constraints.maxWidth
        val placeable = measurable.measure(
            constraints.copy(minWidth = width, maxWidth = width, minHeight = 0)
        )
        layout(width, placeable.height) {
            placeable.place(0, 0)
        }
    }
}

@Stable
private class LazyComboBoxPopupPositionProvider(
    density: Density,
    private val listState: LazyListState,
    private val selectedIndex: Int?
) : ComboBoxPositionProvider(density) {
    private val contentPadding = with(density) { ComboBoxPopupContentPadding.roundToPx() }
    private val windowPadding = with(density) { flyoutDefaultPadding.roundToPx() }

    var requestedScrollDelta by mutableIntStateOf(0)
        private set

    var initialListPositioned by mutableStateOf(selectedIndex == null)

    private var lockedPopupY by mutableIntStateOf(Int.MIN_VALUE)

    fun consumeScrollRequest(requestedDelta: Int): Int {
        if (requestedScrollDelta != requestedDelta) return 0
        requestedScrollDelta = 0
        return requestedDelta
    }

    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val popupVerticalRange = comboBoxPopupVerticalRange(
            windowHeight = windowSize.height,
            popupHeight = popupContentSize.height,
            preferredPadding = windowPadding
        )
        val anchorCenterY = anchorBounds.center.y
        val popupY = if (lockedPopupY != Int.MIN_VALUE) {
            lockedPopupY.coerceIn(popupVerticalRange)
        } else {
            val selectedItem = selectedIndex?.let { index ->
                listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
            }
            val selectedCenter = selectedItem?.let { it.offset + it.size / 2 + contentPadding }
                ?: (popupContentSize.height / 2)
            val initialPopupY = (anchorCenterY - selectedCenter).coerceIn(popupVerticalRange)
            val desiredSelectedCenter = anchorCenterY - initialPopupY
            // A clamped popup without a selection has no row to align. Scrolling
            // cannot change its midpoint and would keep advancing to the end.
            val scrollDelta = if (selectedItem == null) 0 else selectedCenter - desiredSelectedCenter
            val canApplyScroll = scrollDelta > 0 && listState.canScrollForward ||
                scrollDelta < 0 && listState.canScrollBackward

            when {
                !initialListPositioned || selectedIndex != null && selectedItem == null -> {
                    applyAnimation = false
                }

                scrollDelta != 0 && canApplyScroll -> {
                    if (requestedScrollDelta == 0) requestedScrollDelta = scrollDelta
                    applyAnimation = false
                }

                else -> {
                    requestedScrollDelta = 0
                    lockedPopupY = initialPopupY
                    applyAnimation = true
                }
            }
            initialPopupY
        }

        val popupX = (anchorBounds.center.x - popupContentSize.width / 2).let { idealX ->
            if (popupContentSize.width >= windowSize.width) 0
            else idealX.coerceIn(0, windowSize.width - popupContentSize.width)
        }

        revealOriginY = (anchorCenterY - popupY).coerceIn(0, popupContentSize.height)
        targetPlacement = FlyoutPlacement.Full
        if (lockedPopupY != Int.MIN_VALUE) applyAnimation = true

        return IntOffset(popupX, popupY)
    }
}

@OptIn(ExperimentalFluentApi::class)
@Composable
private fun EditableComboBoxField(
    state: TextFieldState,
    modifier: Modifier,
    disabled: Boolean,
    interaction: MutableInteractionSource,
    flyoutAnchorScope: FlyoutAnchorScope,
    popupPositionProvider: FlyoutPositionProvider,
    colorScheme: VisualStateScheme<ComboBoxColors>,
    bottomLineColor: Color,
    cursorColor: Color,
    isFocused: Boolean,
    placeholder: @Composable (() -> Unit)?,
    onFocusedChanged: (Boolean) -> Unit,
    expanded: Boolean,
    onExpandedChanged: (Boolean) -> Unit,
    onValueConfirmed: (value: String) -> Unit,
) {
    val colors = colorScheme.map {
            TextFieldColor(
                fillColor = fillColor,
                contentColor = contentColor,
                placeholderColor = placeholderColor,
                borderBrush = borderBrush,
                backgroundSizing = BackgroundSizing.InnerBorderEdge,
                cursorBrush = if (it != VisualState.Focused) {
                    SolidColor(Color.Transparent)
                } else {
                    SolidColor(cursorColor)
                },
                bottomLineFillColor = if (it != VisualState.Focused) {
                    Color.Transparent
                } else {
                    bottomLineColor
                }
            )
        }
    val iconInteraction = remember { MutableInteractionSource() }
    val focusRequester = remember { FocusRequester() }

    fun confirmValue() {
        onValueConfirmed(state.text.toString())
        onExpandedChanged(false)
    }
    TextField(
        state = state,
        modifier = with(flyoutAnchorScope) {
            modifier
                .defaultMinSize(minWidth = ComboBoxMinWidth)
                .heightIn(min = buttonMinHeight)
                .flyoutAnchor()
                .focusRequester(focusRequester)
                .onFocusChanged { focusState ->
                    onFocusedChanged(focusState.isFocused)
                    if (!focusState.isFocused) {
                        onExpandedChanged(false)
                    }
                }
                .hoverable(interaction, enabled = !disabled)
                .then(
                    if (isFocused) Modifier
                    else Modifier.pointerHoverIcon(
                        icon = PointerIcon.Default,
                        overrideDescendants = true
                    )
                )
        },
        enabled = !disabled,
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        onKeyboardAction = { confirmValue() },
        interactionSource = interaction,
        colors = colors,
        isClearable = false,
        placeholder = placeholder,
        shape = AutoSuggestBoxDefaults.textFieldShape(
            expanded = expanded,
            placement = popupPositionProvider.targetPlacement
        ),
        trailing = {
            EditableComboBoxDropDownIcon(
                iconInteraction = iconInteraction,
                enabled = !disabled,
                onClick = {
                    focusRequester.requestFocus()
                    state.edit { selectAll() }
                    onExpandedChanged(true)
                }
            )
        }
    )
}

/**
 * An editable combo box that keeps text editing separate from explicitly opening its item popup.
 *
 * Clicking the text field gives it focus and selects its text without opening the popup. Clicking
 * the drop-down button focuses the field, selects its text, and opens the popup. The first item
 * whose [itemText] exactly equals the current text is shown as selected.
 * Large lists index progressively up to the first matching block in each popup.
 * Supply the overload with `itemIndex` to reuse an existing index.
 *
 * @param T Type of each item in [items].
 * @param state State that owns the editable text and selection.
 * @param items Items displayed in the popup.
 * @param itemText Converts an item to the text written to [state] and used for exact matching.
 * @param onSelectionChange Called with the selected index and item after a popup item is clicked.
 * @param onValueConfirmed Called with the current text when the user performs the Done keyboard
 * action. The popup is closed after the callback.
 * @param modifier Modifier applied to the component, including its optional header.
 * @param header Optional composable displayed above the text field.
 * @param placeholder Optional composable displayed while the text field is empty.
 * @param disabled Whether the control ignores user interaction and uses disabled colors.
 * @param compactItem Whether popup items use compact ListItem sizing.
 * @param interaction Optional interaction source used by the text field.
 * @param colorScheme Colors resolved for the control's current visual state.
 * @param bottomLineColor Color of the focused text field's bottom line.
 * @param cursorColor Color of the text cursor while the field is focused.
 * @param content Composable representation of a popup item. It receives the item's index and value.
 */
@OptIn(ExperimentalFluentApi::class)
@Composable
fun <T> EditableComboBox(
    state: TextFieldState,
    items: List<T>,
    itemText: (index: Int, item: T) -> String,
    onSelectionChange: (index: Int, item: T) -> Unit,
    onValueConfirmed: (value: String) -> Unit,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    disabled: Boolean = false,
    compactItem: Boolean = false,
    interaction: MutableInteractionSource? = null,
    colorScheme: VisualStateScheme<ComboBoxColors> = ComboBoxDefaults.editableColors(),
    bottomLineColor: Color = FluentTheme.colors.fillAccent.default,
    cursorColor: Color = FluentTheme.colors.text.text.primary,
    content: @Composable (index: Int, item: T) -> Unit
) {
    EditableComboBox(
        state, items, itemText, onSelectionChange, onValueConfirmed, itemIndex = null,
        modifier, header, placeholder, disabled, compactItem, interaction, colorScheme,
        bottomLineColor, cursorColor, content
    )
}

/**
 * An editable combo box with an optional precomputed exact-match lookup.
 *
 * [itemIndex] should return the first matching index or null. It is only queried while
 * the popup is mounted. Out-of-range and stale matches are ignored. For a suspending
 * lookup, use [LazyEditableComboBox].
 */
@OptIn(ExperimentalFluentApi::class)
@Composable
fun <T> EditableComboBox(
    state: TextFieldState,
    items: List<T>,
    itemText: (index: Int, item: T) -> String,
    onSelectionChange: (index: Int, item: T) -> Unit,
    onValueConfirmed: (value: String) -> Unit,
    itemIndex: ((text: String) -> Int?)?,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    disabled: Boolean = false,
    compactItem: Boolean = false,
    interaction: MutableInteractionSource? = null,
    colorScheme: VisualStateScheme<ComboBoxColors> = ComboBoxDefaults.editableColors(),
    bottomLineColor: Color = FluentTheme.colors.fillAccent.default,
    cursorColor: Color = FluentTheme.colors.text.text.primary,
    content: @Composable (index: Int, item: T) -> Unit
) {
    EditableComboBoxHost(
        state = state,
        itemText = itemText,
        onSelectionChange = onSelectionChange,
        onValueConfirmed = onValueConfirmed,
        modifier = modifier,
        header = header,
        placeholder = placeholder,
        disabled = disabled,
        compactItem = compactItem,
        interaction = interaction,
        colorScheme = colorScheme,
        bottomLineColor = bottomLineColor,
        cursorColor = cursorColor,
    ) { onItemSelected ->
        val text = state.text.toString()
        val selectedIndex = if (itemIndex != null) {
            itemIndex(text)?.takeIf { it in items.indices && itemText(it, items[it]) == text }
        } else {
            rememberComboBoxMatch(items, itemText, text)
        }
        EditableComboBoxItems(
            items = items,
            selectedIndex = selectedIndex,
            onItemSelected = onItemSelected,
            content = content
        )
    }
}

// SnapshotStateList.toList() keeps the same immutable instance until the next edit.
// Using the list itself as a remember key compares every element up to that edit.
private class SnapshotListKey(private val values: List<*>) {
    override fun equals(other: Any?) = other is SnapshotListKey && values === other.values
    override fun hashCode() = values.size
}

@Composable
private fun <T, R> rememberLabelIndex(
    items: List<T>,
    itemText: (Int, T) -> String,
    count: Int,
    create: (List<T>) -> R
): R {
    // Keep an immutable view across yields, but preserve ordinary list semantics.
    // A live view such as asReversed() can change size without changing identity.
    val values = if (items is SnapshotStateList<T>) items.toList() else items
    val key = if (values === items) items else SnapshotListKey(values)
    return remember(key, itemText, count) { create(values) }
}

// Keep the index scoped to a mounted popup. A derived state tracks snapshot list
// mutations and label dependencies (including locale) independently of the query.
@Composable
internal fun <T> rememberComboBoxMatch(
    items: List<T>,
    itemText: (Int, T) -> String,
    text: String?
): Int? {
    val count = items.size
    if (count <= EagerPopupItemLimit) {
        if (text == null) return null
        return items.withIndex().firstOrNull { (i, item) -> itemText(i, item) == text }?.index
    }
    // Grow by powers of two. An early hit reads at most twice the required
    // prefix, and a subsequent miss consults only logarithmically many maps.
    val blocks = rememberLabelIndex(items, itemText, count) { values ->
        buildList {
            var start = 0
            while (start < count) {
                val from = start
                val length = minOf(maxOf(from, 1), count - from)
                add(derivedStateOf { labelBlock(values, itemText, from, length) })
                start = from + length
            }
        }
    }
    if (text == null) return null
    for (block in blocks) {
        block.value[text]?.let { return it }
    }
    return null
}

private fun <T> labelBlock(
    items: List<T>,
    itemText: (Int, T) -> String,
    start: Int,
    length: Int
): Map<String, Int> {
    // A previous block may be re-evaluated after a live view shrinks but before
    // the popup has recomposed with the new block boundaries.
    val available = minOf(length, items.size - start)
    if (available <= 0) return emptyMap()
    val iterator = items.listIterator(start)
    return buildLabelBlock(start, available, itemText) { iterator.next() }
}

private inline fun <T> buildLabelBlock(
    start: Int,
    length: Int,
    itemText: (Int, T) -> String,
    next: () -> T
): Map<String, Int> = buildMap(length) {
    repeat(length) { offset ->
        val index = start + offset
        val label = itemText(index, next())
        if (label !in this) put(label, index)
    }
}

/**
 * A lazy [EditableComboBox] for large data sets.
 *
 * Matching begins after [matchDebounceMillis] without text changes. New input cancels the
 * previous suspending lookup. When [itemIndex] is omitted, lookup is deferred to the popup
 * and cached in batches. A custom lookup must also return the first exact match.
 * Matches scroll into view while the popup is open. Scrolling manually while waiting
 * for the opening query preserves the user's position until the next query.
 *
 * @param T Type of each item in [items].
 * @param state State that owns the editable text and selection.
 * @param items Items made available to the lazy popup and fallback matcher.
 * @param itemText Converts an item to the text written to [state] and used to validate exact matches.
 * @param onSelectionChange Called with the selected index and item after a popup item is clicked.
 * @param onValueConfirmed Called with the current text when the user performs the Done keyboard
 * action. The popup is closed after the callback.
 * @param modifier Modifier applied to the component, including its optional header.
 * @param header Optional composable displayed above the text field.
 * @param placeholder Optional composable displayed while the text field is empty.
 * @param disabled Whether the control ignores user interaction and uses disabled colors.
 * @param compactItem Whether popup items use compact ListItem sizing.
 * @param interaction Optional interaction source used by the text field.
 * @param colorScheme Colors resolved for the control's current visual state.
 * @param bottomLineColor Color of the focused text field's bottom line.
 * @param cursorColor Color of the text cursor while the field is focused.
 * @param matchDebounceMillis Time without text changes before matching begins. It must be
 * non-negative; use `0` to match immediately.
 * @param itemIndex Optional suspending lookup for large or externally indexed data sets. It must
 * return the first index whose [itemText] exactly matches the supplied text, or `null` when no item
 * matches. A new text change cancels the previous lookup.
 * @param key Optional stable and unique key factory for lazy items.
 * @param contentType Factory describing the content type of each lazy item so compatible
 * compositions can be reused efficiently.
 * @param content Composable representation of a popup item. It receives the item's index and value.
 */
@OptIn(ExperimentalFluentApi::class)
@Composable
fun <T> LazyEditableComboBox(
    state: TextFieldState,
    items: List<T>,
    itemText: (index: Int, item: T) -> String,
    onSelectionChange: (index: Int, item: T) -> Unit,
    onValueConfirmed: (value: String) -> Unit,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    disabled: Boolean = false,
    compactItem: Boolean = false,
    interaction: MutableInteractionSource? = null,
    colorScheme: VisualStateScheme<ComboBoxColors> = ComboBoxDefaults.editableColors(),
    bottomLineColor: Color = FluentTheme.colors.fillAccent.default,
    cursorColor: Color = FluentTheme.colors.text.text.primary,
    matchDebounceMillis: Long = 1_200L,
    itemIndex: (suspend (text: String) -> Int?)? = null,
    key: ((index: Int, item: T) -> Any)? = null,
    contentType: (index: Int, item: T) -> Any? = DefaultComboBoxContentType,
    content: @Composable (index: Int, item: T) -> Unit
) {
    require(matchDebounceMillis >= 0) { "matchDebounceMillis must not be negative." }
    // Explicit lookups may fetch external data. Preserve their existing debounce
    // and cancellation behavior even when the field is closed.
    val selectedIndex = if (itemIndex != null) {
        rememberLazyEditableSelectedIndex(state, items, itemText, itemIndex, matchDebounceMillis)
    } else null
    // Let the debounce period elapse while the field is closed, without resolving
    // a single label. Opening a settled field must not start another 1.2 s delay.
    val query = if (itemIndex == null && matchDebounceMillis > 0) {
        rememberDebouncedQuery(state, matchDebounceMillis)
    } else null

    EditableComboBoxHost(
        state = state,
        itemText = itemText,
        onSelectionChange = onSelectionChange,
        onValueConfirmed = onValueConfirmed,
        modifier = modifier,
        header = header,
        placeholder = placeholder,
        disabled = disabled,
        compactItem = compactItem,
        interaction = interaction,
        colorScheme = colorScheme,
        bottomLineColor = bottomLineColor,
        cursorColor = cursorColor,
    ) { onItemSelected ->
        val match = if (itemIndex == null) {
            val text = if (query == null) state.text.toString() else query.value
            rememberLazyComboBoxMatch(items, itemText, text)
        } else selectedIndex
        LazyEditableComboBoxItems(
            items = items,
            selectedIndex = match?.takeIf(items.indices::contains),
            asyncField = if (itemIndex != null || query != null || items.size > LabelBatchSize) state else null,
            key = key,
            contentType = contentType,
            onItemSelected = onItemSelected,
            content = content
        )
    }
}

@Composable
private fun rememberDebouncedQuery(state: TextFieldState, debounceMillis: Long): State<String?> {
    val query = remember(state, debounceMillis) { mutableStateOf<String?>(null) }
    LaunchedEffect(state, debounceMillis) {
        snapshotFlow { state.text.toString() }.collectLatest { text ->
            query.value = null
            delay(debounceMillis)
            query.value = text
        }
    }
    return query
}

private const val LabelBatchSize = 256

// Only initialize batches up to the first hit. This bounds the synchronous work
// for a lazy field and keeps label callbacks on their original UI dispatcher.
@Composable
internal fun <T> rememberLazyComboBoxMatch(
    items: List<T>,
    itemText: (Int, T) -> String,
    text: String?
): Int? {
    val count = items.size
    if (count <= LabelBatchSize) return rememberComboBoxMatch(items, itemText, text)
    val scope = rememberCoroutineScope()
    val index = rememberLabelIndex(items, itemText, count) { values ->
        LazyLabelIndex(values, itemText, count, scope)
    }
    DisposableEffect(index) {
        index.observer.start()
        onDispose {
            index.observer.stop()
            index.observer.clear()
        }
    }
    if (text == null) return null
    val revision = index.revision ?: return null
    for (i in 0 until index.size) {
        val labels = index.cached(i)
        if (labels == null) {
            LaunchedEffect(index, text, revision) { index.search(text, i, revision) }
            return null
        }
        labels[text]?.let { return it }
    }
    return null
}

// Allocate states only for the prefix that has actually been searched. Split the first
// 256 labels at 1 and 32 so common initial selections need only a small prefix.
private class LazyLabelIndex<T>(
    private val items: List<T>,
    private val itemText: (Int, T) -> String,
    private val count: Int,
    scope: CoroutineScope
) {
    private class Block {
        var labels: Map<String, Int>? = null
    }

    private val blocks = mutableListOf<Block>()
    val size = 3 + (count - 1) / LabelBatchSize
    var revision by mutableStateOf<Any?>(Any())
        private set

    // Observing derived label maps in composition would rebuild every stale block
    // synchronously on e.g. a locale change. Mark only affected blocks as missing
    // and let the same cancellable search handle both cold and invalidated labels.
    private val invalidate: (Block) -> Unit = { it.labels = null }
    val observer = SnapshotStateObserver { notify ->
        // The apply notification may arrive off the UI dispatcher. Suppress
        // cached hits until that dispatcher has invalidated the affected maps.
        revision = null
        scope.launch {
            notify()
            revision = Any()
        }
    }

    fun cached(i: Int): Map<String, Int>? = blocks.getOrNull(i)?.labels

    private fun start(i: Int) = when (i) {
        0 -> 0
        1 -> 1
        2 -> EagerPopupItemLimit
        else -> (i - 2) * LabelBatchSize
    }

    suspend fun search(text: String, fromBlock: Int, expectedRevision: Any) {
        // Repeated listIterator(start) seeks on a linked list make a miss quadratic.
        // Share the cursor only across consecutive misses within this search.
        var cursor: ListIterator<T>? = null
        var reusable = items !is RandomAccess
        for (i in fromBlock until size) {
            if (revision !== expectedRevision) return
            if (i == blocks.size) blocks.add(Block())
            val block = blocks[i]
            val missing = block.labels == null
            if (missing) {
                val from = start(i)
                val until = if (i == size - 1) count else start(i + 1)
                observer.observeReads(block, invalidate) {
                    // Observe live views in every batch, even when reusing a cursor.
                    if (items.size != count) return@observeReads
                    val previous = cursor
                    // A live view may read its backing snapshot only when opening
                    // the iterator. In that case every block needs its own read.
                    val iterator = previous ?: if (reusable) {
                        Snapshot.observe(readObserver = { reusable = false }) { items.listIterator(from) }
                    } else items.listIterator(from)
                    if (reusable) cursor = iterator
                    block.labels = buildLabelBlock(from, until - from, itemText) {
                        try {
                            iterator.next()
                        } catch (e: ConcurrentModificationException) {
                            // A structural edit between yields can preserve the size.
                            if (previous == null) throw e
                            return@observeReads
                        }
                    }
                }
                if (block.labels == null) {
                    // Never publish a mix of the old and new contents. A size
                    // change will create a new index on the next composition.
                    if (items.size == count && revision === expectedRevision) {
                        observer.clear()
                        blocks.clear()
                        revision = Any()
                    }
                    return
                }
            } else cursor = null
            if (text in checkNotNull(block.labels) || i == size - 1) break
            // Even if the last part of the first 256 labels was cached, an
            // earlier part may have been rebuilt in this same dispatch.
            if (i == 2 || (i > 2 && missing)) yield()
        }
        // Publish once so a long miss does not recompose the popup after every yield.
        if (revision === expectedRevision) revision = Any()
    }
}

@Composable
private fun <T> rememberLazyEditableSelectedIndex(
    state: TextFieldState,
    items: List<T>,
    itemText: (index: Int, item: T) -> String,
    itemIndex: suspend (text: String) -> Int?,
    matchDebounceMillis: Long
): Int? {
    var selectedIndex by remember(state, items) { mutableStateOf<Int?>(null) }
    val currentItemText by rememberUpdatedState(itemText)
    val currentItemIndex by rememberUpdatedState(itemIndex)

    LaunchedEffect(state, items, matchDebounceMillis) {
        snapshotFlow { state.text.toString() }.collectLatest { text ->
            selectedIndex = null
            if (matchDebounceMillis > 0) delay(matchDebounceMillis)

            val candidate = currentItemIndex(text)
            selectedIndex = candidate?.takeIf { index ->
                index in items.indices && currentItemText(index, items[index]) == text
            }
        }
    }

    return selectedIndex
}

@OptIn(ExperimentalFluentApi::class)
@Composable
private fun <T> EditableComboBoxHost(
    state: TextFieldState,
    itemText: (index: Int, item: T) -> String,
    onSelectionChange: (index: Int, item: T) -> Unit,
    onValueConfirmed: (value: String) -> Unit,
    modifier: Modifier,
    header: (@Composable () -> Unit)?,
    placeholder: (@Composable () -> Unit)?,
    disabled: Boolean,
    compactItem: Boolean,
    interaction: MutableInteractionSource?,
    colorScheme: VisualStateScheme<ComboBoxColors>,
    bottomLineColor: Color,
    cursorColor: Color,
    popupContent: @Composable (
        onItemSelected: (index: Int, item: T) -> Unit
    ) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var isFocused by remember { mutableStateOf(false) }

    val flyoutAnchorScope = rememberFlyoutAnchorScope(
        flyoutDefaultPadding + ComboBoxPopupContentPadding * 2
    )
    val density = LocalDensity.current
    val popupPositionProvider = remember(density) {
        EditableComboBoxPopupPositionProvider(density)
    }

    ComboBoxLayout(
        modifier = modifier,
        header = header,
        compactItem = compactItem,
        colorScheme = colorScheme,
        disabled = disabled,
        focusedFirst = true,
        showPlaceholder = false,
        interaction = interaction,
        popup = {
            EditableComboBoxPopup(
                expanded = expanded,
                positionProvider = popupPositionProvider,
                modifier = with(flyoutAnchorScope) { Modifier.flyoutSize(matchAnchorWidth = true) },
                onDismissRequest = { expanded = false },
            ) {
                popupContent { index, item ->
                    state.setTextAndPlaceCursorAtEnd(itemText(index, item))
                    onSelectionChange(index, item)
                    expanded = false
                }
            }
        },
        field = { _, interaction ->
            EditableComboBoxField(
                interaction = interaction,
                state = state,
                modifier = Modifier,
                disabled = disabled,
                flyoutAnchorScope = flyoutAnchorScope,
                onValueConfirmed = onValueConfirmed,
                isFocused = isFocused,
                onFocusedChanged = { isFocused = it },
                expanded = expanded,
                onExpandedChanged = { expanded = it },
                popupPositionProvider = popupPositionProvider,
                placeholder = placeholder,
                colorScheme = colorScheme,
                bottomLineColor = bottomLineColor,
                cursorColor = cursorColor,
            )
        }
    )

    LaunchedEffect(isFocused) {
        if (isFocused) {
            withFrameNanos { }
            state.edit { selectAll() }
        }
    }
}

@Composable
private fun <T> EditableComboBoxItems(
    items: List<T>,
    selectedIndex: Int?,
    onItemSelected: (index: Int, item: T) -> Unit,
    content: @Composable (index: Int, item: T) -> Unit
) {
    if (items.size > EagerPopupItemLimit) {
        LazyEditableComboBoxItems(
            items = items,
            selectedIndex = selectedIndex,
            key = null,
            contentType = DefaultComboBoxContentType,
            onItemSelected = onItemSelected,
            content = content
        )
        return
    }
    val scrollState = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .scrollbar(scrollState, Orientation.Vertical)
            .verticalScroll(scrollState)
    ) {
        items.fastForEachIndexed { index, item ->
            ComboBoxItem(
                selected = index == selectedIndex,
                onSelectedChanged = { onItemSelected(index, item) },
                text = { content(index, item) }
            )
        }
    }
}

@Composable
private fun <T> LazyEditableComboBoxItems(
    items: List<T>,
    selectedIndex: Int?,
    asyncField: TextFieldState? = null,
    key: ((index: Int, item: T) -> Any)?,
    contentType: (index: Int, item: T) -> Any?,
    onItemSelected: (index: Int, item: T) -> Unit,
    content: @Composable (index: Int, item: T) -> Unit
) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex ?: 0)
    PositionEditableSelection(listState, selectedIndex, asyncField)

    LazyComboBoxItems(
        items = items,
        selectedIndex = selectedIndex,
        listState = listState,
        key = key,
        contentType = contentType,
        onItemSelected = onItemSelected,
        modifier = Modifier.fillMaxWidth(),
        content = content
    )
}

// A delayed first result should behave like an index known at popup creation.
// Never pull the viewport back if the user scrolled while waiting for it.
@Composable
internal fun PositionEditableSelection(
    listState: LazyListState,
    selectedIndex: Int?,
    asyncField: TextFieldState? = null
) {
    var openingQuery by remember(listState, asyncField) {
        mutableStateOf(if (selectedIndex == null) asyncField?.text?.toString() else null)
    }
    LaunchedEffect(selectedIndex, listState, asyncField) {
        val opening = openingQuery
        if (selectedIndex == null) {
            if (opening != null && asyncField != null) {
                // Editing away and then back is a new request, even if the text matches.
                snapshotFlow { asyncField.text.toString() }.first { it != opening }
                openingQuery = null
            }
            return@LaunchedEffect
        }
        val index = selectedIndex
        val initial = opening != null && opening == asyncField?.text?.toString()
        openingQuery = null
        if (initial && (listState.isScrollInProgress || listState.firstVisibleItemIndex != 0 ||
                listState.firstVisibleItemScrollOffset != 0)
        ) return@LaunchedEffect

        val layout = listState.layoutInfo
        val rows = layout.visibleItemsInfo
        val row = rows.firstOrNull { it.index == index }
        if (row != null && row.offset >= layout.viewportStartOffset &&
            row.offset + row.size <= layout.viewportEndOffset
        ) return@LaunchedEffect

        val distance = kotlin.math.abs(index - listState.firstVisibleItemIndex)
        if (initial || distance > rows.size * 2) listState.scrollToItem(index)
        else listState.animateScrollToItem(index)
    }
}

@Composable
internal fun EditableComboBoxDropDownIcon(
    iconInteraction: MutableInteractionSource,
    enabled: Boolean,
    onClick: () -> Unit
) {
    TextBoxButtonWithInteractions(iconInteraction, enabled, onClick) {
        AnimatedDropDownIcon(it.isPressed)
    }
}

@Composable
internal fun EditableComboBoxPopup(
    expanded: Boolean,
    positionProvider: EditableComboBoxPopupPositionProvider,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    if (!expanded) return
    ComboBoxPopupSurface(
        positionProvider = positionProvider,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        shape = AutoSuggestBoxDefaults.suggestFlyoutShape(positionProvider.targetPlacement)
    ) { content() }
}

@Stable
internal class EditableComboBoxPopupPositionProvider(
    density: Density
) : ComboBoxPositionProvider(density) {
    private val windowPadding = with(density) { flyoutDefaultPadding.roundToPx() }

    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val availableAbove = (anchorBounds.top - windowPadding).coerceAtLeast(0)
        val availableBelow = (windowSize.height - windowPadding - anchorBounds.bottom).coerceAtLeast(0)
        val placeBelow = popupContentSize.height <= availableBelow || availableBelow >= availableAbove

        val minX = windowPadding.coerceAtMost((windowSize.width - popupContentSize.width).coerceAtLeast(0))
        val maxX = (windowSize.width - windowPadding - popupContentSize.width).coerceAtLeast(minX)
        val popupX = anchorBounds.left.coerceIn(minX, maxX)
        val minY = windowPadding.coerceAtMost((windowSize.height - popupContentSize.height).coerceAtLeast(0))
        val maxY = (windowSize.height - windowPadding - popupContentSize.height).coerceAtLeast(minY)
        val idealY = if (placeBelow) anchorBounds.bottom else anchorBounds.top - popupContentSize.height
        val popupY = idealY.coerceIn(minY, maxY)

        revealOriginY = anchorBounds.center.y - popupY
        targetPlacement = if (placeBelow) {
            FlyoutPlacement.BottomAlignedStart
        } else {
            FlyoutPlacement.TopAlignedStart
        }
        applyAnimation = true
        return IntOffset(popupX, popupY)
    }
}

private val ComboBoxMinWidth = 128.dp
