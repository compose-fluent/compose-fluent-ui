package io.github.composefluent.window

import androidx.compose.runtime.compositionLocalOf

/** The active AppKit material, or None when the caller should paint a fallback. */
val LocalMacBackdrop = compositionLocalOf { MacOSBackdrop.None }
