package io.github.composefluent.window

import androidx.compose.ui.awt.ComposeWindow
import io.github.composefluent.window.macos.MacColorNotifications
import io.github.composefluent.window.macos.macColorNotifications
import io.github.composefluent.window.windows.LayoutHitTestOwner
import io.github.composefluent.window.windows.WindowCallbacks
import java.awt.EventQueue
import java.awt.GraphicsEnvironment
import java.security.MessageDigest
import java.util.HexFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class WindowFrameTest {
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
    fun nativeWindowLifecycle() {
        val os = System.getProperty("os.name")
        if (os.startsWith("Mac")) {
            assertTrue(NativeWindow.loaded)
            macColorNotifications.subscribe {}.invoke()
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
                val origin = assertNotNull(NativeWindow.popupScreenInfo(handle, 0, 0))
                val anchor = assertNotNull(NativeWindow.popupScreenInfo(handle, 123, 45))
                assertEquals(123, anchor[0] - origin[0])
                assertEquals(45, anchor[1] - origin[1])
                assertTrue(anchor[3] < anchor[5] && anchor[4] < anchor[6])
                val supported = NativeWindow.setBackdrop(handle, WindowsBackdrop.Mica.nativeType, false)
                for (material in listOf(WindowsBackdrop.MicaAlt, WindowsBackdrop.Acrylic)) {
                    assertEquals(supported, NativeWindow.setBackdrop(handle, material.nativeType, true))
                }
                assertFalse(NativeWindow.setBackdrop(handle, WindowsBackdrop.None.nativeType, false))
                NativeWindow.uninstall(handle)
                assertEquals(null, NativeWindow.popupScreenInfo(handle, 0, 0))
                assertFalse(NativeWindow.setBackdrop(handle, WindowsBackdrop.Mica.nativeType, false))
                assertTrue(NativeWindow.install(handle, callbacks))
            } finally {
                frame.dispose()
            }
        }
    }

    @Test
    fun colorNotificationsCoalesceAndRespectWindowDisposal() {
        val notifications = MacColorNotifications()
        var calls = 0
        EventQueue.invokeAndWait {
            notifications.subscribe { calls++ }
            val remove = notifications.subscribe { calls += 10 }
            repeat(5) { notifications.run() }
            remove()
        }
        EventQueue.invokeAndWait { assertEquals(1, calls) }
    }
}
