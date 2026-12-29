package io.github.composefluent.component

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.FluentTheme
import io.github.composefluent.layout.overflow.OverflowActionScope
import io.github.composefluent.scheme.VisualState
import io.github.composefluent.scheme.VisualStateScheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * A container for a menu flyout that displays a flyout next to the content, allowing for
 * interactive menu-like behavior.
 *
 * @param flyout The composable content to be displayed within the flyout. This content is
 *   scoped to a [MenuFlyoutContainerScope] for menu-specific features.
 * @param modifier The modifier to be applied to the container.
 * @param initialVisible Determines if the flyout is visible initially. Defaults to `false`.
 * @param placement Specifies the desired placement of the flyout relative to its anchor.
 *   Defaults to `FlyoutPlacement.Auto`.
 * @param adaptivePlacement If true, the placement of the flyout will be adjusted to fit within
 *   the available space. Defaults to `false`.
 * @param onKeyEvent An optional callback for handling key events within the flyout. If not
 *   null, this callback will be invoked for key events, and if it returns `true`, the event
 *   will be considered consumed.
 * @param onPreviewKeyEvent An optional callback for previewing key events within the flyout.
 *   If not null, this callback will be invoked before the key event is dispatched, and if it
 *   returns `true`, the event will be considered consumed.
 * @param content The composable content that acts as the anchor for the flyout. This content
 *   is scoped to a [FlyoutContainerScope].
 */
@Composable
fun MenuFlyoutContainer(
    flyout: @Composable MenuFlyoutContainerScope.() -> Unit,
    modifier: Modifier = Modifier,
    initialVisible: Boolean = false,
    placement: FlyoutPlacement = FlyoutPlacement.Auto,
    adaptivePlacement: Boolean = false,
    onKeyEvent: ((keyEvent: KeyEvent) -> Boolean)? = null,
    onPreviewKeyEvent: ((keyEvent: KeyEvent) -> Boolean)? = null,
    content: @Composable FlyoutContainerScope.() -> Unit
) {
    BasicFlyoutContainer(
        flyout = {
            MenuFlyout(
                visible = isFlyoutVisible,
                onDismissRequest = { isFlyoutVisible = false },
                placement = placement,
                adaptivePlacement = adaptivePlacement,
                content = { flyout(rememberMenuContainerScope(this@BasicFlyoutContainer)) },
                onKeyEvent = onKeyEvent,
                onPreviewKeyEvent = onPreviewKeyEvent
            )
        },
        content = content,
        modifier = modifier,
        initialVisible = initialVisible
    )
}

/**
 * A composable function that creates a menu flyout.
 *
 * A menu flyout is a transient UI that can be used to display a list of commands or options.
 *
 * @param visible Whether the menu flyout is visible.
 * @param onDismissRequest Called when the user attempts to dismiss the menu flyout.
 * @param modifier The [Modifier] to be applied to the menu flyout.
 * @param placement The preferred placement of the menu flyout relative to its anchor. Defaults to [FlyoutPlacement.Auto].
 * @param adaptivePlacement Whether the placement of the flyout should be adapted to fit within the available space.
 *   Defaults to false.
 * @param shape The shape of the menu flyout. Defaults to [FluentTheme.shapes.overlay].
 * @param onKeyEvent Optional callback invoked when a key event is received by this flyout.
 *   Returns true if the event was handled, false otherwise.
 * @param onPreviewKeyEvent Optional callback invoked when a key event is received by this flyout, before it is dispatched to
 *   children. Returns true if the event was handled, false otherwise.
 * @param content The content of the menu flyout.
 */
@Composable
fun MenuFlyout(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    placement: FlyoutPlacement = FlyoutPlacement.Auto,
    adaptivePlacement: Boolean = false,
    shape: Shape = FluentTheme.shapes.overlay,
    onKeyEvent: ((keyEvent: KeyEvent) -> Boolean)? = null,
    onPreviewKeyEvent: ((keyEvent: KeyEvent) -> Boolean)? = null,
    content: @Composable MenuFlyoutScope.() -> Unit
) {
    MenuFlyout(
        visible = visible,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        shape = shape,
        positionProvider = rememberFlyoutPositionProvider(
            placement,
            adaptivePlacement = adaptivePlacement
        ),
        content = content,
        onKeyEvent = onKeyEvent,
        onPreviewKeyEvent = onPreviewKeyEvent
    )
}

