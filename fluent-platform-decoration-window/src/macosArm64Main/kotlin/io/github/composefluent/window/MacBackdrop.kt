package io.github.composefluent.window

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.WindowScope
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AppKit.NSAppearance
import platform.AppKit.NSAppearanceNameAqua
import platform.AppKit.NSAppearanceNameDarkAqua
import platform.AppKit.NSColor
import platform.AppKit.NSView
import platform.AppKit.NSViewHeightSizable
import platform.AppKit.NSViewWidthSizable
import platform.AppKit.NSVisualEffectBlendingMode
import platform.AppKit.NSVisualEffectState
import platform.AppKit.NSVisualEffectView

/**
 * Installs an AppKit material beneath the Compose layer on Kotlin/Native and
 * clears Skiko's opaque frame before the window content draws.
 *
 * Call this in the window scope before a blur source such as Haze records its
 * children. Keep [WindowFrame]'s inline backdrop disabled so the clear operation
 * stays outside the recorded layer and blurred popups retain their background.
 *
 * [material] defaults to [MacOSBackdrop.Sidebar]. Switching to [MacOSBackdrop.None]
 * removes the effect and stops clearing the frame. [darkMode] follows the system
 * unless the app supplies its own theme setting.
 */
@OptIn(ExperimentalForeignApi::class)
@ExperimentalWindowApi
@Composable
fun WindowScope.MacBackdrop(
    darkMode: Boolean = isSystemInDarkTheme(),
    material: MacOSBackdrop = MacOSBackdrop.Sidebar
) {
    if (material == MacOSBackdrop.None) return
    val content = remember(window) { window.contentView } ?: return
    val effect = remember(window) {
        NSVisualEffectView(content.bounds).apply {
            blendingMode = NSVisualEffectBlendingMode.NSVisualEffectBlendingModeBehindWindow
            state = NSVisualEffectState.NSVisualEffectStateActive
            autoresizingMask = NSViewWidthSizable or NSViewHeightSizable
        }
    }
    DisposableEffect(window) {
        val originalColor = window.backgroundColor
        val originalOpaque = window.opaque
        val originalMask = content.autoresizingMask
        // Keep the effect below the Compose Metal layer, outside the title bar hierarchy.
        val container = NSView(content.bounds).apply {
            wantsLayer = true
            addSubview(effect)
            addSubview(content)
        }
        content.autoresizingMask = NSViewWidthSizable or NSViewHeightSizable
        window.contentView = container
        window.opaque = false
        window.backgroundColor = NSColor.clearColor
        onDispose {
            if (window.contentView == container) {
                content.removeFromSuperview()
                window.contentView = content
                content.autoresizingMask = originalMask
                window.backgroundColor = originalColor
                window.opaque = originalOpaque
            }
        }
    }
    LaunchedEffect(effect, material, darkMode) {
        effect.material = material.nativeValue.toLong()
        effect.appearance = NSAppearance.appearanceNamed(
            if (darkMode) NSAppearanceNameDarkAqua else NSAppearanceNameAqua
        )
    }
    // Skiko starts macOS frames with a white clear. Expose the AppKit view below Metal.
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Color.Transparent, blendMode = BlendMode.Clear)
    }
}
