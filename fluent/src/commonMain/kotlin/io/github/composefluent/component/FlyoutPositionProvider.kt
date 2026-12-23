package io.github.composefluent.component

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.PopupPositionProvider
import kotlin.jvm.JvmInline
import kotlin.math.roundToInt

/**
 * Creates and remembers a [FlyoutPositionProvider] that can be used to position a flyout relative to an anchor.
 *
 * @param initialPlacement The initial placement of the flyout. Defaults to [FlyoutPlacement.Auto].
 * @param paddingToAnchor The padding between the flyout and its anchor. Defaults to [flyoutDefaultPadding].
 * @param adaptivePlacement Whether the flyout should adapt its placement based on available space.
 *   If `true`, the flyout will try to reposition itself to fit within the window bounds.
 *   If `false`, the flyout will strictly adhere to the [initialPlacement].
 * @return A remembered [FlyoutPositionProvider] instance.
 */
@Composable
fun rememberFlyoutPositionProvider(
    initialPlacement: FlyoutPlacement = FlyoutPlacement.Auto,
    paddingToAnchor: PaddingValues = PaddingValues(flyoutDefaultPadding),
    adaptivePlacement: Boolean = false
): FlyoutPositionProvider {
    val density = LocalDensity.current
    return remember(initialPlacement, density, paddingToAnchor, adaptivePlacement) {
        FlyoutPositionProvider(density, initialPlacement, paddingToAnchor, adaptivePlacement)
    }
}

/**
 * [FlyoutPositionProvider] is a [PopupPositionProvider] that calculates the position of a flyout
 * popup relative to an anchor. It considers the available space in the window and the
 * preferred placement of the flyout to determine the optimal position.
 *
 * @param density The density of the display.
 * @param initialPlacement The initial placement preference of the flyout. Defaults to [FlyoutPlacement.Auto].
 * @param paddingToAnchor The padding between the flyout and the anchor. Defaults to [flyoutDefaultPadding].
 * @param adaptivePlacement Whether the placement should adapt based on available space. Defaults to false.
 */