/**
 * A menu for large data sets. Rows are composed on demand and the menu can grow
 * to fit wider rows encountered during scrolling. For column alignment across
 * every item, use [MenuFlyout].
 */
@ExperimentalFluentApi
@Composable
fun LazyMenuFlyout(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    itemCount: Int,
    modifier: Modifier = Modifier,
    placement: FlyoutPlacement = FlyoutPlacement.Auto,
    adaptivePlacement: Boolean = false,
    shape: Shape = FluentTheme.shapes.overlay,
    onKeyEvent: ((keyEvent: KeyEvent) -> Boolean)? = null,
    onPreviewKeyEvent: ((keyEvent: KeyEvent) -> Boolean)? = null,
    key: ((Int) -> Any)? = null,
    contentType: (Int) -> Any? = { null },
    content: @Composable MenuFlyoutScope.(index: Int) -> Unit
) {
    MenuFlyoutSurface(
        visible, onDismissRequest, modifier, shape,
        rememberFlyoutPositionProvider(placement, adaptivePlacement = adaptivePlacement),
        false, onKeyEvent, onPreviewKeyEvent
    ) {
        val scope = remember { MenuFlyoutScopeImpl() }
        LazyPopupItems(itemCount, key, contentType) { scope.content(it) }
    }
}

@Composable
internal fun MenuFlyout(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = FluentTheme.shapes.overlay,
    positionProvider: FlyoutPositionProvider = rememberFlyoutPositionProvider(),
    isSubmenu: Boolean = false,
    onKeyEvent: ((KeyEvent) -> Boolean)? = null,
    onPreviewKeyEvent: ((KeyEvent) -> Boolean)? = null,
    overflowItems: OverflowActionScope? = null,
    content: (@Composable MenuFlyoutScope.() -> Unit)?
) {
    MenuFlyoutSurface(
        visible, onDismissRequest, modifier, shape, positionProvider, isSubmenu,
        onKeyEvent, onPreviewKeyEvent
    ) {
        if (overflowItems != null && overflowItems.overflowItemCount > EagerPopupItemLimit) {
            overflowItems.LazyOverflowItems(footer = if (content == null) null else {
                { MenuFlyoutColumn(Modifier, content) }
            })
        } else {
            ScrollableMenuFlyoutColumn {
                overflowItems?.run { repeat(overflowItemCount) { overflowItem(it) } }
                content?.invoke(this)
            }
        }
    }
}

@Composable
internal fun ScrollableMenuFlyoutColumn(content: @Composable MenuFlyoutScope.() -> Unit) {
    val state = rememberScrollState()
    MenuFlyoutColumn(
        modifier = Modifier.scrollbar(state, orientation = Orientation.Vertical).verticalScroll(state),
        content = content
    )
}

@Composable
internal fun MenuFlyoutSurface(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier,
    shape: Shape,
    positionProvider: FlyoutPositionProvider,
    isSubmenu: Boolean,
    onKeyEvent: ((KeyEvent) -> Boolean)?,
    onPreviewKeyEvent: ((KeyEvent) -> Boolean)?,
    content: @Composable () -> Unit
) {
    BasicFlyout(
        visible = visible,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        motion = if (isSubmenu) FlyoutMotion.Submenu else FlyoutMotion.Menu,
        shape = shape,
        positionProvider = positionProvider,
        contentPadding = PaddingValues(vertical = 3.dp),
        onKeyEvent = onKeyEvent,
        onPreviewKeyEvent = onPreviewKeyEvent,
        focusable = false,
        content = content
    )
}

/**
 * A separator for a [MenuFlyout].
 *
 * Separators help group related menu items, making the menu easier to scan.
 *
 * @param modifier The [Modifier] to be applied to this separator.
 */
@Composable
fun MenuFlyoutSeparator(modifier: Modifier = Modifier) {
    ListItemSeparator(modifier)
}

