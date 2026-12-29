package io.github.composefluent.component

import androidx.compose.animation.*
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.translate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import io.github.composefluent.background.shadowOutsets
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.ObserverModifierNode
import androidx.compose.ui.node.invalidateMeasurement
import androidx.compose.ui.node.observeReads
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.FluentTheme
import io.github.composefluent.LocalAcrylicPopupEnabled
import io.github.composefluent.LocalWindowAcrylicContainer
import io.github.composefluent.animation.FluentDuration
import io.github.composefluent.animation.FluentEasing
import io.github.composefluent.background.MaterialContainerScope
import io.github.composefluent.background.MaterialDefaults
import io.github.composefluent.background.Material
import io.github.composefluent.background.BackgroundSizing
import io.github.composefluent.background.ElevationDefaults
import io.github.composefluent.background.elevation
import io.github.composefluent.background.Layer
import io.github.composefluent.background.LayerContent
import io.github.composefluent.background.layer
import io.github.composefluent.background.InnerBorderShape

/**
 * A container composable that displays a flyout and its content.
 *
 * The [FlyoutContainer] manages the visibility and placement of a flyout, while also providing a
 * [FlyoutContainerScope] for defining the flyout and the main content.
 *
 * @param flyout A composable lambda representing the content of the flyout.
 *               It has access to the [FlyoutContainerScope].
 * @param modifier The modifier to be applied to the container.
 * @param initialVisible The initial visibility state of the flyout. Defaults to `false`.
 * @param placement The placement strategy for the flyout. Defaults to [FlyoutPlacement.Auto].
 * @param adaptivePlacement If `true`, the flyout will try to adapt to the available space.
 *                          Defaults to `false`.
 * @param onKeyEvent An optional callback invoked when a key event is dispatched to the flyout.
 *                   If not null, it will be focusable.
 * @param onPreviewKeyEvent An optional callback invoked when a key event is dispatched to the flyout
 *                          before it is dispatched to any focused view. If not null, it will be
 *                          focusable.
 * @param focusable Determines whether the flyout is focusable. Setting to false allows user to interact
 * with the outside area of the flyout. Defaults to `true`.
 * @param content A composable lambda representing the main content within the container.
 *                It also has access to the [FlyoutContainerScope].
 */
@Composable
fun FlyoutContainer(
    flyout: @Composable FlyoutContainerScope.() -> Unit,
    modifier: Modifier = Modifier,
    initialVisible: Boolean = false,
    placement: FlyoutPlacement = FlyoutPlacement.Auto,
    adaptivePlacement: Boolean = false,
    onKeyEvent: ((keyEvent: KeyEvent) -> Boolean)? = null,
    onPreviewKeyEvent: ((keyEvent: KeyEvent) -> Boolean)? = null,
    focusable: Boolean = true,
    content: @Composable FlyoutContainerScope.() -> Unit
) {
    BasicFlyoutContainer(
        flyout = {
            Flyout(
                visible = isFlyoutVisible,
                onDismissRequest = { isFlyoutVisible = false },
                placement = placement,
                adaptivePlacement = adaptivePlacement,
                onKeyEvent = onKeyEvent,
                onPreviewKeyEvent = onPreviewKeyEvent,
                focusable = focusable,
                content = { flyout() }
            )
        },
        content = content,
        modifier = modifier,
        initialVisible = initialVisible
    )
}

@OptIn(ExperimentalFluentApi::class)
@Composable
internal fun BasicFlyoutContainer(
    flyout: @Composable FlyoutContainerScope.() -> Unit,
    modifier: Modifier = Modifier,
    initialVisible: Boolean = false,
    content: @Composable FlyoutContainerScope.() -> Unit
) {
    val flyoutState = remember(initialVisible) {
        mutableStateOf(initialVisible)
    }
    FlyoutAnchorScope {
        val flyoutScope = remember(flyoutState, this) {
            FlyoutContainerScopeImpl(flyoutState, this)
        }
        Box(modifier = modifier) {
            flyoutScope.content()
            flyoutScope.flyout()
        }
    }

}

