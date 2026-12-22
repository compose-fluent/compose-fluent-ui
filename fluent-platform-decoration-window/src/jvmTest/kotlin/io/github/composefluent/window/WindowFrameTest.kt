package io.github.composefluent.window

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.platform.FontLoadResult
import androidx.compose.ui.window.rememberWindowState
import java.awt.EventQueue
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.security.MessageDigest
import java.util.HexFormat
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class WindowFrameTest {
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

    @Test
    fun nativeChecksumsMatchBundledLibraries() {
        for (arch in listOf("x86_64", "aarch64")) {
            for (resource in listOf("windows-$arch/fluent-window.dll", "macos-$arch/libfluent-window.dylib")) {
                val bytes = assertNotNull(javaClass.getResource(resource), resource).readBytes()
                val hash = assertNotNull(javaClass.getResource("$resource.sha256")).readText()
                assertEquals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)), hash)
            }
        }
    }

    private val callbacks = WindowCallbacks(object : LayoutHitTestOwner {
        override fun hitTest(x: Float, y: Float) = x < 40
    }) {}

    @Test
    fun fullScreenInsetsTrackTheSlideAtFractionalScale() {
        val density = Density(1.25f)
        for (step in 0..10) {
            val geometry = CaptionGeometry(density, 48.dp, step / 10f)
            assertEquals(step * 6, geometry.windowInsets.getTop(density))
            assertEquals(geometry.offset + 60, geometry.windowInsets.getTop(density))
            assertEquals((step * 6 - 20).coerceAtLeast(0), geometry.buttonInsets.getTop(density))
            val right = geometry.buttonInsets.getRight(density, LayoutDirection.Ltr)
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
        callbacks.maximize = Rect(548f, 0f, 594f, 32f)
        callbacks.captionHitTest = { if (it.x < 50) CaptionHitTest.Client else CaptionHitTest.Drag }
        assertEquals(1, callbacks.hitTest(45, 20))
        assertEquals(2, callbacks.hitTest(51, 20))
        assertEquals(1, callbacks.hitTest(510, 20))
        assertEquals(9, callbacks.hitTest(555, 20))
        assertEquals(1, callbacks.hitTest(610, 20))
        assertEquals(1, callbacks.hitTest(100, 50))
        callbacks.regions.add(CaptionRegion(CaptionHitTest.Client, 0).apply { bounds = callbacks.caption })
        assertEquals(1, callbacks.hitTest(51, 20))
        assertEquals(9, callbacks.hitTest(555, 20))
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

    @Test
    fun nativeWindowLifecycle() {
        val os = System.getProperty("os.name")
        if (os.startsWith("Mac")) {
            assertTrue(NativeWindow.loaded)
            NativeWindow.colorRevision()
            return
        }
        if (!os.startsWith("Windows") || GraphicsEnvironment.isHeadless()) return
        assertTrue(NativeWindow.loaded)
        assertFalse(NativeWindow.install(0, callbacks))
        EventQueue.invokeAndWait {
            val frame = ComposeWindow()
            try {
                frame.setSize(640, 480)
                frame.addNotify()
                val handle = frame.windowHandle
                assertTrue(NativeWindow.install(handle, callbacks))
                assertFalse(NativeWindow.install(handle, callbacks))
                val supported = NativeWindow.setBackdrop(handle, WindowsBackdrop.Mica.nativeType, false)
                for (material in listOf(WindowsBackdrop.MicaAlt, WindowsBackdrop.Acrylic)) {
                    assertEquals(supported, NativeWindow.setBackdrop(handle, material.nativeType, true))
                }
                assertFalse(NativeWindow.setBackdrop(handle, WindowsBackdrop.None.nativeType, false))
                NativeWindow.uninstall(handle)
                assertFalse(NativeWindow.setBackdrop(handle, WindowsBackdrop.Mica.nativeType, false))
                assertTrue(NativeWindow.install(handle, callbacks))
            } finally {
                frame.dispose()
            }
        }
    }
}