@Stable
open class FlyoutPositionProvider(
    private val density: Density,
    private val initialPlacement: FlyoutPlacement = FlyoutPlacement.Auto,
    private val paddingToAnchor: PaddingValues = PaddingValues(flyoutDefaultPadding),
    private val adaptivePlacement: Boolean = false,
) : PopupPositionProvider {

    internal val isAutoPlacement get() = initialPlacement == FlyoutPlacement.Auto

    var applyAnimation by mutableStateOf(false)
        protected set

    var targetPlacement by mutableStateOf(initialPlacement)
        protected set

    override open fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        applyAnimation = false
        with(density) {
            val popupPadding = flyoutPopPaddingFixShadowRender.toPx()
            val popupActualSize = Size(
                popupContentSize.width - popupPadding * 2,
                popupContentSize.height - popupPadding * 2
            )
            var (horizontalPlacement, verticalPlacement) = transformPlacement(initialPlacement)
            targetPlacement = when {
                initialPlacement != FlyoutPlacement.Auto && !adaptivePlacement -> initialPlacement

                initialPlacement != FlyoutPlacement.Auto && adaptivePlacement -> {
                    val (hasHorizontalSpace, hasVerticalSpace) = hasSpaceForTargetPlacement(
                        horizontalPlacement,
                        verticalPlacement,
                        layoutDirection,
                        popupActualSize,
                        anchorBounds,
                        windowSize
                    )
                    when {
                        hasHorizontalSpace && hasVerticalSpace -> initialPlacement
                        horizontalPlacement == HorizontalPlacement.AlignedStart ||
                            horizontalPlacement == HorizontalPlacement.AlignedEnd -> {
                            // Preserve vertical opening when only the aligned edge needs to flip.
                            if (!hasHorizontalSpace) {
                                horizontalPlacement = if (horizontalPlacement == HorizontalPlacement.AlignedStart) {
                                    HorizontalPlacement.AlignedEnd
                                } else {
                                    HorizontalPlacement.AlignedStart
                                }
                            }
                            if (!hasVerticalSpace) {
                                verticalPlacement = calculateTopOrBottomPlacement(anchorBounds, windowSize, popupActualSize)
                            }
                            transformPlacement(horizontalPlacement, verticalPlacement)
                        }

                        hasHorizontalSpace -> transformPlacement(
                            horizontalPlacement,
                            calculateTopOrBottomPlacement(
                                anchorBounds, windowSize, popupActualSize
                            ).apply {
                                verticalPlacement = this
                            }
                        )

                        hasVerticalSpace -> transformPlacement(
                            calculateStartOrEndPlacement(
                                anchorBounds, windowSize, layoutDirection, popupActualSize
                            ).apply {
                                horizontalPlacement = this
                            },
                            verticalPlacement
                        )

                        else -> {
                            val (targetHorizontalPlacement, targetVerticalPlacement) = calculateTargetPlacement(
                                anchorBounds,
                                windowSize,
                                layoutDirection,
                                popupActualSize
                            )
                            horizontalPlacement = targetHorizontalPlacement
                            verticalPlacement = targetVerticalPlacement
                            transformPlacement(horizontalPlacement, verticalPlacement)
                        }
                    }
                }

                else -> {
                    val (targetHorizontalPlacement, targetVerticalPlacement) = calculateTargetPlacement(
                        anchorBounds,
                        windowSize,
                        layoutDirection,
                        popupActualSize
                    )
                    horizontalPlacement = targetHorizontalPlacement
                    verticalPlacement = targetVerticalPlacement
                    transformPlacement(horizontalPlacement, verticalPlacement)
                }
            }
            applyAnimation = true
            if (targetPlacement == FlyoutPlacement.Full) {
                return IntOffset(
                    (windowSize.width - popupContentSize.width) / 2,
                    (windowSize.height - popupContentSize.height) / 2
                )
            }
            val popupActualCenter = popupActualSize.center
            val anchorCenter = anchorBounds.center
            val position = IntOffset(
                x = (getOffsetX(
                    horizontalPlacement,
                    layoutDirection,
                    anchorBounds,
                    anchorCenter,
                    popupActualSize,
                    popupActualCenter,
                    windowSize
                ) - popupPadding).toInt(),
                y = (getOffsetY(
                    verticalPlacement,
                    anchorBounds,
                    anchorCenter,
                    popupActualSize,
                    popupActualCenter,
                    windowSize
                ) - popupPadding).toInt()
            )
            // An expanded toolbar may fit in the window but on neither side of its anchor.
            if (!adaptivePlacement || windowSize.width <= 0 || windowSize.height <= 0) return position
            val inset = popupPadding.roundToInt()
            return IntOffset(
                position.x.coerceIn(-inset, maxOf(-inset, windowSize.width - popupContentSize.width + inset)),
                position.y.coerceIn(-inset, maxOf(-inset, windowSize.height - popupContentSize.height + inset))
            )
        }
    }

    private fun Density.getOffsetX(
        placement: HorizontalPlacement,
        layoutDirection: LayoutDirection,
        anchorBounds: IntRect,
        anchorCenter: IntOffset,
        popupContentSize: Size,
        popupContentCenter: Offset,
        windowSize: IntSize
    ): Float {
        val isLTR = layoutDirection == LayoutDirection.Ltr
        return if (isLTR) {
            when (placement) {
                HorizontalPlacement.Start -> anchorBounds.left - popupContentSize.width - paddingToAnchor.calculateLeftPadding(
                    layoutDirection
                ).toPx()

                HorizontalPlacement.End -> anchorBounds.right + paddingToAnchor.calculateRightPadding(
                    layoutDirection
                ).toPx()

                HorizontalPlacement.Center -> anchorCenter.x - popupContentCenter.x
                HorizontalPlacement.AlignedStart -> anchorBounds.left.toFloat()
                HorizontalPlacement.AlignedEnd -> anchorBounds.right - popupContentSize.width
                else -> windowSize.center.x - popupContentCenter.x
            }
        } else {
            when (placement) {
                HorizontalPlacement.End -> anchorBounds.left - popupContentSize.width - paddingToAnchor.calculateLeftPadding(
                    layoutDirection
                ).toPx()

                HorizontalPlacement.Start -> anchorBounds.right + paddingToAnchor.calculateRightPadding(
                    layoutDirection
                ).toPx()

                HorizontalPlacement.Center -> anchorCenter.x - popupContentCenter.x
                HorizontalPlacement.AlignedEnd -> anchorBounds.left.toFloat()
                HorizontalPlacement.AlignedStart -> anchorBounds.right - popupContentSize.width
                else -> windowSize.center.x - popupContentCenter.x
            }
        }
    }

    private fun Density.getOffsetY(
        placement: VerticalPlacement,
        anchorBounds: IntRect,
        anchorCenter: IntOffset,
        popupContentSize: Size,
        popupContentCenter: Offset,
        windowSize: IntSize
    ): Float {
        return when (placement) {
            VerticalPlacement.Top -> (anchorBounds.top - popupContentSize.height - paddingToAnchor.calculateTopPadding()
                .toPx())

            VerticalPlacement.Center -> anchorCenter.y - popupContentCenter.y
            VerticalPlacement.Bottom -> anchorBounds.bottom + paddingToAnchor.calculateBottomPadding()
                .toPx()

            VerticalPlacement.AlignedTop -> anchorBounds.top.toFloat()
            VerticalPlacement.AlignedBottom -> anchorBounds.bottom - popupContentSize.height
            else -> windowSize.center.y - popupContentCenter.y
        }
    }

    private fun hasSpaceForTargetPlacement(
        horizontalPlacement: HorizontalPlacement,
        verticalPlacement: VerticalPlacement,
        layoutDirection: LayoutDirection,
        popupContentSize: Size,
        anchorBounds: IntRect,
        windowSize: IntSize
    ): Pair<Boolean, Boolean> {
        with(density) {
            val hasVertical = when (verticalPlacement) {
                VerticalPlacement.Top -> popupContentSize.height + paddingToAnchor.calculateTopPadding()
                    .toPx() <= anchorBounds.top

                VerticalPlacement.AlignedTop -> windowSize.height >= anchorBounds.top + paddingToAnchor.calculateTopPadding()
                    .toPx() + popupContentSize.height

                VerticalPlacement.Bottom -> windowSize.height >= anchorBounds.bottom + paddingToAnchor.calculateBottomPadding()
                    .toPx() + popupContentSize.height

                VerticalPlacement.AlignedBottom -> anchorBounds.bottom >= popupContentSize.height + paddingToAnchor.calculateBottomPadding()
                    .toPx()

                VerticalPlacement.Center -> {
                    val center = anchorBounds.center
                    val halfHeight = popupContentSize.height / 2
                    windowSize.height >= center.y + halfHeight && center.y - halfHeight >= 0
                }

                else -> false
            }
            val isLrt = layoutDirection == LayoutDirection.Ltr
            val hasHorizontal = when {
                (isLrt && horizontalPlacement == HorizontalPlacement.Start) || (!isLrt && horizontalPlacement == HorizontalPlacement.End) -> {
                    anchorBounds.left >= popupContentSize.width + paddingToAnchor.calculateLeftPadding(layoutDirection)
                        .toPx()
                }

                (!isLrt && horizontalPlacement == HorizontalPlacement.Start) || (isLrt && horizontalPlacement == HorizontalPlacement.End)
                -> {
                    windowSize.width >= anchorBounds.right + paddingToAnchor.calculateRightPadding(layoutDirection)
                        .toPx()
                }

                (isLrt && horizontalPlacement == HorizontalPlacement.AlignedStart) || (!isLrt && horizontalPlacement == HorizontalPlacement.AlignedEnd) -> {
                    windowSize.width >= anchorBounds.left + paddingToAnchor.calculateLeftPadding(layoutDirection)
                        .toPx() + popupContentSize.width
                }

                (!isLrt && horizontalPlacement == HorizontalPlacement.AlignedStart) || (isLrt && horizontalPlacement == HorizontalPlacement.AlignedEnd)
                -> {
                    anchorBounds.right - paddingToAnchor.calculateRightPadding(layoutDirection)
                        .toPx() - popupContentSize.width >= 0
                }

                horizontalPlacement == HorizontalPlacement.Center -> {
                    val center = anchorBounds.center
                    val halfWidth = popupContentSize.width / 2
                    windowSize.width >= center.x + halfWidth && center.x - halfWidth >= 0
                }

                else -> false
            }
            return hasHorizontal to hasVertical
        }
    }

    protected open fun Density.calculateTargetPlacement(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: Size
    ): Pair<HorizontalPlacement, VerticalPlacement> {
        return calculatePlacementByVertical(
            anchorBounds,
            windowSize,
            layoutDirection,
            popupContentSize
        )
    }

    private fun Density.calculatePlacementByVertical(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: Size
    ): Pair<HorizontalPlacement, VerticalPlacement> {
        val hasTopSpace = anchorBounds.top - paddingToAnchor.calculateTopPadding()
            .toPx() >= popupContentSize.height
        val hasBottomSpace = (windowSize.height - anchorBounds.bottom) - paddingToAnchor.calculateBottomPadding()
            .toPx() >= popupContentSize.height

        if (hasTopSpace) {
            return calculateAlignedStartOrEndOrCenter(
                anchorBounds,
                windowSize,
                layoutDirection,
                popupContentSize
            ) to VerticalPlacement.Top
        }
        if (hasBottomSpace) {
            return calculateAlignedStartOrEndOrCenter(
                anchorBounds,
                windowSize,
                layoutDirection,
                popupContentSize
            ) to VerticalPlacement.Bottom
        }
        return calculateAlignedStartOrEndOrCenter(
            anchorBounds,
            windowSize,
            layoutDirection,
            popupContentSize
        ) to calculateTopOrBottomPlacement(anchorBounds, windowSize, popupContentSize)
    }

    private fun calculateTopOrBottomPlacement(
        anchorBounds: IntRect,
        windowSize: IntSize,
        popupContentSize: Size
    ): VerticalPlacement {
        return with(density) {
            val hasTopSpace = anchorBounds.top - paddingToAnchor.calculateTopPadding()
                .toPx() >= popupContentSize.height
            val hasBottomSpace = (windowSize.height - anchorBounds.bottom) - paddingToAnchor.calculateBottomPadding()
                .toPx() >= popupContentSize.height
            when {
                hasTopSpace -> VerticalPlacement.Top
                hasBottomSpace -> VerticalPlacement.Bottom
                else -> VerticalPlacement.Top
            }
        }
    }

    private fun calculateAlignedStartOrEndOrCenter(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: Size
    ): HorizontalPlacement {
        val halfContentWidth = popupContentSize.width / 2f
        val center = anchorBounds.center
        val hasLeftSpace = center.x >= halfContentWidth
        val hasRightSpace = windowSize.width - center.x >= halfContentWidth
        return when {
            hasRightSpace && hasLeftSpace -> HorizontalPlacement.Center
            (hasLeftSpace && layoutDirection == LayoutDirection.Ltr) or
                    (hasRightSpace && layoutDirection == LayoutDirection.Rtl) -> HorizontalPlacement.Start

            hasRightSpace -> HorizontalPlacement.Center
            hasLeftSpace -> HorizontalPlacement.End
            else -> HorizontalPlacement.None
        }
    }

    private fun calculateStartOrEndPlacement(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: Size
    ): HorizontalPlacement {
        with(density) {
            val left = anchorBounds.left - paddingToAnchor.calculateLeftPadding(layoutDirection).toPx()
            val right = windowSize.width - anchorBounds.right - paddingToAnchor.calculateRightPadding(layoutDirection).toPx()
            val (start, end) = if (layoutDirection == LayoutDirection.Ltr) left to right else right to left
            return when {
                end >= popupContentSize.width -> HorizontalPlacement.End
                start >= popupContentSize.width -> HorizontalPlacement.Start
                start > end -> HorizontalPlacement.Start
                else -> HorizontalPlacement.End
            }
        }

    }

    protected fun calculatePlacementByHorizontal(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: Size
    ): Pair<HorizontalPlacement, VerticalPlacement> {
        val center = anchorBounds.center
        return calculateStartOrEndPlacement(
            anchorBounds,
            windowSize,
            layoutDirection,
            popupContentSize
        ) to calculateAlignedTopOrBottomOrCenter(
            anchorBounds,
            windowSize,
            center,
            popupContentSize
        )
    }

    private fun calculateAlignedTopOrBottomOrCenter(
        anchorBounds: IntRect,
        windowSize: IntSize,
        anchorCenter: IntOffset,
        popupContentSize: Size
    ): VerticalPlacement {
        val halfContentHeight = popupContentSize.height / 2f
        val hasAlignedTopSpace = windowSize.height - anchorBounds.top >= popupContentSize.height
        val hasAlignedBottomSpace = anchorBounds.bottom >= popupContentSize.height
        if (hasAlignedTopSpace) {
            return VerticalPlacement.AlignedTop
        }
        if (hasAlignedBottomSpace) {
            return VerticalPlacement.AlignedBottom
        }
        if (anchorCenter.y - halfContentHeight > 0) {
            return VerticalPlacement.Center
        }
        return VerticalPlacement.None
    }

    private fun transformPlacement(
        horizontalPlacement: HorizontalPlacement,
        verticalPlacement: VerticalPlacement
    ): FlyoutPlacement {
        return when (horizontalPlacement) {
            HorizontalPlacement.Start -> {
                when (verticalPlacement) {
                    VerticalPlacement.AlignedTop -> FlyoutPlacement.StartAlignedTop
                    VerticalPlacement.AlignedBottom -> FlyoutPlacement.StartAlignedBottom
                    else -> FlyoutPlacement.Start
                }
            }

            HorizontalPlacement.End -> {
                when (verticalPlacement) {
                    VerticalPlacement.AlignedTop -> FlyoutPlacement.EndAlignedTop
                    VerticalPlacement.AlignedBottom -> FlyoutPlacement.EndAlignedBottom
                    else -> FlyoutPlacement.End
                }
            }

            HorizontalPlacement.Center -> {
                when (verticalPlacement) {
                    VerticalPlacement.Top -> FlyoutPlacement.Top
                    VerticalPlacement.Bottom -> FlyoutPlacement.Bottom
                    else -> FlyoutPlacement.Full
                }
            }

            HorizontalPlacement.AlignedStart -> {
                when (verticalPlacement) {
                    VerticalPlacement.Top -> FlyoutPlacement.TopAlignedStart
                    VerticalPlacement.Bottom -> FlyoutPlacement.BottomAlignedStart
                    else -> FlyoutPlacement.Full
                }
            }

            HorizontalPlacement.AlignedEnd -> {
                when (verticalPlacement) {
                    VerticalPlacement.Top -> FlyoutPlacement.TopAlignedEnd
                    VerticalPlacement.Bottom -> FlyoutPlacement.BottomAlignedEnd
                    else -> FlyoutPlacement.Full
                }
            }

            else -> FlyoutPlacement.Full
        }
    }

    private fun transformPlacement(flyoutPlacement: FlyoutPlacement): Pair<HorizontalPlacement, VerticalPlacement> {
        return when (flyoutPlacement) {
            FlyoutPlacement.Top -> HorizontalPlacement.Center to VerticalPlacement.Top
            FlyoutPlacement.Bottom -> HorizontalPlacement.Center to VerticalPlacement.Bottom
            FlyoutPlacement.Start -> HorizontalPlacement.Start to VerticalPlacement.Center
            FlyoutPlacement.End -> HorizontalPlacement.End to VerticalPlacement.Center
            FlyoutPlacement.TopAlignedStart -> HorizontalPlacement.AlignedStart to VerticalPlacement.Top
            FlyoutPlacement.TopAlignedEnd -> HorizontalPlacement.AlignedEnd to VerticalPlacement.Top
            FlyoutPlacement.BottomAlignedStart -> HorizontalPlacement.AlignedStart to VerticalPlacement.Bottom
            FlyoutPlacement.BottomAlignedEnd -> HorizontalPlacement.AlignedEnd to VerticalPlacement.Bottom
            FlyoutPlacement.StartAlignedTop -> HorizontalPlacement.Start to VerticalPlacement.AlignedTop
            FlyoutPlacement.StartAlignedBottom -> HorizontalPlacement.Start to VerticalPlacement.AlignedBottom
            FlyoutPlacement.EndAlignedTop -> HorizontalPlacement.End to VerticalPlacement.AlignedTop
            FlyoutPlacement.EndAlignedBottom -> HorizontalPlacement.End to VerticalPlacement.AlignedBottom
            FlyoutPlacement.Full -> HorizontalPlacement.Center to VerticalPlacement.Center
            else -> HorizontalPlacement.None to VerticalPlacement.None
        }
    }

    @JvmInline
    protected value class HorizontalPlacement(
        private val value: Int
    ) {
        companion object {
            val Start = HorizontalPlacement(0)
            val Center = HorizontalPlacement(1)
            val End = HorizontalPlacement(2)
            val None = HorizontalPlacement(-1)
            val AlignedStart = HorizontalPlacement(3)
            val AlignedEnd = HorizontalPlacement(4)
        }
    }

    @JvmInline
    protected value class VerticalPlacement(
        private val value: Int
    ) {
        companion object {
            val Top = VerticalPlacement(0)
            val Center = VerticalPlacement(1)
            val Bottom = VerticalPlacement(2)
            val AlignedTop = VerticalPlacement(3)
            val AlignedBottom = VerticalPlacement(4)
            val None = VerticalPlacement(-1)
        }
    }
}
