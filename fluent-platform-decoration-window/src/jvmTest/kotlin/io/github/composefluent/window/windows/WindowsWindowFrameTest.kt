package io.github.composefluent.window.windows

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.FrameRecomposer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.platform.registerSkikoComposeImplementation
import androidx.compose.ui.scene.CanvasLayersComposeScene
import androidx.compose.ui.scene.ComposeScene
import androidx.compose.ui.text.platform.FontLoadResult
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.rememberWindowState
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import io.github.composefluent.window.*
import java.awt.EventQueue
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WindowsWindowFrameTest {
    @Test
    @OptIn(androidx.compose.ui.InternalComposeUiApi::class)
    fun windowsMenuComponentsMatchCaptionRowsAndSkipDisabledActions() {
        withMenuScene { scene, recomposer ->
            var clicks = 0
            scene.setContent {
                WindowsMenuDefaults(darkMode = true) {
                    Column(Modifier.width(IntrinsicSize.Max).padding(vertical = 3.dp)) {
                        WindowsMenuItem("Edit", enabled = false) { error("Disabled item was invoked") }
                        WindowsMenuSeparator()
                        WindowsMenuItem("Pin", checked = true, shortcut = "Ctrl+P", isDefault = true) { clicks++ }
                    }
                }
            }
            recomposer.performFrame(System.nanoTime())
            val size = scene.measureContent(Constraints(maxWidth = 480, maxHeight = 300))
            scene.measureAndLayout()
            assertEquals(IntSize(202, 3 + 32 + 1 + 32 + 3), size)
            val input = PopupSceneInput().apply { this.scene = scene }
            for (y in listOf(18, 35, 50)) {
                input.pointer(70, y, 1)
                input.pointer(70, y, 2)
            }
            assertEquals(1, clicks)
        }
    }

    @Test
    @OptIn(androidx.compose.ui.InternalComposeUiApi::class)
    fun windowsMenuHighlightFollowsPointerAfterClickAndClearsOnExit() {
        withMenuScene { scene, recomposer ->
            val clicks = mutableListOf<String>()
            val input = PopupSceneInput().apply { this.scene = scene }
            scene.setContent {
                CompositionLocalProvider(LocalMenuKeyboardMode provides input.keyboardMode) {
                    WindowsMenuDefaults(darkMode = false) {
                        Column(Modifier.width(202.dp)) {
                            WindowsMenuItem("Pin", checked = false) { clicks += "Pin" }
                            WindowsMenuItem("Edit") { clicks += "Edit" }
                        }
                    }
                }
            }
            fun assertHighlight(expectedRow: Int?) {
                recomposer.performFrame(System.nanoTime())
                scene.measureAndLayout()
                val bitmap = ImageBitmap(202, 64)
                scene.draw(Canvas(bitmap))
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.readPixels(pixels)
                // Sample the background between the rounded edge and the check column.
                for (row in 0..1) {
                    val alpha = pixels[(row * 32 + 16) * bitmap.width + 10] ushr 24
                    assertEquals(row == expectedRow, alpha > 0, "row=$row, expected highlight=$expectedRow")
                }
            }
            assertHighlight(null)
            input.pointer(70, 16, 0)
            input.pointer(70, 16, 1)
            input.pointer(70, 16, 2)
            assertEquals(listOf("Pin"), clicks)
            assertHighlight(0)
            input.pointer(70, 48, 0)
            assertHighlight(1)
            input.pointer(-1, -1, 3)
            assertHighlight(null)
            input.pointer(70, 16, 0)
            assertHighlight(0)
            input.key(KeyEvent(Key.Tab, KeyEventType.KeyDown))
            input.key(KeyEvent(Key.Tab, KeyEventType.KeyUp))
            // A redraw can generate another move without moving the pointer.
            input.pointer(70, 16, 0)
            assertHighlight(1)
            input.key(KeyEvent(Key.Enter, KeyEventType.KeyDown))
            input.key(KeyEvent(Key.Enter, KeyEventType.KeyUp))
            assertEquals(listOf("Pin", "Edit"), clicks)
            input.pointer(71, 16, 0)
            assertHighlight(0)
        }
    }

    @OptIn(androidx.compose.ui.InternalComposeUiApi::class)
    private fun withMenuScene(invalidate: () -> Unit = {}, block: (ComposeScene, FrameRecomposer) -> Unit) {
        EventQueue.invokeAndWait {
            registerSkikoComposeImplementation()
            val recomposer = FrameRecomposer(object : CoroutineDispatcher() {
                override fun isDispatchNeeded(context: CoroutineContext) = !EventQueue.isDispatchThread()
                override fun dispatch(context: CoroutineContext, block: Runnable) = EventQueue.invokeLater(block)
            }, invalidate)
            val scene = CanvasLayersComposeScene(recomposer, size = IntSize(480, 300),
                invalidateLayout = invalidate, invalidateDraw = invalidate)
            try {
                block(scene, recomposer)
            } finally {
                scene.close()
                recomposer.close()
            }
        }
    }

    @Test
    @OptIn(androidx.compose.ui.InternalComposeUiApi::class)
    fun popupSkipsRasterWorkForNonVisualRecompositionsButHonorsHostAndDrawChanges() {
        val redraw = PopupDrawRequests()
        withMenuScene(redraw::invalidate) { scene, recomposer ->
            val revision = mutableStateOf(0)
            val color = mutableStateOf(Color.Red)
            val content = Modifier.size(200.dp, 100.dp).drawBehind { drawRect(color.value) }
            var observed = -1
            scene.setContent {
                val current = revision.value
                SideEffect { observed = current }
                Box(content)
            }
            var frame = 0L
            var paints = 0
            PopupRaster(200, 100, Density(1f), LayoutDirection.Ltr).use { raster ->
                fun present() {
                    Snapshot.sendApplyNotifications()
                    assertTrue(redraw.frames.tryReceive().isSuccess)
                    recomposer.performFrame(++frame * 16_000_000L)
                    scene.measureContent(Constraints(maxWidth = 480, maxHeight = 300))
                    scene.measureAndLayout()
                    if (redraw.needsDraw(scene)) {
                        raster.draw { scene.draw(drawContext.canvas) }
                        paints++
                    }
                }
                redraw.updateHost()
                present()
                assertEquals(1, paints)
                for (i in 1..30) {
                    revision.value = i
                    present()
                    assertEquals(i, observed)
                }
                assertEquals(1, paints)
                color.value = Color.Blue
                present()
                assertEquals(2, paints)
                redraw.updateHost()
                redraw.invalidate()
                present()
                assertEquals(3, paints)
            }
        }
    }

    @Test
    fun applicationPopupSlotsMountAndDisposeIndependently() {
        if (!System.getProperty("os.name").startsWith("Windows") || GraphicsEnvironment.isHeadless()) return
        val first = mutableStateOf(true)
        val mounted = CountDownLatch(4)
        val closed = CountDownLatch(2)
        val active = mutableSetOf<String>()
        // A zero-size slot exercises composition without displaying a popup on the test desktop.
        @Composable
        fun Track(name: String) {
            DisposableEffect(name) {
                active.add(name)
                mounted.countDown()
                onDispose {
                    active.remove(name)
                    closed.countDown()
                }
            }
        }
        lateinit var frame: ComposeWindow
        try {
            EventQueue.invokeAndWait {
                frame = ComposeWindow()
                frame.setBounds(-30000, -30000, 640, 480)
                frame.isAutoRequestFocus = false
                frame.setContent {
                    WindowsTooltip(true, IntOffset.Zero) { Track("unhostedTip") }
                    WindowsContextMenu(true, IntOffset.Zero, {}) { Track("unhostedMenu") }
                    WindowFrame({}, rememberWindowState()) { _, _ ->
                        // Keep the real Windows host but avoid taking focus from the desktop.
                        val info = LocalWindowInfo.current
                        val focused = remember(info) {
                            object : WindowInfo by info {
                                override val isWindowFocused = true
                            }
                        }
                        CompositionLocalProvider(LocalWindowInfo provides focused) {
                            repeat(2) { index ->
                                val visible = index == 1 || first.value
                                val anchor = IntOffset(40 + 100 * index, 60)
                                WindowsTooltip(visible, anchor) { Track("tip$index") }
                                WindowsContextMenu(visible, anchor, {}) { Track("menu$index") }
                            }
                        }
                    }
                }
                frame.isVisible = true
            }
            assertTrue(mounted.await(10, TimeUnit.SECONDS))
            EventQueue.invokeAndWait {
                assertEquals(setOf("tip0", "menu0", "tip1", "menu1"), active)
                first.value = false
            }
            assertTrue(closed.await(10, TimeUnit.SECONDS))
            EventQueue.invokeAndWait { assertEquals(setOf("tip1", "menu1"), active) }
        } finally {
            EventQueue.invokeAndWait { frame.dispose() }
        }
    }

    @Test
    fun popupRasterPreservesCachedContentAndClearsOnlyDirtyRows() {
        PopupRaster(64, 40, Density(1f), LayoutDirection.Ltr).use { raster ->
            raster.draw { drawRect(androidx.compose.ui.graphics.Color.Red) }
            raster.snapshot().use { original ->
                raster.draw(w = 32, h = 36, top = 8, bottom = 16) {}
                raster.snapshot().use { updated ->
                    checkNotNull(updated.peekPixels()).use { pixels ->
                        assertEquals(org.jetbrains.skia.ColorType.BGRA_8888, pixels.info.colorType)
                        assertEquals(org.jetbrains.skia.ColorAlphaType.PREMUL, pixels.info.colorAlphaType)
                        assertEquals(0, pixels.getColor(12, 8))
                        assertEquals(0xffff0000.toInt(), pixels.getColor(12, 7))
                        assertEquals(0xffff0000.toInt(), pixels.getColor(12, 16))
                        assertEquals(0xffff0000.toInt(), pixels.getColor(32, 10))
                    }
                }
                checkNotNull(original.peekPixels()).use { assertEquals(0xffff0000.toInt(), it.getColor(12, 8)) }
            }
        }
    }

    @Test
    fun nativeCaptionBoundsInvalidateOnlyWhenGeometryChanges() {
        callbacks.close = Rect(20f, 0f, 66f, 32f)
        val revision = callbacks.hitRevision
        callbacks.close = Rect(20f, 0f, 66f, 32f)
        assertEquals(revision, callbacks.hitRevision)
        val bounds = callbacks.hitGeometry()
        callbacks.close = Rect.Zero
        assertTrue(revision != callbacks.hitRevision)
        assertEquals(listOf(20f, 0f, 66f, 32f), bounds.takeLast(4))
        assertEquals(List(4) { 0f }, callbacks.hitGeometry().takeLast(4))
    }

    @Test
    fun tooltipClearsBothTheButtonAndThePointer() {
        val work = IntRect(0, 0, 1920, 1040)
        val size = IntSize(100, 32)
        fun position(y: Int) = tooltipPosition(IntOffset(900, y), 100, 132, work, size, 20, 4)
        assertEquals(IntOffset(850, 136), position(101))
        assertEquals(IntOffset(850, 150), position(130))
    }

    @Test
    fun tooltipFlipsAboveTheCaptionWhenTheWorkAreaEnds() {
        val work = IntRect(0, 0, 1920, 1040)
        val size = IntSize(100, 32)
        fun position(top: Int) = tooltipPosition(IntOffset(700, top + 16), top, top + 32, work, size, 20, 4)
        assertEquals(IntOffset(650, 1008), position(972))
        assertEquals(IntOffset(650, 937), position(973))
        assertEquals(IntOffset(650, 964), position(1000))
    }

    @Test
    fun tooltipClampsOnlyToThePointerMonitorOnEitherEdge() {
        val work = IntRect(-1920, -200, 0, 840)
        fun position(x: Int) = tooltipPosition(IntOffset(x, -80), -100, -60, work, IntSize(120, 40), 25, 5)
        assertEquals(IntOffset(-1920, -55), position(-1910))
        assertEquals(IntOffset(-120, -55), position(-5))
        assertEquals(IntOffset(-460, -55), position(-400))
    }

    @Test
    fun menuBorderMatchesFlyoutAndClipsContentAtFractionalScales() = checkPopupBorder(8.dp)

    @Test
    fun tooltipBorderMatchesFlyoutAndClipsContentAtFractionalScales() = checkPopupBorder(4.dp)

    @Test
    fun windows10PopupHasSquareOpaqueCorners() = checkPopupBorder(0.dp)

    private fun checkPopupBorder(radius: androidx.compose.ui.unit.Dp) {
        for (scale in listOf(1f, 1.25f, 1.5f, 2f, 2.5f, 3f)) {
            for (dark in listOf(false, true)) {
                val bitmap = ImageBitmap(100, 100)
                CanvasDrawScope().draw(Density(scale), LayoutDirection.Ltr, Canvas(bitmap), Size(100f, 100f)) {
                    drawWindowsPopupSurface(dark, radius) { drawRect(androidx.compose.ui.graphics.Color.Red) }
                }
                val pixels = IntArray(100 * 100)
                bitmap.readPixels(pixels)
                val edge = kotlin.math.ceil(scale).toInt()
                val border = if (dark) 0xff242424.toInt() else 0xffd6d6d6.toInt()
                for (corner in listOf(0, 99, 9900, 9999)) {
                    assertEquals(if (radius == 0.dp) border else 0, pixels[corner])
                }
                for (i in 0 until 100) {
                    val expected = if (i in edge until 100 - edge) 0xffff0000.toInt() else border
                    assertEquals(expected, pixels[5000 + i], "horizontal scan, scale=$scale x=$i")
                    assertEquals(expected, pixels[i * 100 + 50], "vertical scan, scale=$scale y=$i")
                }
            }
        }
    }

    private val menuLabels = arrayOf("还原(&R)", "移动(&M)", "大小(&S)", "最小化(&N)", "最大化(&X)", "关闭(&C)\tAlt+F4")

    @Test
    fun windowMenuKeepsLocalizedLabelsAndSkipsUnavailableCommands() {
        val request = WindowMenuRequest(IntOffset.Zero, IntRect.Zero, true, menuLabels, 0b101001)
        val items = WindowContextMenuScope(request).build(null)
        val menu = WindowMenuState(items, true)
        assertEquals(WindowCommand.entries, items.map { it.command })
        assertEquals("关闭(C)", items.last().text)
        assertEquals("Alt+F4", items.last().shortcut)
        assertEquals(WindowCommand.Restore, menu.mnemonic('r')?.command)
        assertEquals(null, menu.mnemonic('X'))
        assertEquals(WindowCommand.Minimize, menu.next(items.first(), 1)?.command)
        assertEquals(WindowCommand.Close, menu.next(items.first(), -1)?.command)
        assertEquals(WindowCommand.Restore, menu.next(items.last(), 1)?.command)
    }

    @Test
    fun menuHoverWaitsForFinalGeometryAndRespectsPointerLeave() {
        val request = WindowMenuRequest(IntOffset.Zero, IntRect.Zero, false, menuLabels, 0b111111)
        val items = WindowContextMenuScope(request).build(null)
        for (above in listOf(false, true)) {
            val menu = WindowMenuState(items, false)
            menu.hitTest = { _, y -> items[y / 32] }
            menu.updateReveal(true, if (above) 64 else 0)
            menu.pointer(10, 5, 0)
            assertEquals(null, menu.selected)
            menu.updateReveal(true, if (above) 32 else 0)
            menu.pointer(10, 37, 0)
            assertEquals(null, menu.selected)
            menu.updateReveal(false, 0)
            assertEquals(items[if (above) 2 else 1], menu.selected)
            menu.pointer(10, 5, 0)
            assertEquals(items.first(), menu.selected)
        }
        val menu = WindowMenuState(items, false)
        menu.hitTest = { _, _ -> items.first() }
        menu.updateReveal(true, 0)
        menu.pointer(10, 5, 0)
        menu.pointer(0, 0, 3)
        menu.updateReveal(false, 0)
        assertEquals(null, menu.selected)
    }

    @Test
    fun customWindowMenuPreservesNativeCommandIdentityAndDispatchesOnce() {
        val request = WindowMenuRequest(IntOffset.Zero, IntRect.Zero, true, menuLabels, 0b111110)
        var clicks = 0
        val items = WindowContextMenuScope(request).build {
            separator()
            close()
            separator()
            separator()
            item("Disabled", enabled = false, mnemonic = 'D') { error("disabled") }
            restore()
            item("Pin", checked = true, shortcut = "Ctrl+P", mnemonic = 'P') { clicks++ }
            separator()
        }
        assertEquals(listOf(false, true, false, false), items.map { it.separatorBefore })
        assertEquals(WindowCommand.Close, items.first().command)
        assertFalse(items[2].enabled)
        val menu = WindowMenuState(items, true)
        assertEquals(null, menu.mnemonic('d'))
        val pin = items.last()
        assertEquals(pin, menu.next(menu.selected, 1))
        assertEquals(pin, menu.mnemonic('p'))
        assertEquals("Ctrl+P", pin.shortcut)
        assertEquals(true, pin.checked)
        menu.hitTest = { _, _ -> pin }
        menu.pointer(20, 20, 1)
        menu.pointer(20, 20, 2)
        menu.dismiss(items.first())
        assertEquals(pin, menu.command)
        menu.command?.onClick?.invoke()
        assertEquals(1, clicks)
    }

    @Test
    fun customOnlyMenuRespectsSeparatorsAndScrollsToKeyboardSelection() {
        val request = WindowMenuRequest(IntOffset.Zero, IntRect.Zero, false, menuLabels, 0)
        val items = WindowContextMenuScope(request).build {
            repeat(8) { item("Action $it") {}; separator() }
        }
        val layout = WindowMenuLayout(items, row = 32, pad = 3, line = 1, maxHeight = 100)
        assertEquals(100, layout.height)
        assertEquals(null, layout.at(35))
        assertEquals(items[1], layout.at(36))
        layout.reveal(items.last())
        assertEquals(items.last(), layout.at(layout.scroll + 90))
        layout.wheel(-1)
        assertEquals(items[6], layout.at(layout.scroll + 90))
        layout.reveal(items.first())
        assertEquals(0, layout.scroll)
    }

    @Test
    fun windowMenuUsesScreenCoordinatesAndReleasesCaptionHitTestingOnDismiss() {
        val frame = callbacks
        frame.caption = Rect(0f, 0f, 800f, 72f)
        frame.maximize = Rect(660f, 0f, 730f, 48f)
        assertEquals(9, frame.hitTest(690, 20))
        val bounds = intArrayOf(12, 34, 0, 0, 1920, 1080)
        assertTrue(frame.windowMenu(bounds, false, menuLabels, 0b111110))
        assertEquals(IntOffset(12, 34), frame.menu?.position)
        assertEquals(1, frame.hitTest(690, 20))
        frame.menu = null
        assertEquals(9, frame.hitTest(690, 20))
        assertTrue(frame.windowMenu(bounds, true, menuLabels, 0b111110))
        assertEquals(IntOffset(12, 106), frame.menu?.position)
    }

    @Test
    fun rtlMenuAlignsToRightEdgeAndFlipsAtLeftMonitorBoundary() {
        val work = IntRect(-1920, 0, 0, 1040)
        val size = IntSize(202, 199)
        val menu = WindowMenuPosition(IntOffset(-45, 80), work, size, LayoutDirection.Rtl)
        assertEquals(-247, menu.x)
        assertEquals(182f, menu.fromStart(20f))
        assertEquals(98f, menu.fromStart(44f, 60))
        assertEquals(16f, menu.fromStart(141f, 45))
        val flipped = WindowMenuPosition(IntOffset(-1910, 80), work, size, LayoutDirection.Rtl)
        assertEquals(-1910, flipped.x)
    }

    @Test
    fun windowMenuFlipsAtMonitorEdgesAndKeepsAnchorDuringSlide() {
        val work = IntRect(-1920, 0, 0, 1040)
        val size = IntSize(202, 199)
        val up = WindowMenuPosition(IntOffset(-50, 980), work, size)
        assertTrue(up.above)
        assertEquals(-252, up.x)
        assertEquals(781, up.top(199))
        assertEquals(880, up.top(100))
        val down = WindowMenuPosition(IntOffset(-1920, 120), work, size)
        assertFalse(down.above)
        assertEquals(120, down.top(100))
        assertEquals(-99, down.contentOffset(100))
    }

    @Test
    fun tooltipSlideUsesCubicEaseOut() {
        assertEquals(0f, CaptionSlideEasing.transform(0f))
        assertEquals(.875f, CaptionSlideEasing.transform(.5f))
        assertEquals(1f, CaptionSlideEasing.transform(1f))
    }

    @Test
    fun tooltipResumesFromInterruptedSnapFadeWithoutFlashing() {
        assertEquals(1f, captionSlideOpacity(1f, .5f, snapTarget = true))
        val interrupted = captionSlideOpacity(1f, .875f, snapTarget = true)
        assertEquals(.375f, interrupted)
        assertEquals(interrupted, captionSlideOpacity(interrupted, 0f, snapTarget = false))
        assertEquals(1f, captionSlideOpacity(interrupted, 1f, snapTarget = false))
        assertEquals(0f, captionSlideOpacity(1f, 1f, snapTarget = true))
    }

    @Test
    fun onlySnapTargetsDeferToTheEnabledWindows11Flyout() {
        for (action in Action.entries) {
            assertFalse(action.usesSnapFlyout(legacyFrame = true, snapEnabled = true))
            assertFalse(action.usesSnapFlyout(legacyFrame = false, snapEnabled = false))
            assertEquals(action == Action.Maximize || action == Action.Restore,
                action.usesSnapFlyout(legacyFrame = false, snapEnabled = true))
        }
    }

    @Test
    fun tooltipUsesSystemHoverTimeAndShorterReshowDelay() {
        assertEquals(600L, tooltipDelay(400, 199))
        assertEquals(800L, tooltipDelay(400, 200))
        assertEquals(500L, tooltipDelay(250, 1000))
    }

    @Test
    fun windowsCaptionLabelsAndSettingsAreAvailable() {
        if (!System.getProperty("os.name").startsWith("Windows")) return
        assertTrue(NativeWindow.loaded)
        val labels = windowsCaptionLabels()
        assertEquals(Action.entries.toSet(), labels.keys)
        assertTrue(labels.values.all { it.isNotBlank() })
        val (hover, seconds, _) = NativeWindow.tooltipSettings()
        assertTrue(hover >= 0)
        assertTrue(seconds > 0)
    }

    private val callbacks = WindowCallbacks(object : LayoutHitTestOwner {
        override fun hitTest(x: Float, y: Float) = x < 40
    }) {}

    @Test
    fun queuedMenuInputIsIgnoredAfterReopening() {
        val events = mutableListOf<Int>()
        EventQueue.invokeAndWait {
            callbacks.menuTargets[CaptionMenuId] = WindowPopupInput { _, _, action -> events += action }
            callbacks.menuPointer(CaptionMenuId, 1, 1, 1)
            callbacks.menuTargets[CaptionMenuId] = WindowPopupInput { _, _, action -> events += action }
        }
        EventQueue.invokeAndWait { assertTrue(events.isEmpty()) }
    }

    @Test
    fun simultaneousMenusRouteInputAndDisposeIndependently() {
        val first = mutableListOf<Int>()
        val second = mutableListOf<Int>()
        callbacks.caption = Rect(0f, 0f, 800f, 48f)
        callbacks.maximize = Rect(660f, 0f, 710f, 32f)
        EventQueue.invokeAndWait {
            callbacks.menuTargets[3L] = WindowPopupInput { _, _, action -> first += action }
            callbacks.menuTargets[4L] = WindowPopupInput { _, _, action -> second += action }
            callbacks.menuPointer(3L, 3, 4, 1)
            callbacks.menuPointer(4L, 3, 4, 0)
        }
        EventQueue.invokeAndWait {
            callbacks.menuTargets.remove(3L)
            assertEquals(1, callbacks.hitTest(680, 15))
            callbacks.menuPointer(3L, 3, 4, 2)
            callbacks.menuPointer(4L, 3, 4, 1)
            callbacks.menuPointer(4L, 3, 4, 2)
        }
        EventQueue.invokeAndWait {
            assertEquals(listOf(1), first)
            assertEquals(listOf(0, 1, 2), second)
            callbacks.menuTargets.remove(4L)
            assertEquals(9, callbacks.hitTest(680, 15))
        }
    }

    @Test
    fun fullScreenInsetsTrackTheSlideAtFractionalScale() {
        val density = Density(1.25f)
        var progress = 0f
        val geometry = CaptionGeometry(density, 48.dp) { progress }
        val bar = geometry.windowInsets
        val buttons = geometry.buttonInsets
        for (step in 0..10) {
            progress = step / 10f
            assertTrue(bar === geometry.windowInsets && buttons === geometry.buttonInsets)
            assertEquals(step * 6, geometry.windowInsets.getTop(density))
            assertEquals(geometry.offset + 60, geometry.windowInsets.getTop(density))
            assertEquals((step * 6 - 20).coerceAtLeast(0), geometry.buttonInsets.getTop(density))
            val right = geometry.buttonInsets.getRight(density, LayoutDirection.Ltr)
            assertEquals(0, geometry.buttonInsets.getLeft(density, LayoutDirection.Ltr))
            assertEquals(right, geometry.buttonInsets.getLeft(density, LayoutDirection.Rtl))
            assertEquals(0, geometry.buttonInsets.getRight(density, LayoutDirection.Rtl))
            if (step == 0) assertEquals(0, right)
            if (step == 10) assertEquals(174, right)
        }
    }

    @Test
    fun fullScreenEdgeUsesOnePhysicalPixelAndStaysOpenAcrossTheBar() {
        val caption = FullScreenCaption()
        for (height in listOf(48f, 72f, 96f)) {
            caption.move(1f, height)
            assertFalse(caption.visible)
            caption.move(.99f, height)
            assertTrue(caption.visible)
            caption.move(height - 1f, height)
            assertTrue(caption.visible)
            caption.move(height, height)
            assertFalse(caption.visible)
            caption.move(0f, height)
            assertTrue(caption.visible)
            caption.hide()
            assertFalse(caption.visible)
        }
    }

    @Test
    fun onlyEmptyCaptionSpaceDrags() {
        callbacks.caption = Rect(0f, 0f, 640f, 48f)
        callbacks.maximize = Rect(548f, 0f, 594f, 32f)
        assertEquals(1, callbacks.hitTest(12, 15))
        assertEquals(2, callbacks.hitTest(100, 47))
        assertEquals(1, callbacks.hitTest(100, 48))
        assertEquals(9, callbacks.hitTest(550, 20))
    }

    @Test
    fun explicitRegionsOverridePointerInputAndFollowLayout() {
        callbacks.caption = Rect(0f, 0f, 640f, 48f)
        val surface = CaptionRegion(CaptionHitTest.Drag, 0).apply { bounds = callbacks.caption }
        val button = CaptionRegion(CaptionHitTest.Client, 0).apply { bounds = Rect(10f, 0f, 30f, 40f) }
        callbacks.regions.add(button)
        callbacks.regions.add(surface)
        // The fake layout reports pointer input everywhere left of x=40.
        assertEquals(2, callbacks.hitTest(5, 12))
        assertEquals(1, callbacks.hitTest(20, 12))
        button.bounds = Rect(100f, 0f, 130f, 40f)
        assertEquals(2, callbacks.hitTest(20, 12))
        assertEquals(1, callbacks.hitTest(110, 12))
        val override = CaptionRegion(CaptionHitTest.Auto, 1).apply { bounds = callbacks.caption }
        callbacks.regions.add(override)
        assertEquals(1, callbacks.hitTest(20, 12))
        assertEquals(2, callbacks.hitTest(110, 12))
        callbacks.regions.remove(override)
        callbacks.regions.remove(button)
        assertEquals(2, callbacks.hitTest(110, 12))
    }

    @Test
    fun windowPolicyCannotOverrideButtonsSnapOrContent() {
        callbacks.caption = Rect(0f, 0f, 640f, 48f)
        callbacks.controls = Rect(502f, 0f, 640f, 32f)
        callbacks.minimize = Rect(502f, 0f, 548f, 32f)
        callbacks.maximize = Rect(548f, 0f, 594f, 32f)
        callbacks.close = Rect(594f, 0f, 640f, 32f)
        callbacks.captionHitTest = { if (it.x < 50) CaptionHitTest.Client else CaptionHitTest.Drag }
        assertEquals(1, callbacks.hitTest(45, 20))
        assertEquals(2, callbacks.hitTest(51, 20))
        assertEquals(8, callbacks.hitTest(510, 20))
        assertEquals(9, callbacks.hitTest(555, 20))
        assertEquals(20, callbacks.hitTest(610, 20))
        assertEquals(1, callbacks.hitTest(100, 50))
        callbacks.regions.add(CaptionRegion(CaptionHitTest.Client, 0).apply { bounds = callbacks.caption })
        assertEquals(1, callbacks.hitTest(51, 20))
        assertEquals(9, callbacks.hitTest(555, 20))
        assertEquals(8, callbacks.hitTest(510, 20))
        assertEquals(20, callbacks.hitTest(610, 20))
    }

    @Test
    fun fullScreenEdgeAndButtonsTakePriorityOverModalInput() {
        val frame = WindowCallbacks(object : LayoutHitTestOwner {
            override fun hitTest(x: Float, y: Float): Boolean = error("No Compose hit test in fullscreen")
        }) {}
        frame.fullScreenHeight = 48f
        frame.controls = Rect(0f, 0f, 138f, 32f)
        frame.close = Rect(0f, 0f, 46f, 32f)
        frame.maximize = Rect(46f, 0f, 92f, 32f)
        frame.minimize = Rect(92f, 0f, 138f, 32f)
        assertEquals(1, frame.hitTest(70, 1))
        assertFalse(frame.overlay.visible)
        assertEquals(18, frame.hitTest(300, 0))
        assertTrue(frame.overlay.visible)
        assertEquals(20, frame.hitTest(20, 14))
        assertEquals(19, frame.hitTest(70, 14))
        assertEquals(8, frame.hitTest(100, 14))
        assertEquals(1, frame.hitTest(70, 48))
        assertFalse(frame.overlay.visible)
        assertEquals(1, frame.hitTest(70, 14))
    }

    @Test
    fun modalScrimAllowsCaptionDragButKeepsInteractiveChildren() {
        if (!System.getProperty("os.name").startsWith("Windows") || GraphicsEnvironment.isHeadless()) return
        val ready = CountDownLatch(1)
        lateinit var frame: ComposeWindow
        lateinit var owner: LayoutHitTestOwner
        try {
            EventQueue.invokeAndWait {
                frame = ComposeWindow()
                frame.setBounds(-30000, -30000, 640, 480)
                frame.isAutoRequestFocus = false
                frame.setContent {
                    owner = rememberLayoutHitTestOwner()
                    Box(Modifier.fillMaxSize().pointerInput(Unit) {}) {
                        Popup(alignment = Alignment.TopStart, properties = PopupProperties(focusable = true)) {
                            Box(Modifier.fillMaxSize().pointerInput(Unit) {}) {
                                Box(Modifier.size(32.dp).pointerInput(Unit) {}
                                    .onGloballyPositioned { ready.countDown() })
                            }
                        }
                    }
                }
                frame.isVisible = true
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS))
            assertFalse(owner.hitTest(250f, 12f), "The modal scrim must not block caption drag")
            assertTrue(owner.hitTest(10f, 12f), "Keep interactive popup children clickable")
        } finally {
            EventQueue.invokeAndWait { frame.dispose() }
        }
    }

    @Test
    @OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
    fun windowsFrameSuppliesInsets() {
        if (!System.getProperty("os.name").startsWith("Windows") || GraphicsEnvironment.isHeadless()) return
        val ready = CountDownLatch(1)
        var resolved: String? = null
        lateinit var frame: ComposeWindow
        try {
            EventQueue.invokeAndWait {
                frame = ComposeWindow()
                frame.setBounds(-30000, -30000, 640, 480)
                frame.isAutoRequestFocus = false
                frame.setContent {
                    val resolver = LocalFontFamilyResolver.current
                    resolved = rememberCaptionFont()?.let {
                        (resolver.resolve(it).value as FontLoadResult).typeface?.familyName
                    }
                    WindowFrame({}, rememberWindowState(), title = "Test") { bar, controls ->
                        val density = LocalDensity.current
                        if (bar.getTop(density) > 0 && controls.getTop(density) > 0) {
                            SideEffect { ready.countDown() }
                        }
                    }
                }
                frame.isVisible = true
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS), "No custom window insets")
            if ("Segoe Fluent Icons" in GraphicsEnvironment.getLocalGraphicsEnvironment().availableFontFamilyNames) {
                assertEquals("Segoe Fluent Icons", resolved)
            }
        } finally {
            EventQueue.invokeAndWait { frame.dispose() }
        }
    }

    @Test
    fun pointerInputSurfaceWithInteractiveChildPublishesClippedRegions() {
        if (!System.getProperty("os.name").startsWith("Windows") || GraphicsEnvironment.isHeadless()) return
        val laidOut = CountDownLatch(1)
        lateinit var frame: ComposeWindow
        lateinit var regions: CaptionRegions
        try {
            EventQueue.invokeAndWait {
                frame = ComposeWindow()
                frame.setBounds(-30000, -30000, 640, 480)
                frame.isAutoRequestFocus = false
                frame.setContent {
                    WindowFrame({}, rememberWindowState()) { bar, _ ->
                        if (bar.getTop(LocalDensity.current) > 0) {
                            regions = requireNotNull(LocalCaptionRegions.current)
                            Box(Modifier.size(240.dp, 48.dp).pointerInput(Unit) {}
                                .captionHitTest(CaptionHitTest.Drag)) {
                                Box(Modifier.size(32.dp).captionHitTest(CaptionHitTest.Client)
                                    .onGloballyPositioned { laidOut.countDown() })
                            }
                        }
                    }
                }
                frame.isVisible = true
            }
            assertTrue(laidOut.await(10, TimeUnit.SECONDS))
            EventQueue.invokeAndWait {
                assertEquals(CaptionHitTest.Client, regions.at(Offset(12f, 12f)))
                assertEquals(CaptionHitTest.Drag, regions.at(Offset(150f, 12f)))
                assertEquals(null, regions.at(Offset(-1f, 12f)))
            }
        } finally {
            EventQueue.invokeAndWait { frame.dispose() }
        }
        assertEquals(null, regions.at(Offset(12f, 12f)))
    }

    @Test
    fun borderlessFullScreenRestoresWindowPlacement() {
        if (!System.getProperty("os.name").startsWith("Windows") || GraphicsEnvironment.isHeadless()) return
        assertTrue(NativeWindow.loaded)
        lateinit var frame: ComposeWindow
        EventQueue.invokeAndWait {
            frame = ComposeWindow()
            frame.setBounds(75, 83, 654, 481)
            frame.isVisible = true
            assertTrue(NativeWindow.install(frame.windowHandle, callbacks))
        }
        try {
            for (placement in listOf(Frame.NORMAL, Frame.MAXIMIZED_BOTH, Frame.NORMAL)) {
                EventQueue.invokeAndWait { frame.extendedState = placement }
                java.awt.Toolkit.getDefaultToolkit().sync()
                EventQueue.invokeAndWait {
                    val before = frame.bounds
                    val handle = frame.windowHandle
                    NativeWindow.setFullScreen(handle, true, true)
                    assertEquals(frame.graphicsConfiguration.bounds, frame.bounds)
                    NativeWindow.setFullScreen(handle, false, true)
                    assertEquals(before, frame.bounds)
                    assertEquals(placement, frame.extendedState)
                }
            }
        } finally {
            EventQueue.invokeAndWait { frame.dispose() }
        }
    }

    @Test
    fun skikoClientOriginTracksNativeInset() {
        if (!System.getProperty("os.name").startsWith("Windows") || GraphicsEnvironment.isHeadless()) return
        EventQueue.invokeAndWait {
            val frame = ComposeWindow()
            try {
                frame.setBounds(-30000, -30000, 640, 480)
                frame.isAutoRequestFocus = false
                frame.setContent { Box(Modifier.size(40.dp)) }
                frame.isVisible = true
                val handle = frame.windowHandle
                val canvas = requireNotNull(frame.findSkiaLayer()).contentHandle
                assertTrue(NativeWindow.install(handle, callbacks))
                assertEquals(1, NativeWindow.setCanvasInset(handle, canvas, true))
                assertEquals(0, NativeWindow.setCanvasInset(handle, canvas, false))
                NativeWindow.uninstall(handle)
            } finally {
                frame.dispose()
            }
        }
    }
}