/**
 * Creates a selectable item within a [MenuFlyout].
 *
 * This composable represents a single item in the menu that can be selected.
 * It allows for customization of the item's appearance, including text, icon,
 * trailing content, colors, and interaction behavior.
 *
 * @param selected Indicates whether the item is currently selected.
 * @param onSelectedChanged Callback invoked when the selected state of the item changes.
 *   It receives the new selected state as a parameter.
 * @param text The content of the menu item, typically a text label.
 * @param modifier Modifier to be applied to the menu item.
 * @param icon Optional icon to display alongside the text.
 * @param trailing Optional content to display at the end of the item, after the text.
 * @param interaction Optional [MutableInteractionSource] to observe and control the item's interactions.
 * @param enabled Controls whether the item is enabled or disabled.
 * @param selectionType The type of selection behavior for the item.
 *   See [ListItemSelectionType] for available options.
 * @param colors The colors used to represent the different states of the item.
 *   Defaults to [ListItemDefaults.selectedListItemColors] when selected,
 *   or [ListItemDefaults.defaultListItemColors] otherwise.
 */
@Composable
fun MenuFlyoutScope.MenuFlyoutItem(
    selected: Boolean,
    onSelectedChanged: (Boolean) -> Unit,
    text: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    icon: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    interaction: MutableInteractionSource? = null,
    enabled: Boolean = true,
    selectionType: ListItemSelectionType = ListItemSelectionType.Standard,
    colors: VisualStateScheme<ListItemColor> = if (selected) {
        ListItemDefaults.selectedListItemColors()
    } else {
        ListItemDefaults.defaultListItemColors()
    }
) {
    val actualInteraction = interaction ?: remember { MutableInteractionSource() }
    MenuRow(
        onClick = { onSelectedChanged(!selected) },
        onHoverEnter = leafHoverHandler(actualInteraction),
        selected = selected,
        selectionType = selectionType,
        icon = icon,
        text = text,
        modifier = modifier,
        trailing = trailing,
        interaction = actualInteraction,
        enabled = enabled,
        colors = colors
    )
}

/**
 * Represents an item within a [MenuFlyout].
 *
 * @param onClick The callback to be invoked when the item is clicked.
 * @param text The composable function that provides the text content of the item.
 * @param modifier The modifier to be applied to the item.
 * @param icon The composable function that provides the leading icon of the item.
 * @param trailing The composable function that provides the trailing content of the item.
 * @param interaction The [MutableInteractionSource] representing the stream of interactions for this item.
 * @param enabled Whether the item is enabled or not.
 * @param colors The color scheme for this item, default is [ListItemDefaults.defaultListItemColors].
 */
@Composable
fun MenuFlyoutScope.MenuFlyoutItem(
    onClick: () -> Unit,
    text: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    icon: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    interaction: MutableInteractionSource? = null,
    enabled: Boolean = true,
    colors: VisualStateScheme<ListItemColor> = ListItemDefaults.defaultListItemColors()
) {
    val actualInteraction = interaction ?: remember { MutableInteractionSource() }
    MenuRow(
        onClick = onClick,
        onHoverEnter = leafHoverHandler(actualInteraction),
        icon = icon,
        text = text,
        modifier = modifier,
        trailing = trailing,
        interaction = actualInteraction,
        enabled = enabled,
        colors = colors
    )
}

/**
 * A menu flyout item that can expand to show a sub-menu.
 *
 * @param items The content of the sub-menu.
 * @param text The text content of the menu item.
 * @param modifier The modifier to apply to the menu item.
 * @param icon The icon to display in the menu item.
 * @param interaction The interaction source for the menu item.
 * @param enabled Whether the menu item is enabled.
 * @param colors The colors to use for the menu item.
 */