/**
 * Defines the possible placement positions of a flyout relative to its anchor.
 *
 * - **Auto**: The system automatically determines the best placement based on available space.
 * - **Full**: The flyout will occupy the full available space.
 * - **Start**: The flyout will be placed at the start side of the anchor.
 * - **StartAlignedTop**: The flyout will be placed at the start side of the anchor, with its top edge aligned with the anchor's top edge.
 * - **StartAlignedBottom**: The flyout will be placed at the start side of the anchor, with its bottom edge aligned with the anchor's bottom edge.
 * - **Top**: The flyout will be placed above the anchor.
 * - **TopAlignedStart**: The flyout will be placed above the anchor, with its start edge aligned with the anchor's start edge.
 * - **TopAlignedEnd**: The flyout will be placed above the anchor, with its end edge aligned with the anchor's end edge.
 * - **End**: The flyout will be placed at the end side of the anchor.
 * - **EndAlignedTop**: The flyout will be placed at the end side of the anchor, with its top edge aligned with the anchor's top edge.
 * - **EndAlignedBottom**: The flyout will be placed at the end side of the anchor, with its bottom edge aligned with the anchor's bottom edge.
 * - **Bottom**: The flyout will be placed below the anchor.
 * - **BottomAlignedStart**: The flyout will be placed below the anchor, with its start edge aligned with the anchor's start edge.
 * - **BottomAlignedEnd**: The flyout will be placed below the anchor, with its end edge aligned with the anchor's end edge.
 */
enum class FlyoutPlacement {
    Auto,
    Full,
    Start,
    StartAlignedTop,
    StartAlignedBottom,
    Top,
    TopAlignedStart,
    TopAlignedEnd,
    End,
    EndAlignedTop,
    EndAlignedBottom,
    Bottom,
    BottomAlignedStart,
    BottomAlignedEnd
}

/**
 * A Flyout is a transient view that displays content that is either contextual to or provides additional
 * information about a specific UI element. Flyouts are meant to be temporary and are dismissed when the
 * user interacts outside of the flyout or when the parent UI element is hidden or removed.
 *
 * @param visible Whether the flyout is currently visible.
 * @param onDismissRequest Callback invoked when the flyout should be dismissed. This typically happens
 * when the user clicks outside the flyout or presses the back button.
 * @param modifier Modifier to be applied to the flyout.
 * @param placement The preferred placement of the flyout relative to its anchor.
 * Defaults to [FlyoutPlacement.Auto].
 * @param adaptivePlacement If `true`, the flyout will automatically adjust its placement to ensure
 * it remains within the bounds of the screen. If `false`, the flyout will stick to the specified
 * placement, potentially overflowing the screen. Defaults to `false`.
 * @param shape The shape of the flyout's background. Defaults to [FluentTheme.shapes.overlay].
 * @param onKeyEvent Optional callback to intercept and handle key events while the flyout is
 * visible. Return `true` to consume the event, `false` to allow it to propagate. Defaults to `null`.
 * @param onPreviewKeyEvent Optional callback to preview key events before they are dispatched to
 * the flyout's content. Return `true` to consume the event, `false` to allow it to propagate.
 * Defaults to `null`.
 * @param focusable Determines whether the flyout is focusable. Setting to false allows user to interact
 * with the outside area of the flyout. Defaults to `true`.
 * @param content The content to be displayed within the flyout.
 */
