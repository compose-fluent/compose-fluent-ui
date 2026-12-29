package io.github.composefluent.component

import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.composefluent.ExperimentalFluentApi
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class, ExperimentalFluentApi::class)
class PopupLifecycleTest {
    @Test
    fun queuedAndCancelledDialogsCannotCompleteAnotherRequest() = runBlocking {
        val state = ContentDialogHostState()
        fun show() = async(start = CoroutineStart.UNDISPATCHED) { state.show("Title", "Text", "OK") }
        val first = show()
        val firstData = assertNotNull(state.currentData)
        val skipped = show()
        val second = show()
        skipped.cancelAndJoin()
        assertSame(firstData, state.currentData)
        first.cancelAndJoin()
        yield()
        val secondData = assertNotNull(state.currentData)
        assertNotSame(firstData, secondData)
        state.respond(firstData, ContentDialogButton.Close)
        yield()
        assertFalse(second.isCompleted)
        state.respond(secondData, ContentDialogButton.Primary)
        state.respond(secondData, ContentDialogButton.Close)
        assertEquals(ContentDialogButton.Primary, second.await())
        assertNull(state.currentData)
    }

    @Test
    fun cancelledDialogReleasesTheRequestAndFinishesItsExit() = withScene { scene, recomposer ->
        val state = ContentDialogHostState()
        scene.setContent { ContentDialogHost(state) }
        var time = 0L
        fun frame(): Float {
            recomposer.performFrame(++time * 16_000_000L)
            val image = ImageBitmap(300, 300)
            scene.draw(Canvas(image))
            return image.toPixelMap()[150, 150].alpha
        }
        runBlocking {
            val request = async(start = CoroutineStart.UNDISPATCHED) { state.show("Title", "Text", "OK") }
            repeat(24) { frame() }
            assertTrue(frame() > 0.9f)
            request.cancelAndJoin()
            assertNull(state.currentData)
            assertTrue(frame() > 0f)
            repeat(24) { frame() }
            assertEquals(0f, frame())
        }
    }

    @Test
    fun removingTheLastHostCancelsDisplayedAndQueuedRequestsAndAllowsReuse() = withScene { scene, recomposer ->
        val state = ContentDialogHostState()
        val mounted = mutableStateOf(true)
        scene.setContent { if (mounted.value) ContentDialogHost(state) }
        var time = 0L
        fun settle() = repeat(4) {
            recomposer.performFrame(++time * 16_000_000L)
            scene.measureAndLayout()
        }
        runBlocking {
            fun show() = async(start = CoroutineStart.UNDISPATCHED) { state.show("Title", "Text", "OK") }
            settle()
            val displayed = show()
            val queued = show()
            settle()
            assertNotNull(state.currentData)
            mounted.value = false
            settle()
            repeat(3) { yield() }
            assertTrue(displayed.isCancelled)
            assertTrue(queued.isCancelled)
            assertNull(state.currentData)
            mounted.value = true
            settle()
            val next = show()
            state.respond(assertNotNull(state.currentData), ContentDialogButton.Primary)
            assertEquals(ContentDialogButton.Primary, next.await())
        }
    }

    @Test
    fun ordinaryRowsUseOneCollectorAndCloseTheActiveSubmenuEvenDuringAPress() {
        for (useColumns in listOf(true, false)) withScene { scene, recomposer ->
            val parent = MutableInteractionSource()
            val events = MutableSharedFlow<Interaction>(extraBufferCapacity = 8)
            val leaf = object : MutableInteractionSource by MutableInteractionSource() {
                override val interactions = events
            }
            val changes = mutableListOf<Boolean>()
            val rows: @Composable MenuFlyoutScope.() -> Unit = {
                registerHoveredMenuItem(parent) { changes.add(it) }
                if (useColumns) {
                    MenuFlyoutItem(onClick = {}, text = {}, interaction = leaf)
                } else {
                    MenuFlyoutItem(selected = false, onSelectedChanged = {}, text = {}, interaction = leaf)
                }
            }
            val scope = MenuFlyoutScopeImpl()
            scene.setContent {
                if (useColumns) MenuFlyoutColumn(Modifier, rows) else scope.rows()
            }
            var time = 0L
            fun settle() = repeat(2) { recomposer.performFrame(++time * 16_000_000L) }
            settle()
            assertEquals(1, events.subscriptionCount.value)
            assertTrue(parent.tryEmit(HoverInteraction.Enter()))
            settle()
            assertTrue(events.tryEmit(PressInteraction.Press(Offset.Zero)))
            assertTrue(events.tryEmit(HoverInteraction.Enter()))
            settle()
            assertEquals(listOf(false), changes)
            assertEquals(1, events.subscriptionCount.value)
        }
    }

    @Test
    fun customMenuScopeStillRegistersOrdinaryRows() = withScene { scene, recomposer ->
        var registered: MutableInteractionSource? = null
        val source = MutableInteractionSource()
        val scope = object : MenuFlyoutScope {
            @Composable
            override fun registerHoveredMenuItem(
                interaction: MutableInteractionSource,
                onDelayedHoveredChanged: (hovered: Boolean) -> Unit
            ) {
                registered = interaction
            }
        }
        scene.setContent { scope.MenuFlyoutItem(onClick = {}, text = {}, interaction = source) }
        recomposer.performFrame(16_000_000L)
        assertSame(source, registered)
    }

    @Test
    fun teachingTipPreservesPreferredSidesAndFallbackOrder() {
        val center = IntRect(220, 220, 280, 280)
        val window = IntSize(500, 500)
        val size = IntSize(120, 80)
        fun provider(preferred: FlyoutPlacement) = TeachingTipPositionProvider(
            Density(1f), null, true, preferred, 4.dp
        )
        for (direction in LayoutDirection.entries) {
            for (preferred in FlyoutPlacement.entries) {
                val tip = provider(preferred)
                tip.calculatePosition(center, window, direction, size)
                val expected = if (preferred == FlyoutPlacement.Auto) FlyoutPlacement.Top else preferred
                assertEquals(expected, tip.targetPlacement)
                assertTrue(tip.applyAnimation)
            }
            val start = provider(FlyoutPlacement.Start)
            val ltr = direction == LayoutDirection.Ltr
            assertEquals(
                IntOffset(if (ltr) 100 else 280, 210),
                start.calculatePosition(center, window, direction, size)
            )
            assertEquals(if (ltr) TeachingTipTailEdge.Right else TeachingTipTailEdge.Left, start.tailEdge)
            val tip = provider(FlyoutPlacement.Auto)
            assertEquals(
                IntOffset(190, 64),
                tip.calculatePosition(IntRect(220, 4, 280, 64), window, direction, size)
            )
            assertEquals(FlyoutPlacement.Bottom, tip.targetPlacement)
            assertEquals(TeachingTipTailEdge.Top, tip.tailEdge)
            assertEquals(
                IntOffset(-30, -20),
                tip.calculatePosition(IntRect(20, 10, 40, 30), IntSize(60, 40), direction, size)
            )
            assertEquals(FlyoutPlacement.Full, tip.targetPlacement)
        }
    }
}
