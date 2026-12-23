package io.github.composefluent.background

import android.os.Build
import dev.chrisbanes.haze.blur.HazeColorEffect

internal actual fun acrylicNoise(): HazeColorEffect? = null

internal actual fun supportMaterial(): Boolean {
    return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
}