@Composable
fun Flyout(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    placement: FlyoutPlacement = FlyoutPlacement.Auto,
    adaptivePlacement: Boolean = false,
    shape: Shape = FluentTheme.shapes.overlay,
    onKeyEvent: ((keyEvent: KeyEvent) -> Boolean)? = null,
    onPreviewKeyEvent: ((keyEvent: KeyEvent) -> Boolean)? = null,
    focusable: Boolean = true,
    content: @Composable () -> Unit
) {
    BasicFlyout(
        visible = visible,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        positionProvider = rememberFlyoutPositionProvider(
            initialPlacement = placement,
            adaptivePlacement = adaptivePlacement
        ),
        shape = shape,
        onKeyEvent = onKeyEvent,
        onPreviewKeyEvent = onPreviewKeyEvent,
        focusable = focusable,
        content = content
    )
}

@Composable
internal fun BasicFlyout(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    enterPlacementAnimation: ((placement: FlyoutPlacement) -> EnterTransition)? = null,
    motion: FlyoutMotion = FlyoutMotion.Popup,
    exitTransition: ExitTransition = if (enterPlacementAnimation == null) ExitTransition.None else fadeOut(flyoutExitSpec()),
    shape: Shape = FluentTheme.shapes.overlay,
    contentPadding: PaddingValues = PaddingValues(12.dp),
    positionProvider: FlyoutPositionProvider = rememberFlyoutPositionProvider(),
    onKeyEvent: ((keyEvent: KeyEvent) -> Boolean)? = null,
    onPreviewKeyEvent: ((keyEvent: KeyEvent) -> Boolean)? = null,
    focusable: Boolean = true,
    elevation: Dp = ElevationDefaults.flyout,
    color: Color = FluentTheme.colors.background.acrylic.default,
    strokeColor: Color = FluentTheme.colors.stroke.surface.flyout,
    useAcrylic: Boolean = LocalAcrylicPopupEnabled.current,
    dismissOnClickOutside: Boolean = true,
    dismissOnBackPress: Boolean = true,
    clippingEnabled: Boolean = false,
    visibleState: MutableTransitionState<Boolean> = remember { MutableTransitionState(false) },
    scaleOrigin: (() -> TransformOrigin)? = null,
    content: @Composable () -> Unit
) {
    visibleState.targetState = visible
    if (visibleState.currentState || visibleState.targetState || !visibleState.isIdle) {
        Popup(
            onDismissRequest = onDismissRequest,
            properties = PopupProperties(
                clippingEnabled = clippingEnabled,
                focusable = focusable,
                dismissOnClickOutside = dismissOnClickOutside,
                dismissOnBackPress = dismissOnBackPress,
            ),
            popupPositionProvider = positionProvider,
            onKeyEvent = onKeyEvent,
            onPreviewKeyEvent = onPreviewKeyEvent
        ) {
            val customTransition = enterPlacementAnimation != null || scaleOrigin != null
            val animation = if (!customTransition) {
                rememberFlyoutAnimation(motion, positionProvider, visible)
            } else null
            // Measure the real surface even before the anchor side is known. Keep
            // effects and remembered content alive while placement resolves.
            val awaitingPlacement = customTransition && !positionProvider.applyAnimation
            AcrylicPopupContent(
                modifier = if (awaitingPlacement) modifier.alpha(0f) else modifier,
                visibleState = visibleState,
                enterTransition = enterPlacementAnimation?.invoke(positionProvider.targetPlacement)
                    ?: EnterTransition.None,
                exitTransition = exitTransition,
                animation = animation,
                scaleOrigin = scaleOrigin,
                shape = shape,
                content = content,
                contentPadding = contentPadding,
                elevation = elevation,
                color = color,
                strokeColor = strokeColor,
                useAcrylic = useAcrylic,
            )
        }
    }
}