@Composable
fun MenuFlyoutScope.MenuFlyoutItem(
    items: @Composable MenuFlyoutScope.() -> Unit,
    text: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    icon: (@Composable () -> Unit)? = null,
    interaction: MutableInteractionSource? = null,
    enabled: Boolean = true,
    colors: VisualStateScheme<ListItemColor> = ListItemDefaults.defaultListItemColors(),
) {
    BasicFlyoutContainer(
        flyout = {
            MenuFlyout(
                visible = isFlyoutVisible,
                onDismissRequest = { isFlyoutVisible = false },
                positionProvider = rememberSubMenuFlyoutPositionProvider(),
                isSubmenu = true,
                content = items
            )
        },
        initialVisible = false
    ) {
        val interactionSource = interaction ?: remember { MutableInteractionSource() }
        // WinUI's SubMenuOpened state keeps the hover fill while the pointer is in a child.
        val itemColors = if (isFlyoutVisible) VisualStateScheme { state ->
            colors.schemeFor(when (state) {
                VisualState.Default, VisualState.Focused -> VisualState.Hovered
                else -> state
            })
        } else colors
        this@MenuFlyoutItem.MenuRow(
            onClick = { isFlyoutVisible = !isFlyoutVisible },
            icon = icon,
            text = text,
            trailing = {
                // A plain ListItem measures its trailing slot before its weighted label.
                if ((this@MenuFlyoutItem as? MenuColumnOwner)?.columns == null) {
                    ListItemDefaults.CascadingIcon()
                } else Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    ListItemDefaults.CascadingIcon()
                }
            },
            modifier = modifier,
            interaction = interactionSource,
            enabled = enabled,
            colors = itemColors
        )

        registerHoveredMenuItem(interactionSource) {
            isFlyoutVisible = it
        }
    }
}

internal interface MenuColumnOwner {
    val columns: MenuColumns?
    val onLeafHover: (() -> Unit)?
}

@Composable
private fun MenuFlyoutScope.leafHoverHandler(interaction: MutableInteractionSource): (() -> Unit)? {
    val handler = (this as? MenuColumnOwner)?.onLeafHover
    // Custom scopes own registration and may have additional hover behavior.
    if (handler == null) registerHoveredMenuItem(interaction, noSubmenu)
    return handler
}

@Composable
private fun MenuFlyoutScope.MenuRow(
    onClick: () -> Unit,
    text: @Composable () -> Unit,
    modifier: Modifier,
    icon: (@Composable () -> Unit)?,
    trailing: (@Composable () -> Unit)?,
    interaction: MutableInteractionSource,
    enabled: Boolean,
    colors: VisualStateScheme<ListItemColor>,
    selected: Boolean = false,
    selectionType: ListItemSelectionType? = null,
    onHoverEnter: (() -> Unit)? = null
) {
    val columns = (this as? MenuColumnOwner)?.columns
    val indicator: (@Composable () -> Unit)? = if (selectionType == ListItemSelectionType.Standard) {
        { ListItemIndicator(selected, enabled) }
    } else null
    val selection: (@Composable () -> Unit)? = when (selectionType) {
        ListItemSelectionType.Check -> { { if (selected) ListItemDefaults.CheckIcon() } }
        ListItemSelectionType.Radio -> { { if (selected) ListItemDefaults.RadioIcon() } }
        else -> null
    }
    if (columns == null) {
        ListItemWithHover(
            onClick, text, modifier, selection, indicator, icon, trailing, interaction, enabled, colors, onHoverEnter
        )
        return
    }
    ListItemSurface(
        modifier.menuRowInset(), onClick, indicator, interaction, enabled, colors, onHoverEnter
    ) { rowModifier, color ->
        MenuItemRow(columns, rowModifier, selection, icon, text, trailing, color)
    }
}

private val noSubmenu: (Boolean) -> Unit = {}

internal class MenuFlyoutScopeImpl(
    override val columns: MenuColumns? = null
) : MenuFlyoutScope, MenuColumnOwner {
    // Only the previous parent needs to react when the pointer enters another row.
    private var active: ((Boolean) -> Unit)? = null
    override val onLeafHover: () -> Unit = {
        active?.invoke(false)
        active = null
    }

    @Composable
    override fun registerHoveredMenuItem(
        interaction: MutableInteractionSource,
        onDelayedHoveredChanged: (hovered: Boolean) -> Unit
    ) {
        val callback = rememberUpdatedState(onDelayedHoveredChanged)
        LaunchedEffect(this, interaction) {
            val notify: (Boolean) -> Unit = { callback.value(it) }
            var pending: Job? = null
            try {
                interaction.interactions.collect { event ->
                    when (event) {
                        is HoverInteraction.Enter -> {
                            if (active !== notify) active?.invoke(false)
                            active = notify
                            pending?.cancel()
                            if (callback.value === noSubmenu) return@collect
                            pending = launch {
                                delay(250)
                                if (active === notify) notify(true)
                            }
                        }
                        is HoverInteraction.Exit -> pending?.cancel()
                    }
                }
            } finally {
                if (active === notify) active = null
            }
        }
    }
}

