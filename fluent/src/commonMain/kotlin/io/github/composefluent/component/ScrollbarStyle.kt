@file:OptIn(ExperimentalFoundationStyleApi::class, ExperimentalFluentApi::class)

package io.github.composefluent.component

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.style.CommonStyle
import androidx.compose.foundation.style.CustomStyle
import androidx.compose.foundation.style.CustomStyleScope
import androidx.compose.foundation.style.ExperimentalFoundationStyleApi
import androidx.compose.foundation.style.StyleResolver
import androidx.compose.foundation.style.stylePropertyOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.composefluent.ExperimentalFluentApi

/**
 * A reusable Foundation style for [scrollbar]. Properties apply only to the overlay.
 * Vertical bars default to [Alignment.End] and horizontal bars to [Alignment.Bottom].
 */
@ExperimentalFluentApi
fun interface ScrollbarStyle : CustomStyle<ScrollbarStyleScope> {
    companion object : ScrollbarStyle {
        override fun ScrollbarStyleScope.applyStyle() {}
    }
}

private val HorizontalAlignment = stylePropertyOf<Alignment.Horizontal>("scrollbarHorizontalAlignment") { Alignment.End }
private val VerticalAlignment = stylePropertyOf<Alignment.Vertical>("scrollbarVerticalAlignment") { Alignment.Bottom }
private val TrackPadding = stylePropertyOf("scrollbarPadding") { PaddingValues(0.dp) }

/** Configuration for the scrollbar track, independent of the scrollable content's layout. */
@ExperimentalFluentApi
class ScrollbarStyleScope internal constructor(scope: CustomStyleScope) : CustomStyleScope by scope {
    /** Position a vertical bar. Use AbsoluteAlignment.Left or Right for a fixed physical side. */
    fun alignment(value: Alignment.Horizontal) = HorizontalAlignment.provide(value)

    /** Position a horizontal bar without changing its scroll direction. */
    fun alignment(value: Alignment.Vertical) = VerticalAlignment.provide(value)

    /** Inset the track and its hit target. Start and end follow the layout direction. */
    fun padding(values: PaddingValues) = TrackPadding.provide(values)

    fun padding(all: Dp) = padding(PaddingValues(all))

    fun padding(horizontal: Dp = 0.dp, vertical: Dp = 0.dp) =
        padding(PaddingValues(horizontal = horizontal, vertical = vertical))
}

internal fun ScrollbarStyle.toCommonStyle(): CommonStyle = CommonStyle {
    val scope = ScrollbarStyleScope(this)
    with(this@toCommonStyle) { scope.applyStyle() }
}

internal data class ScrollbarLayout(
    val orientation: Orientation,
    val style: ScrollbarStyle,
    val resolver: StyleResolver?,
) {
    fun resolve(): ScrollbarPlacement = resolver?.resolve {
        when (orientation) {
            Orientation.Vertical -> ScrollbarPlacement.Vertical(HorizontalAlignment.value, TrackPadding.value)
            Orientation.Horizontal -> ScrollbarPlacement.Horizontal(VerticalAlignment.value, TrackPadding.value)
        }
    } ?: when (orientation) {
        Orientation.Vertical -> DefaultVertical
        Orientation.Horizontal -> DefaultHorizontal
    }

    private companion object {
        val DefaultVertical = ScrollbarPlacement.Vertical(Alignment.End, PaddingValues(0.dp))
        val DefaultHorizontal = ScrollbarPlacement.Horizontal(Alignment.Bottom, PaddingValues(0.dp))
    }
}