@OptIn(ExperimentalFluentApi::class)
@Composable
internal fun AcrylicPopupContent(
    visibleState: MutableTransitionState<Boolean>,
    enterTransition: EnterTransition,
    exitTransition: ExitTransition,
    animation: FlyoutAnimation? = null,
    fadeDurationMillis: Int? = null,
    modifier: Modifier = Modifier,
    elevation: Dp,
    shape: Shape,
    contentPadding: PaddingValues,
    color: Color = FluentTheme.colors.background.acrylic.default,
    strokeColor: Color = FluentTheme.colors.stroke.surface.flyout,
    useAcrylic: Boolean = LocalAcrylicPopupEnabled.current,
    scaleOrigin: (() -> TransformOrigin)? = null,
    content: @Composable () -> Unit
) {
    with(LocalWindowAcrylicContainer.current) {
        if (useAcrylic) requestSource()
        AnimatedVisibility(
            visibleState = visibleState,
            enter = enterTransition,
            exit = exitTransition,
            modifier = Modifier.then(
                if (useAcrylic) {
                    Modifier.padding(flyoutPopPaddingFixShadowRender)
                } else {
                    Modifier
                }
            )
        ) {
            // AnimatedVisibility's default fade layer clips pixels outside the presenter.
            // Apply the opacity on the same layer that reserves room for its shadow.
            val closing = animation?.let {
                transition.animateFloat(
                    transitionSpec = { tween(FlyoutFadeDuration, easing = LinearEasing) },
                    label = "Flyout dismissal"
                ) { state -> if (state == EnterExitState.PostExit) 1f else 0f }
            }
            val shadowBounds = remember(elevation) { shadowOutsets(elevation) }
            val surfaceModifier = if (animation != null && closing != null) {
                animation.modifier(shadowBounds, closing)
            } else if (scaleOrigin != null) {
                val scale = transition.animateFloat(
                    transitionSpec = {
                        if (targetState == EnterExitState.Visible) flyoutEnterSpec() else flyoutExitSpec()
                    },
                    label = "Flyout scale"
                ) { if (it == EnterExitState.Visible) 1f else 0f }
                // Placement determines the pivot after the first measure. Animate
                // only the scale so the tail stays pinned to its resolved anchor.
                Modifier.graphicsLayer {
                    transformOrigin = scaleOrigin()
                    scaleX = scale.value
                    scaleY = scale.value
                }
            } else if (fadeDurationMillis != null) {
                val opacity = transition.animateFloat(
                    transitionSpec = { tween(fadeDurationMillis, easing = LinearEasing) },
                    label = "Tooltip opacity"
                ) { if (it == EnterExitState.Visible) 1f else 0f }
                Modifier.graphicsLayer {
                    outsets = shadowBounds
                    alpha = opacity.value
                }
            } else Modifier
            val border = BorderStroke(1.dp, strokeColor)
            val fill = if (useAcrylic) Color.Transparent else color
            if (animation?.motion == FlyoutMotion.Menu || animation?.motion == FlyoutMotion.Submenu) {
                LayerContent(FluentTheme.colors.text.text.primary) {
                    MenuPresenter(
                        modifier.then(surfaceModifier), animation, shape, contentPadding,
                        Modifier.layer(elevation, shape, border, BackgroundSizing.InnerBorderEdge, fill, false),
                        useAcrylic, content
                    )
                }
                return@AnimatedVisibility
            }
            val presenter: @Composable (Modifier, Dp) -> Unit = { base, surfaceElevation ->
                Layer(
                    backgroundSizing = BackgroundSizing.InnerBorderEdge,
                    border = border,
                    shape = shape,
                    elevation = surfaceElevation,
                    color = fill,
                    modifier = base.then(surfaceModifier)
                ) {
                    FlyoutContentLayout(
                        contentPadding = contentPadding,
                        material = if (useAcrylic) MaterialDefaults.acrylicDefault() else null,
                        useAcrylic = useAcrylic,
                        shape = shape,
                        content = content
                    )
                }
            }
            if (animation?.motion == FlyoutMotion.ComboBox && closing != null) {
                // WinUI casts from the full popup bounds, independently of the animated clip.
                Box(modifier, propagateMinConstraints = true) {
                    Spacer(
                        Modifier.matchParentSize()
                            .graphicsLayer {
                                outsets = shadowBounds
                                alpha = animation.comboBoxShadowAlpha
                            }
                            .elevation(elevation, shape)
                    )
                    presenter(Modifier, 0.dp)
                }
            } else {
                presenter(modifier, elevation)
            }
        }
    }
}

