package io.github.composefluent.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.LocalAcrylicPopupEnabled
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Delay
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.launch
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.resume
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalFluentApi::class, ExperimentalFoundationApi::class, InternalComposeUiApi::class)
class TooltipNavigationTest {
    @Test
    fun navigationKeepsItsItemAndFocusWhileTheTooltipFades() {
        val timer = HoverTimer()
        withScene(timer) { scene, recomposer ->
            val enabled = mutableStateOf(false)
            val requester = FocusRequester()
            var focused = false
            var mounts = 0
            var visible = false
            var anchorSize = IntSize.Zero
            scene.setContent {
                // The headless platform clips popups to (0, 0). Keep the hovered item away
                // from that corner so showing a popup does not trigger a mouse exit.
                Box(Modifier.offset(100.dp, 100.dp)) {
                    CompositionLocalProvider(LocalAcrylicPopupEnabled provides false) {
                        NavigationTooltipBox(
                            enabled = enabled.value,
                            tooltip = {
                                DisposableEffect(Unit) {
                                    visible = true
                                    onDispose { visible = false }
                                }
                                Box(Modifier.size(20.dp))
                            }
                        ) {
                            DisposableEffect(Unit) {
                                mounts++
                                onDispose {}
                            }
                            Box(
                                Modifier.size(48.dp, 40.dp).focusRequester(requester)
                                    .onFocusChanged { focused = it.isFocused }.focusable()
                                    .onGloballyPositioned { anchorSize = it.parentLayoutCoordinates!!.size }
                            )
                        }
                    }
                }
            }
            var frame = 0L
            val canvas = Canvas(ImageBitmap(300, 300))
            fun render(count: Int = 3) = repeat(count) {
                recomposer.performFrame(++frame * 16_000_000L)
                scene.measureAndLayout()
                scene.draw(canvas)
            }
            fun hover() {
                scene.sendPointerEvent(PointerEventType.Move, Offset(20f, 20f))
                scene.sendPointerEvent(PointerEventType.Move, Offset(120f, 120f))
            }
            render()
            requester.requestFocus()
            hover()
            render()
            assertFalse(timer.pending)
            assertFalse(visible)
            assertTrue(focused)
            assertEquals(IntSize(48, 40), anchorSize)

            enabled.value = true
            render()
            hover()
            render()
            assertTrue(timer.pending)
            timer.fire()
            render(16)
            assertTrue(visible)
            assertEquals(IntSize(48, 40), anchorSize)
            enabled.value = false
            render()
            assertTrue(visible)
            render(16)
            assertFalse(visible)
            assertTrue(focused)
            assertEquals(1, mounts)
        }
    }

    @Test
    fun publicTooltipStillAcceptsManualShowWhenInputIsDisabled() = withScene { scene, recomposer ->
        val state = TooltipState()
        lateinit var scope: CoroutineScope
        var visible = false
        scene.setContent {
            CompositionLocalProvider(LocalAcrylicPopupEnabled provides false) {
                scope = rememberCoroutineScope()
                TooltipBox(
                    state = state,
                    enabled = false,
                    tooltip = {
                        DisposableEffect(Unit) {
                            visible = true
                            onDispose { visible = false }
                        }
                        Box(Modifier.size(20.dp))
                    }
                ) { Box(Modifier.size(48.dp, 40.dp)) }
            }
        }
        var frame = 0L
        fun render() = repeat(16) {
            recomposer.performFrame(++frame * 16_000_000L)
            scene.measureAndLayout()
        }
        render()
        assertFalse(visible)
        val job = scope.launch { state.show() }
        render()
        assertTrue(visible)
        job.cancel()
        render()
        assertFalse(visible)
    }

    @OptIn(InternalCoroutinesApi::class)
    private class HoverTimer : CoroutineDispatcher(), Delay {
        private var hover: CancellableContinuation<Unit>? = null
        val pending get() = hover?.isActive == true

        override fun isDispatchNeeded(context: CoroutineContext) = false
        override fun dispatch(context: CoroutineContext, block: Runnable) = block.run()
        override fun scheduleResumeAfterDelay(timeMillis: Long, continuation: CancellableContinuation<Unit>) {
            if (timeMillis == 800L) hover = continuation
        }

        fun fire() = checkNotNull(hover).resume(Unit)
    }
}
