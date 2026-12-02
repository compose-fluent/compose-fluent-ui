package io.github.composefluent.background

import android.graphics.BlurMaskFilter
import android.os.Build
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.nativePaint

internal actual fun Paint.applyShadowMaskFilter(radius: Float) {
    nativePaint.maskFilter = BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL)
}

internal actual fun supportFluentElevation(): Boolean {
    return Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
}