@OptIn(ExperimentalFluentApi::class)
@Composable
internal fun MaterialContainerScope.FlyoutContentLayout(
    material: Material?,
    shape: Shape,
    contentPadding: PaddingValues,
    useAcrylic: Boolean = LocalAcrylicPopupEnabled.current,
    content: @Composable () -> Unit
) {
    val overlay = if (useAcrylic && material != null) {
        Modifier.acrylicClip(shape).materialOverlay(material)
    } else null
    Box(propagateMinConstraints = true) {
        if (overlay != null) Spacer(Modifier.matchParentSize().then(overlay))
        Box(Modifier.padding(contentPadding)) { content() }
    }
}

private fun Modifier.acrylicClip(shape: Shape) = if (shape is CornerBasedShape) {
    clip(InnerBorderShape(shape, 1.dp))
} else {
    padding(1.dp).clip(shape)
}

@OptIn(ExperimentalFluentApi::class)
@Composable
private fun MaterialContainerScope.MenuPresenter(
    modifier: Modifier,
    animation: FlyoutAnimation,
    menuShape: Shape,
    padding: PaddingValues,
    background: Modifier,
    useAcrylic: Boolean,
    content: @Composable () -> Unit
) {
    val inner = if (menuShape is CornerBasedShape) InnerBorderShape(menuShape, 1.dp) else menuShape
    Layout(modifier = modifier, content = {
        Spacer(background)
        if (useAcrylic) {
            // Keep the material recording separate from the animated outer clip.
            Spacer(Modifier.graphicsLayer().materialOverlay(MaterialDefaults.acrylicDefault()))
        }
        Box(Modifier.padding(padding)) { content() }
    }) { children, constraints ->
        val body = children.last().measure(constraints)
        // Keep the blur source at its final size and position throughout the reveal.
        val blur = if (useAcrylic) children[1].measure(Constraints.fixed(body.width, body.height)) else null
        layout(body.width, body.height) {
            // Only the background needs the animated bounds. Defer its measurement
            // to placement so the popup and its items keep their final constraints.
            val horizontal = animation.horizontal
            val dx = if (horizontal) animation.hiddenExtent(body.width, constraints.minWidth) else 0
            val dy = if (horizontal) 0 else animation.hiddenExtent(body.height, constraints.minHeight)
            val width = body.width - dx
            val height = body.height - dy
            val x = if (animation.opensLeft) dx else 0
            val y = if (animation.opensUp) dy else 0
            children[0].measure(Constraints.fixed(width, height)).place(x, y)
            val bounds = Size(width.toFloat(), height.toFloat())
            blur?.placeWithLayer(0, 0) {
                if (width == 0 || height == 0) {
                    alpha = 0f
                    return@placeWithLayer
                }
                clip = true
                this.shape = if (dx == 0 && dy == 0) inner else MenuClip(
                    inner, bounds, Offset(x.toFloat(), y.toFloat())
                )
            }
            val clipX = dx - x
            val clipY = dy - y
            body.placeWithLayer(x - clipX, y - clipY) {
                clip = true
                this.shape = if (dx == 0 && dy == 0) menuShape else MenuClip(
                    menuShape, bounds, Offset(clipX.toFloat(), clipY.toFloat())
                )
            }
        }
    }
}

private data class MenuClip(val outer: Shape, val bounds: Size, val offset: Offset) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        when (val outline = outer.createOutline(bounds, layoutDirection, density)) {
            is Outline.Rectangle -> Outline.Rectangle(outline.rect.translate(offset))
            is Outline.Rounded -> Outline.Rounded(outline.roundRect.translate(offset))
            is Outline.Generic -> Outline.Generic(Path().apply { addPath(outline.path, offset) })
        }
}

