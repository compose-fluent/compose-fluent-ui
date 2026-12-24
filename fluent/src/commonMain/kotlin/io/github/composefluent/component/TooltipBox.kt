package io.github.composefluent.component

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.BasicTooltipBox
import androidx.compose.foundation.BasicTooltipDefaults
import androidx.compose.foundation.BasicTooltipState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupPositionProvider
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.FluentTheme
import io.github.composefluent.ProvideTextStyle
import io.github.composefluent.background.ElevationDefaults
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * A composable that displays a tooltip when the user hovers over or long-presses the content.
 *
 * @param tooltip The composable content of the tooltip.
 * @param state The state of the tooltip, controlling its visibility and interaction. Defaults to a
 * remembered [TooltipState].
 * @param modifier The modifier to be applied to the tooltip's container.
 * @param positionProvider The provider for the tooltip's position relative to the content. Defaults
 * to a remembered [PopupPositionProvider] using [rememberTooltipPositionProvider].
 * @param enabled Whether hover and long press can show the tooltip. [TooltipState.show] can still
 * be called directly when user input is disabled.
 * @param content The composable content that triggers the tooltip.
 */
@OptIn(ExperimentalFoundationApi::class)
@ExperimentalFluentApi
@Composable
fun TooltipBox(
    tooltip: @Composable () -> Unit,
    state: TooltipState = rememberTooltipState(),
    modifier: Modifier = Modifier,
    positionProvider: PopupPositionProvider = rememberTooltipPositionProvider(state),
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    TooltipAnchor(tooltip, state, modifier, positionProvider, rememberTooltipVisibility(state)) {
        Box(Modifier.gestureHandle(if (enabled) state else null)) { content() }
    }
}

