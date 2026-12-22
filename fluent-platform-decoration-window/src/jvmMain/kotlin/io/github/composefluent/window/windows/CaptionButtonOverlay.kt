package io.github.composefluent.window.windows

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import io.github.composefluent.window.findSkiaLayer
import org.jetbrains.skia.Canvas
import org.jetbrains.skiko.SkikoRenderDelegate

/**
 * Record only the system buttons in their normal Compose layout. Replay them
 * after the scene, including its popup layers, has drawn into the same surface.
 */
@Composable
internal fun Modifier.captionButtonOverlay(window: ComposeWindow): Modifier {
    val skia = remember(window) { window.findSkiaLayer() } ?: return this
    val buttons = rememberGraphicsLayer()
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val overlay = remember(skia, buttons, density, direction) {
        object : SkikoRenderDelegate {
            val scope = CanvasDrawScope()
            var position = Offset.Zero
            var previous: SkikoRenderDelegate? = null

            override fun onRender(canvas: Canvas, width: Int, height: Int, nanoTime: Long) {
                val saved = canvas.save()
                try {
                    previous?.onRender(canvas, width, height, nanoTime)
                } finally {
                    canvas.restoreToCount(saved)
                }
                if (skia.renderDelegate !== this || buttons.isReleased) return
                scope.draw(density, direction, canvas.asComposeCanvas(), Size(width.toFloat(), height.toFloat())) {
                    translate(position.x, position.y) { drawLayer(buttons) }
                }
            }
        }
    }
    DisposableEffect(overlay) {
        overlay.previous = skia.renderDelegate
        skia.renderDelegate = overlay
        onDispose {
            if (skia.renderDelegate === overlay) skia.renderDelegate = overlay.previous
        }
    }
    return onGloballyPositioned { overlay.position = it.positionInWindow() }
        // Isolate the recording from repainting content behind the title bar.
        .graphicsLayer()
        .drawWithContent {
            if (skia.renderDelegate === overlay) {
                buttons.record { this@drawWithContent.drawContent() }
            } else drawContent()
        }
}
