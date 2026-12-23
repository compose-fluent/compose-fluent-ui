package io.github.composefluent.window

import androidx.compose.runtime.compositionLocalOf

/**
 * The AppKit material active inside [WindowFrame] on macOS JVM.
 *
 * [MacOSBackdrop.None] is the default outside the frame and while the effect is
 * disabled or unavailable. If neither this value nor [LocalWindowsBackdrop]
 * indicates an active material, draw an opaque background in Compose.
 */
@ExperimentalWindowApi
val LocalMacBackdrop = compositionLocalOf { MacOSBackdrop.None }
