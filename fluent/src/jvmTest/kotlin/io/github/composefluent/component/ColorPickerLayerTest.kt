package io.github.composefluent.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import io.github.composefluent.ExperimentalFluentApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalFluentApi::class, InternalComposeUiApi::class)
class ColorPickerLayerTest {
    @Test
    fun previewAndOpacityRailFollowChangesWithoutStaleCheckerboard() = withScene { scene, recomposer ->
        val state = ColorPickerState(Color.Red)
        val alpha = mutableStateOf(true)
        scene.setContent {
            // Fit the full preview and both slider rails in the 300 px scene.
            CompositionLocalProvider(LocalDensity provides Density(0.75f)) {
                Box(Modifier.background(Color.White)) {
                    ColorPicker(state, alphaEnabled = alpha.value, moreButtonVisible = true, dot = {}, label = {})
                }
            }
        }
        var frame = 0L
        fun render() = ImageBitmap(300, 300).also {
            repeat(4) {
                recomposer.performFrame(++frame * 16_000_000L)
                scene.measureAndLayout()
            }
            scene.draw(Canvas(it))
        }.toPixelMap()

        val red = render()
        assertEquals(Color.Red, red[213, 60])
        state.updateHsvColor(alpha = 0f)
        val transparent = render()
        assertNotEquals(transparent[213, 60], transparent[216, 60])
        alpha.value = false
        val plain = render()
        assertEquals(plain[213, 60], plain[216, 60])
        alpha.value = true
        val restored = render()
        assertEquals(transparent[213, 60], restored[213, 60])
        assertEquals(transparent[216, 60], restored[216, 60])

        state.updateHsvColor(hue = 240f, alpha = 1f)
        val blue = render()
        assertEquals(Color.Blue, blue[213, 60])
        // The alpha gradient is near the bottom, with its thumb at the far right.
        assertTrue((244..260).any { y ->
            red[170, y].red > red[170, y].blue && blue[170, y].blue > blue[170, y].red
        })
    }
}
