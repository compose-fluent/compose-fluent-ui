package io.github.composefluent.component

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.composefluent.layout.overflow.OverflowPosition
import io.github.composefluent.layout.overflow.OverflowRow
import io.github.composefluent.layout.overflow.OverflowRowState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class OverflowRowMeasurementTest {
    private val padding = PaddingValues(start = 7.dp, end = 5.dp, top = 2.dp, bottom = 4.dp)

    @Test
    fun exactFitNeverComposesTheActionOrUsesItsHeight() = withScene { scene, recomposer ->
        val position = mutableStateOf(OverflowPosition.End)
        val state = OverflowRowState()
        var actionCompositions = 0
        var rowSize = IntSize.Zero
        scene.setContent {
            // Three items, two gaps, and both horizontal insets consume exactly 80 px.
            OverflowRow(
                modifier = Modifier.width(80.dp).onSizeChanged { rowSize = it },
                state = state,
                overflow = position.value,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = padding,
                overflowAction = {
                    actionCompositions++
                    Box(Modifier.size(20.dp, 32.dp))
                }
            ) {
                items(3) { Box(Modifier.size(20.dp, 10.dp)) }
            }
        }
        OverflowPosition.entries.forEachIndexed { index, edge ->
            position.value = edge
            recomposer.performFrame((index + 1) * 16_000_000L)
            scene.measureAndLayout()
            assertEquals(0, actionCompositions, edge.name)
            assertTrue(state.overflowRange.isEmpty(), edge.name)
            assertEquals(IntSize(80, 16), rowSize, edge.name)
        }
    }

    @Test
    fun exactFillWithPendingItemsMakesRoomForMoreInBothDirections() = withScene { scene, recomposer ->
        val position = mutableStateOf(OverflowPosition.End)
        val direction = mutableStateOf(LayoutDirection.Ltr)
        val state = OverflowRowState()
        var actionPosition = Offset.Unspecified
        var rowHeight = 0
        scene.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction.value) {
                val edge = position.value
                OverflowRow(
                    modifier = Modifier.width(80.dp).onSizeChanged { rowHeight = it.height },
                    state = state,
                    overflow = edge,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = padding,
                    overflowAction = {
                        Box(Modifier.size(20.dp, 14.dp).onGloballyPositioned {
                            actionPosition = it.positionInParent()
                        })
                    }
                ) {
                    items(5) { index ->
                        // The third measured item is displaced by More. Its height must not survive.
                        val tall = if (edge == OverflowPosition.Center) 1 else 2
                        Box(Modifier.size(20.dp, if (index == tall) 32.dp else 10.dp))
                    }
                }
            }
        }
        var frame = 0L
        for (layoutDirection in LayoutDirection.entries) {
            direction.value = layoutDirection
            for (edge in OverflowPosition.entries) {
                position.value = edge
                recomposer.performFrame(++frame * 16_000_000L)
                scene.measureAndLayout()
                val (range, x) = when (edge) {
                    OverflowPosition.Start -> (0..2) to 7f
                    OverflowPosition.Center -> (1..3) to 31f
                    OverflowPosition.End -> (2..4) to 55f
                }
                val expectedX = if (layoutDirection == LayoutDirection.Ltr) x else 80f - 20f - x
                assertEquals(range, state.overflowRange, "$layoutDirection $edge")
                assertEquals(Offset(expectedX, 2f), actionPosition, "$layoutDirection $edge")
                assertEquals(20, rowHeight, "$layoutDirection $edge")
            }
        }
    }

    @Test
    fun aFullRowWithNoSpacingHidesTheLastItemUntilWidthIsUnbounded() = withScene { scene, recomposer ->
        val unbounded = mutableStateOf(false)
        val state = OverflowRowState()
        var rowSize = IntSize.Zero
        scene.setContent {
            val scroll = rememberScrollState()
            val modifier = if (unbounded.value) Modifier.horizontalScroll(scroll) else Modifier
            Box(Modifier.width(60.dp).then(modifier)) {
                OverflowRow(
                    modifier = Modifier.onSizeChanged { rowSize = it },
                    state = state,
                    overflowAction = { Box(Modifier.size(20.dp)) }
                ) {
                    items(4) { Box(Modifier.size(20.dp)) }
                }
            }
        }
        recomposer.performFrame(16_000_000L)
        scene.measureAndLayout()
        assertEquals(2..3, state.overflowRange)
        assertEquals(IntSize(60, 20), rowSize)
        unbounded.value = true
        recomposer.performFrame(32_000_000L)
        scene.measureAndLayout()
        assertTrue(state.overflowRange.isEmpty())
        assertEquals(IntSize(80, 20), rowSize)
    }

    @Test
    fun secondaryActionReservesExactlyOneSlotAndSurvivesAnEmptyRow() = withScene { scene, recomposer ->
        val width = mutableStateOf(80)
        val count = mutableStateOf(2)
        val state = OverflowRowState()
        var actionPosition = Offset.Unspecified
        scene.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OverflowRow(
                    modifier = Modifier.size(width.value.dp, 36.dp),
                    state = state,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = padding,
                    alwaysShowOverflowAction = true,
                    overflowAction = {
                        Box(Modifier.size(20.dp, 14.dp).onGloballyPositioned {
                            actionPosition = it.positionInParent()
                        })
                    }
                ) {
                    items(count.value) { Box(Modifier.size(20.dp)) }
                }
            }
        }
        var frame = 0L
        fun measure() {
            recomposer.performFrame(++frame * 16_000_000L)
            scene.measureAndLayout()
        }
        measure()
        assertTrue(state.overflowRange.isEmpty())
        assertEquals(Offset(5f, 10f), actionPosition)
        width.value = 79
        measure()
        assertEquals(1..1, state.overflowRange)
        count.value = 0
        measure()
        assertTrue(state.overflowRange.isEmpty())
        assertEquals(Offset(5f, 10f), actionPosition)
    }
}