// Navigation owns the state, so an item that never accepts gestures needs no tooltip.
// Keep the item at the same call site when the pane opens or closes, including during a fade.
@OptIn(ExperimentalFoundationApi::class, ExperimentalFluentApi::class)
@Composable
internal fun NavigationTooltipBox(
    tooltip: @Composable () -> Unit,
    enabled: Boolean,
    content: @Composable () -> Unit,
) {
    val state = remember { lazy(LazyThreadSafetyMode.NONE) { TooltipState() } }
    Box(Modifier.gestureHandle(if (enabled) state.value else null)) {
        if (state.isInitialized()) {
            val visibility = rememberTooltipVisibility(state.value)
            if (visibility.hasPopup) {
                TooltipAnchor(
                    tooltip = tooltip,
                    state = state.value,
                    modifier = Modifier.matchParentSize(),
                    positionProvider = rememberTooltipPositionProvider(state.value),
                    visibility = visibility
                ) {}
            }
        }
        content()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun rememberTooltipVisibility(state: TooltipState): MutableTransitionState<Boolean> {
    val visibility = remember(state) { MutableTransitionState(false) }
    visibility.targetState = state.isVisible
    return visibility
}

private val MutableTransitionState<Boolean>.hasPopup: Boolean
    get() = targetState || currentState || !isIdle

@OptIn(ExperimentalFoundationApi::class, ExperimentalFluentApi::class)
@Composable
private fun TooltipAnchor(
    tooltip: @Composable () -> Unit,
    state: TooltipState,
    modifier: Modifier,
    positionProvider: PopupPositionProvider,
    visibility: MutableTransitionState<Boolean>,
    content: @Composable () -> Unit
) {
    // BasicTooltipBox removes its Popup as soon as isVisible becomes false.
    val popupState = remember(state) {
        object : BasicTooltipState by state {
            override val isVisible: Boolean
                get() = visibility.hasPopup
        }
    }
    BasicTooltipBox(
        state = popupState,
        positionProvider = positionProvider,
        enableUserInput = false,
        tooltip = {
            TooltipBoxDefaults.Tooltip(visibleState = visibility, content = tooltip)
        },
        modifier = modifier,
        content = content
    )
}

/**
 * Creates and remembers a [TooltipState].
 *
 * @param initialIsVisible the initial visibility state of the tooltip.
 * @param isPersistent whether the tooltip should remain visible until explicitly hidden.
 * @param mutatorMutex the [MutatorMutex] used to mutually exclude state changes.
 * @return a [TooltipState] that can be used to control the tooltip's visibility.
 */
@OptIn(ExperimentalFoundationApi::class)
@ExperimentalFluentApi
@Composable
fun rememberTooltipState(
    initialIsVisible: Boolean = false,
    isPersistent: Boolean = true,
    mutatorMutex: MutatorMutex = BasicTooltipDefaults.GlobalMutatorMutex,
): TooltipState {
    return remember(initialIsVisible, isPersistent, mutatorMutex) {
        TooltipState(initialIsVisible, isPersistent, mutatorMutex)
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.gestureHandle(state: TooltipState?): Modifier {
    return if (state != null) {

        then(Modifier.pointerInput(state) {
            coroutineScope {
                awaitEachGesture {
                    val longPressTimeout = viewConfiguration.longPressTimeoutMillis
                    val pass = PointerEventPass.Initial
                    val change = awaitFirstDown(pass = pass)
                    val inputType = change.type
                    if (inputType == PointerType.Touch || inputType == PointerType.Stylus) {
                        try {
                            withTimeout(longPressTimeout) {
                                waitForUpOrCancellation(pass)
                            }
                        } catch (_: PointerEventTimeoutCancellationException) {
                            state.pointerPosition = change.position
                            state.pointerType = inputType
                            launch {
                                state.show(MutatePriority.UserInput)
                            }
                            val changes = awaitPointerEvent(pass).changes
                            for (i in 0 until changes.size) { changes[i].consume() }
                        }
                    }
                }
            }
        }.pointerInput(state) {
            coroutineScope {
                var hoveredJob: Job? = null
                awaitEachGesture {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    val change = event.changes[0]
                    if (change.type != PointerType.Mouse) return@awaitEachGesture
                    if (event.type == PointerEventType.Enter) {
                        hoveredJob?.cancel()
                        hoveredJob = launch {
                            delay(MouseHoverDelayMillis)
                            state.show(mutatePriority = MutatePriority.UserInput)
                        }
                    }
                    if (!state.isVisible && event.type != PointerEventType.Exit) {
                        state.pointerType = change.type
                        state.pointerPosition = change.position
                    } else if (event.type == PointerEventType.Exit) {
                        state.pointerPosition = null
                        state.pointerType = null
                        hoveredJob?.cancel()
                        state.dismiss()
                    }
                }
            }

        })
    } else {
        this
    }
}

/**
 * Creates and remembers a [PopupPositionProvider] for a tooltip, based on the provided
 * [state] and [anchorPadding].
 *
 * This function calculates the position of the tooltip popup relative to its anchor or
 * the mouse pointer, ensuring it remains within the screen bounds.
 *
 * @param state The [TooltipState] that controls the tooltip's visibility and provides
 *              information about the pointer position.
 * @param anchorPadding Additional padding to apply around the anchor bounds when
 *                      calculating the tooltip position. Defaults to 0.dp.
 * @return A [PopupPositionProvider] that can be used to position the tooltip popup.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalFluentApi::class)
@Composable
fun rememberTooltipPositionProvider(
    state: TooltipState?,
    anchorPadding: Dp = 0.dp
): PopupPositionProvider {
    return rememberTooltipPositionProvider(state, TooltipPlacement.Auto, anchorPadding)
}

/** Auto lets the framework choose a side. Start and End follow layout direction. */
@ExperimentalFluentApi
enum class TooltipPlacement { Auto, Top, Bottom, Start, End }

@OptIn(ExperimentalFoundationApi::class)
@ExperimentalFluentApi
@Composable
fun rememberTooltipPositionProvider(
    state: TooltipState?,
    placement: TooltipPlacement,
    anchorPadding: Dp = 0.dp
): PopupPositionProvider {
    val density = LocalDensity.current
    return remember(state, density, placement, anchorPadding) {
        TooltipPopupPositionProvider(state, density, placement, anchorPadding)
    }
}

/**
 * A state object that can be hoisted to control and observe tooltip box state.
 *
 * In most cases, this will be created via [rememberTooltipState].
 *
 * @param initialIsVisible The initial visibility state of the tooltip.
 * @param isPersistent Whether the tooltip should stay visible when clicked.
 * @param mutatorMutex Mutex for managing mutual exclusion of visibility changes.
 */
@Stable
@ExperimentalFoundationApi
class TooltipState(
    initialIsVisible: Boolean = false,
    isPersistent: Boolean = true,
    mutatorMutex: MutatorMutex = BasicTooltipDefaults.GlobalMutatorMutex,
) : BasicTooltipState by BasicTooltipState(
    initialIsVisible = initialIsVisible,
    isPersistent = isPersistent,
    mutatorMutex = mutatorMutex
) {
    var pointerPosition: Offset? by mutableStateOf(null)
        internal set
    var pointerType: PointerType? by mutableStateOf(null)
        internal set
}

/**
 * Contains the default values used for [TooltipBox].
 */
@ExperimentalFluentApi
object TooltipBoxDefaults {

    /**
     * The spacing between the icon and the text in the tooltip.
     */
    val iconSpacing = 8.dp

    /**
     * Displays a tooltip with the given [content] when [visible] is true.
     *
     * This function provides a simple way to show a tooltip that appears and disappears based
     * on the provided visibility state. It uses a [MutableTransitionState] internally to
     * animate the visibility change.
     *
     * @param visible `true` if the tooltip should be visible, `false` otherwise.
     * @param modifier Modifier to be applied to the tooltip.
     * @param content The composable content of the tooltip.
     */
    @Composable
    fun Tooltip(
        visible: Boolean,
        modifier: Modifier = Modifier,
        content: @Composable () -> Unit,
    ) {
        val visibleState = remember {
            MutableTransitionState(false)
        }
        visibleState.targetState = visible
        Tooltip(
            visibleState = visibleState,
            content = content,
            modifier = modifier
        )
    }

    /**
     * Creates a tooltip with the specified [visibleState] to control its visibility.
     *
     * @param visibleState A [MutableTransitionState] to control the visibility of the tooltip.
     *   When `true`, the tooltip is shown. When `false`, the tooltip is hidden.
     * @param modifier The [Modifier] to be applied to the tooltip.
     * @param content The content to be displayed within the tooltip.
     */
    @Composable
    fun Tooltip(
        visibleState: MutableTransitionState<Boolean>,
        modifier: Modifier = Modifier,
        content: @Composable () -> Unit,
    ) {

        AcrylicPopupContent(
            elevation = ElevationDefaults.tooltip,
            visibleState = visibleState,
            enterTransition = EnterTransition.None,
            exitTransition = ExitTransition.None,
            fadeDurationMillis = 167,
            shape = FluentTheme.shapes.control,
            contentPadding = PaddingValues(
                start = 9.dp,
                end = 9.dp,
                top = 6.dp,
                bottom = 8.dp
            ),
            content = {
                ProvideTextStyle(
                    value = FluentTheme.typography.caption,
                    content = content
                )
            },
            modifier = modifier
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalFluentApi::class)
internal class TooltipPopupPositionProvider(
    private val state: TooltipState?,
    private val density: Density,
    private val placement: TooltipPlacement,
    private val anchorPadding: Dp,
) : PopupPositionProvider {
    // Pointer exit clears the hover coordinates before the popup finishes fading.
    private var lastPosition = IntOffset.Zero
    private var hasLastPosition = false

    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset = with(density) {
        fun position(anchor: IntRect, gap: Dp) = tooltipPosition(
            anchor, windowSize, popupContentSize, layoutDirection, placement, (gap + anchorPadding).roundToPx()
        )

        if (state == null) return@with position(anchorBounds, 12.dp)
        Snapshot.withoutReadObservation {
            if (hasLastPosition && !state.isVisible) return@withoutReadObservation lastPosition
            val pointer = state.pointerPosition
            lastPosition = if (pointer == null) {
                position(anchorBounds, 12.dp)
            } else {
                val touch = state.pointerType == PointerType.Touch
                val x = anchorBounds.left + pointer.x.roundToInt()
                val y = anchorBounds.top + pointer.y.roundToInt() - if (touch) 5.dp.roundToPx() else 0
                position(IntRect(x, y, x, y), if (touch) 44.dp else 20.dp)
            }
            hasLastPosition = true
            lastPosition
        }
    }
}

@OptIn(ExperimentalFluentApi::class)
internal fun tooltipPosition(
    anchor: IntRect,
    window: IntSize,
    popup: IntSize,
    direction: LayoutDirection,
    placement: TooltipPlacement,
    gap: Int
): IntOffset {
    val maxX = (window.width - popup.width).coerceAtLeast(0)
    val maxY = (window.height - popup.height).coerceAtLeast(0)
    val centerX = (anchor.center.x - popup.width / 2).coerceIn(0, maxX)
    val centerY = (anchor.center.y - popup.height / 2).coerceIn(0, maxY)
    val top = IntOffset(centerX, anchor.top - gap - popup.height)
    val bottom = IntOffset(centerX, anchor.bottom + gap)
    val left = IntOffset(anchor.left - gap - popup.width, centerY)
    val right = IntOffset(anchor.right + gap, centerY)
    val start = if (direction == LayoutDirection.Ltr) left else right
    val end = if (direction == LayoutDirection.Ltr) right else left

    fun fits(offset: IntOffset) = offset.x in 0..maxX && offset.y in 0..maxY
    fun firstFit(first: IntOffset, second: IntOffset, third: IntOffset, fourth: IntOffset): IntOffset = when {
        fits(first) -> first
        fits(second) -> second
        fits(third) -> third
        fits(fourth) -> fourth
        else -> IntOffset(first.x.coerceIn(0, maxX), first.y.coerceIn(0, maxY))
    }

    return when (placement) {
        // WinUI tries above the pointer first when no side is specified.
        TooltipPlacement.Auto, TooltipPlacement.Top -> firstFit(top, bottom, left, right)
        TooltipPlacement.Bottom -> firstFit(bottom, top, left, right)
        TooltipPlacement.Start -> firstFit(start, end, top, bottom)
        TooltipPlacement.End -> firstFit(end, start, top, bottom)
    }
}

// WinUI uses twice the system mouse hover time (400 ms by default).
private const val MouseHoverDelayMillis = 800L