@OptIn(ExperimentalFluentApi::class)
private class FlyoutContainerScopeImpl(
    visibleState: MutableState<Boolean>,
    scope: FlyoutAnchorScope,
) : FlyoutContainerScope, FlyoutAnchorScope by scope {

    override var isFlyoutVisible: Boolean by visibleState
}

/**
 * Scope for the content of a [FlyoutContainer].
 *
 * This scope provides access to the [isFlyoutVisible] state, which determines whether the flyout is currently visible.
 * You can use this scope to control the visibility of the flyout and interact with the anchor.
 *
 * The [isFlyoutVisible] property should be set to true to show the flyout and false to hide it.
 * It's a two-way binding that updates the flyout's visibility and is updated when the flyout is dismissed.
 *
 *  **Example:**
 *
 * ```kotlin
 * FlyoutContainer(
 *   flyout = {
 *      Text("Flyout Content")
 *   }
 * ) {
 *    Button(onClick = { isFlyoutVisible = true }) {
 *       Text("Show Flyout")
 *    }
 * }
 * ```
 * In this example, clicking the "Show Flyout" button will set `isFlyoutVisible` to true, causing the flyout to appear.
 * Clicking outside of the flyout will set `isFlyoutVisible` to false, hiding the flyout.
 */
@OptIn(ExperimentalFluentApi::class)
interface FlyoutContainerScope : FlyoutAnchorScope {

    var isFlyoutVisible: Boolean

}

/**
 * Scope for configuring the anchor and size of a flyout.
 *
 * This interface provides functions to define the flyout's anchoring point and control its size relative to the anchor.
 */
@ExperimentalFluentApi
interface FlyoutAnchorScope {

    fun Modifier.flyoutAnchor(): Modifier

    fun Modifier.flyoutSize(matchAnchorWidth: Boolean = false): Modifier
}

/**
 * Provides a scope for defining the anchor point and size constraints for a Flyout.
 *
 * This composable establishes a context where the anchor for a Flyout can be defined,
 * allowing subsequent components within the scope to be positioned relative to this anchor.
 * It also manages the padding around the anchor, ensuring proper spacing between the anchor
 * and the flyout.
 *
 * @param anchorPadding The padding to be applied around the flyout anchor.
 *  Defaults to `flyoutPopPaddingFixShadowRender + flyoutDefaultPadding`, which
 *  considers adjustments for shadow rendering and a default padding value.
 * @param content The composable content that defines the Flyout anchor and
 *  any additional components that should be part of the Flyout's context.
 *  This lambda receives a `FlyoutAnchorScope` instance, allowing the use of
 *  modifier functions like `flyoutAnchor()` and `flyoutSize()` within this context.
 */
@ExperimentalFluentApi
@Composable
fun FlyoutAnchorScope(
    anchorPadding: Dp = flyoutPopPaddingFixShadowRender + flyoutDefaultPadding,
    content: @Composable FlyoutAnchorScope.() -> Unit
) {
    content(rememberFlyoutAnchorScope(anchorPadding))
}

@ExperimentalFluentApi
@Stable
@Composable
internal fun rememberFlyoutAnchorScope(padding: Dp = flyoutPopPaddingFixShadowRender + flyoutDefaultPadding): FlyoutAnchorScope {
    val calculateMaxHeight = rememberFlyoutCalculateMaxHeight(padding)
    return remember(calculateMaxHeight) {
        FlyoutAnchorScopeImpl(calculateMaxHeight)
    }
}