@Deprecated(
    message = "use ListItemColorScheme instead",
    replaceWith = ReplaceWith(
        expression = "ListItemColorScheme",
        imports = arrayOf("io.github.composefluent.component.ListItemColorScheme")
    )
)
typealias MenuColors = ListItemColorScheme

@Deprecated(
    message = "use ListItemColor instead",
    replaceWith = ReplaceWith(
        "ListItemColor",
        imports = arrayOf("io.github.composefluent.component.ListItemColor")
    )
)
typealias MenuColor = ListItemColor

/**
 * Scope for the content of a [MenuFlyout].
 *
 * This scope provides functions to register menu items that need to track their hover state,
 * which is useful for managing the display of submenus or highlighting items.
 */
interface MenuFlyoutScope {

    /**
     * Registers a menu item to track its hovered state with a delay.
     *
     * This function uses a [MutableInteractionSource] to monitor the hovered state of a menu item.
     * It introduces a delay before considering the item as truly hovered to avoid flickering
     * when the user's mouse briefly passes over the item.
     *
     * @param interaction The [MutableInteractionSource] associated with the menu item to track.
     * @param onDelayedHoveredChanged A callback that is invoked when the delayed hovered state of the item changes.
     *        The `hovered` parameter indicates whether the item is considered hovered after the delay.
     */
    @Composable
    fun registerHoveredMenuItem(
        interaction: MutableInteractionSource,
        onDelayedHoveredChanged: (hovered: Boolean) -> Unit
    )
}

/**
 * Scope for the content of a [MenuFlyoutContainer].
 *
 * Inherits from [MenuFlyoutScope] and [FlyoutContainerScope], providing functionalities
 * for both menu items and container-level flyout operations.
 */
interface MenuFlyoutContainerScope : MenuFlyoutScope, FlyoutContainerScope

@Composable
internal fun MenuFlyoutScope.rememberMenuContainerScope(container: FlyoutContainerScope): MenuFlyoutContainerScope =
    remember(container, this) { MenuFlyoutContainerScopeImpl(container, this) }

private class MenuFlyoutContainerScopeImpl(
    flyoutScope: FlyoutContainerScope,
    menuFlyoutScope: MenuFlyoutScope
) : MenuFlyoutContainerScope, FlyoutContainerScope by flyoutScope,
    MenuFlyoutScope by menuFlyoutScope, MenuColumnOwner {
    override val columns = (menuFlyoutScope as? MenuColumnOwner)?.columns
    override val onLeafHover = (menuFlyoutScope as? MenuColumnOwner)?.onLeafHover
}

@Composable
internal fun rememberSubMenuFlyoutPositionProvider(
    initialPlacement: FlyoutPlacement = FlyoutPlacement.Auto,
    paddingToAnchor: PaddingValues = PaddingValues(vertical = flyoutDefaultPadding)
): SubMenuFlyoutPositionProvider {
    val density = LocalDensity.current
    return remember(initialPlacement, density, paddingToAnchor) {
        SubMenuFlyoutPositionProvider(density, initialPlacement, paddingToAnchor)
    }
}

@Stable
internal class SubMenuFlyoutPositionProvider(
    density: Density,
    initialPlacement: FlyoutPlacement,
    paddingToAnchor: PaddingValues,
) : FlyoutPositionProvider(density, initialPlacement, paddingToAnchor) {
    // Add both 1 dp menu borders to the 4 dp content overlap.
    private val overlap = with(density) { 6.dp.roundToPx() }

    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        // WinUI CascadingMenuHelper overlaps the parent item on either opening side.
        // Inset before choosing a side so the fit check uses the same overlap.
        val inset = minOf(overlap, anchorBounds.width / 2)
        val anchor = anchorBounds.copy(left = anchorBounds.left + inset, right = anchorBounds.right - inset)
        return super.calculatePosition(anchor, windowSize, layoutDirection, popupContentSize)
    }

    override fun Density.calculateTargetPlacement(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: Size
    ): Pair<HorizontalPlacement, VerticalPlacement> {
        return calculatePlacementByHorizontal(
            anchorBounds,
            windowSize,
            layoutDirection,
            popupContentSize
        )
    }
}
