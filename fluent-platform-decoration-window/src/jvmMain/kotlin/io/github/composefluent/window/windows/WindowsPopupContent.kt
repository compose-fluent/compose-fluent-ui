@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class)

package io.github.composefluent.window.windows

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.FrameRecomposer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.scene.CanvasLayersComposeScene
import androidx.compose.ui.scene.ComposeScene
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import io.github.composefluent.window.NativeWindow
import kotlinx.coroutines.channels.Channel
import kotlin.math.roundToInt

internal val LocalMenuKeyboardMode = staticCompositionLocalOf<State<Boolean>?> { null }

internal class PopupSceneInput : RevealingMenuInput() {
    var scene: ComposeScene? = null
    var contentOffset = 0
    val keyboardMode = mutableStateOf(false)
    private var lastPosition = Offset.Unspecified

    fun key(event: KeyEvent): Boolean {
        if (event.type == KeyEventType.KeyDown) {
            cancelHover()
            keyboardMode.value = true
        }
        return scene?.sendKeyEvent(event) == true
    }

    // Action codes are shared with the native menu window procedure.
    override fun dispatch(x: Int, y: Int, action: Int) {
        val type = when (action) {
            1, 6, 8 -> PointerEventType.Press
            2, 7, 9 -> PointerEventType.Release
            3 -> PointerEventType.Exit
            4, 5 -> PointerEventType.Scroll
            else -> PointerEventType.Move
        }
        // Windows can post WM_MOUSEMOVE at the same position when a popup is redrawn.
        // Only real pointer input should take the highlight back from the keyboard.
        val position = Offset(x.toFloat(), (y - contentOffset).toFloat())
        if (type != PointerEventType.Move || position != lastPosition) keyboardMode.value = false
        lastPosition = if (type == PointerEventType.Exit) Offset.Unspecified else position
        val button = when (action) {
            1, 2 -> PointerButton.Primary
            6, 7 -> PointerButton.Secondary
            8, 9 -> PointerButton.Tertiary
            else -> null
        }
        val scroll = when (action) {
            4 -> -1f
            5 -> 1f
            else -> 0f
        }
        scene?.sendPointerEvent(type, position, scrollDelta = Offset(0f, scroll), button = button)
    }
}

private data class PopupFrame(
    val screen: PopupScreenInfo, val dark: Boolean, val reveal: Float,
    val density: Density, val direction: LayoutDirection
)

/** A transparent Compose scene supplies only foreground pixels to the existing caption surface. */
@Composable
internal fun WindowsPopupContent(
    handle: Long, id: Long, legacyFrame: Boolean, menu: Boolean, input: PopupSceneInput,
    screen: PopupScreenInfo, dark: Boolean, alpha: State<Int>, reveal: Float, content: @Composable () -> Unit
) {
    val parent = rememberCompositionContext()
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val currentContent by rememberUpdatedState(content)
    val frame by rememberUpdatedState(PopupFrame(screen, dark, reveal, density, direction))
    val redraw = remember(id) { Channel<Unit>(Channel.CONFLATED) }
    SideEffect { redraw.trySend(Unit) }

    LaunchedEffect(id, parent) {
        fun invalidate() { redraw.trySend(Unit) }
        val recomposer = FrameRecomposer(coroutineContext, ::invalidate)
        val scene = CanvasLayersComposeScene(
            recomposer, density, direction, invalidateLayout = ::invalidate, invalidateDraw = ::invalidate
        )
        var raster: PopupRaster? = null
        var rasterSize = IntSize.Zero
        var surface: WindowsPopupSurface? = null
        var surfaceDark = dark
        try {
            input.scene = scene
            scene.setContent(parent) {
                CompositionLocalProvider(LocalMenuKeyboardMode provides input.keyboardMode) {
                    Box { currentContent() }
                }
            }
            invalidate()
            for (request in redraw) {
                withFrameNanos { time ->
                    recomposer.performFrame(time)
                    val (location, isDark, fraction, scale, layout) = frame
                    val densityChanged = scene.density != scale
                    val layoutChanged = scene.layoutDirection != layout
                    if (densityChanged) scene.density = scale
                    if (layoutChanged) scene.layoutDirection = layout
                    val work = location.workArea
                    if (scene.size != work.size) scene.size = work.size
                    val size = scene.measureContent(Constraints(maxWidth = work.width, maxHeight = work.height))
                    scene.measureAndLayout()
                    if (size.width == 0 || size.height == 0) {
                        if (surface != null) {
                            NativeWindow.closePopup(handle, id)
                            surface = null
                        }
                        return@withFrameNanos
                    }
                    if (size != rasterSize || densityChanged || layoutChanged) {
                        raster?.close()
                        raster = PopupRaster(size.width, size.height, scale, layout)
                        rasterSize = size
                    }
                    if (surface == null || isDark != surfaceDark || densityChanged) {
                        surface = WindowsPopupSurface(handle, id, isDark, legacyFrame, menu)
                        surfaceDark = isDark
                        NativeWindow.popupOpacity(handle, id, alpha.value)
                    }
                    val anchor = location.point
                    val height = (size.height * fraction).roundToInt().coerceIn(1, size.height)
                    val position = if (menu) {
                        val placement = WindowMenuPosition(anchor, work, size, layout)
                        input.contentOffset = placement.contentOffset(height)
                        input.updateReveal(fraction < 1f, placement.top(height) - placement.y)
                        IntOffset(placement.x, placement.top(height))
                    } else anchor
                    checkNotNull(surface).present(checkNotNull(raster), position.x, position.y, size.width, height) {
                        translate(top = input.contentOffset.toFloat()) { scene.draw(drawContext.canvas) }
                    }
                }
            }
        } finally {
            input.scene = null
            scene.close()
            recomposer.close()
            raster?.close()
        }
    }
}