@ExperimentalFluentApi
internal class FlyoutAnchorScopeImpl(
    private val calculateMaxHeight: (anchorCoordinates: LayoutCoordinates) -> Int
) : FlyoutAnchorScope {
    // Only a mounted popup needs the window bounds. Retain the latest anchor
    // while closed so the very first measure on reopening uses its new position.
    private var coordinates: LayoutCoordinates? = null
    private var popups: MutableList<SizeNode>? = null

    override fun Modifier.flyoutAnchor(): Modifier = then(AnchorElement(this@FlyoutAnchorScopeImpl))

    override fun Modifier.flyoutSize(matchAnchorWidth: Boolean): Modifier =
        then(SizeElement(this@FlyoutAnchorScopeImpl, matchAnchorWidth))

    private data class AnchorElement(val scope: FlyoutAnchorScopeImpl) : ModifierNodeElement<AnchorNode>() {
        override fun create() = AnchorNode(scope)
        override fun update(node: AnchorNode) = node.update(scope)
    }

    private class AnchorNode(private var scope: FlyoutAnchorScopeImpl) :
        Modifier.Node(), GlobalPositionAwareModifierNode {
        private var last: LayoutCoordinates? = null

        override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
            last = coordinates
            scope.coordinates = coordinates
            scope.popups?.let { nodes ->
                for (index in nodes.indices) nodes[index].refresh()
            }
        }

        fun update(next: FlyoutAnchorScopeImpl) {
            if (scope.coordinates === last) scope.coordinates = null
            scope = next
            last?.let { onGloballyPositioned(it) }
        }

        override fun onDetach() {
            if (scope.coordinates === last) scope.coordinates = null
            last = null
        }
    }

    private data class SizeElement(val scope: FlyoutAnchorScopeImpl, val matchWidth: Boolean) :
        ModifierNodeElement<SizeNode>() {
        override fun create() = SizeNode(scope, matchWidth)
        override fun update(node: SizeNode) = node.update(scope, matchWidth)
    }

    private class SizeNode(private var scope: FlyoutAnchorScopeImpl, private var matchWidth: Boolean) :
        Modifier.Node(), LayoutModifierNode, ObserverModifierNode {
        private var bounds = IntSize.Zero

        override fun onAttach() {
            val nodes = scope.popups ?: mutableListOf<SizeNode>().also { scope.popups = it }
            nodes.add(this)
            refresh()
        }

        override fun onDetach() {
            scope.popups?.remove(this)
        }

        fun update(next: FlyoutAnchorScopeImpl, matchWidth: Boolean) {
            this.matchWidth = matchWidth
            if (scope !== next) {
                if (isAttached) onDetach()
                scope = next
                if (isAttached) onAttach()
            } else if (isAttached) refresh()
        }

        override fun onObservedReadsChanged() = refresh()

        fun refresh() {
            observeReads {
                val anchor = scope.coordinates?.takeIf { it.isAttached }
                val next = if (anchor == null) IntSize.Zero else {
                    IntSize(if (matchWidth) anchor.size.width else 0, scope.calculateMaxHeight(anchor))
                }
                if (bounds != next) {
                    bounds = next
                    invalidateMeasurement()
                }
            }
        }

        override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
            val width = constraints.constrainWidth(bounds.width)
            val child = measurable.measure(
                constraints.copy(
                    maxHeight = constraints.constrainHeight(bounds.height),
                    minWidth = if (matchWidth) width else constraints.minWidth,
                    maxWidth = if (matchWidth) width else constraints.maxWidth
                )
            )
            return layout(child.width, child.height) { child.place(0, 0) }
        }
    }
}

@Composable
internal expect fun rememberFlyoutCalculateMaxHeight(padding: Dp): (anchorCoordinates: LayoutCoordinates) -> Int

//TODO Remove when shadow can show with animated visibility
internal val flyoutPopPaddingFixShadowRender = 0.dp
internal val flyoutDefaultPadding = 8.dp

internal fun <T> flyoutEnterSpec() =
    tween<T>(FluentDuration.ShortDuration, easing = FluentEasing.FastInvokeEasing)

internal fun <T> flyoutExitSpec() =
    tween<T>(FluentDuration.ShortDuration, easing = FluentEasing.FastDismissEasing)
