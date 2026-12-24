package io.github.composefluent.background

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.LocalHazePerformanceMode
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.FluentTheme
import io.github.composefluent.component.withScene
import io.github.composefluent.lightColors
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalFluentApi::class, InternalComposeUiApi::class)
class WindowMaterialNoiseTest {
    @Test
    fun liveMicaDrawsWhileTileIsPendingAndAddsGrainWhenReady() = withScene { scene, recomposer ->
        val tile = CompletableDeferred<MaterialNoise>()
        var loads = 0
        val window = WindowMaterialNoise(cached = { null }) {
            loads++
            tile.await()
        }
        // Use a separate palette to avoid a warm preset from other rendering tests.
        val colors = lightColors().apply {
            background = background.copy(mica = background.mica.copy(base = Color(0xFFEDEDED)))
        }
        scene.setContent {
            FluentTheme(colors = colors, useAcrylicPopup = false) {
                assertNotNull(LocalWindowMaterialNoise.current)
                CompositionLocalProvider(
                    LocalWindowMaterialNoise provides window,
                    LocalHazePerformanceMode provides HazePerformanceMode.Quality
                ) {
                    Mica(background = { Box(Modifier.fillMaxSize().background(Color.Gray)) }) {}
                }
            }
        }
        val image = ImageBitmap(300, 300)
        var frame = 0L
        fun render() = repeat(3) {
            recomposer.performFrame(++frame * 16_000_000L)
            scene.draw(Canvas(image))
        }
        render()
        assertEquals(1, loads)
        assertNull(window.current)
        val before = image.toPixelMap()
        assertEquals(1, (0..43).map { before[it, 150] }.distinct().size)
        assertEquals(237f / 255, before[0, 150].red, 0.025f)

        val noise = checkNotNull(materialNoise)
        tile.complete(noise)
        render()
        assertSame(noise, window.current)
        assertEquals(1, loads)
        val after = image.toPixelMap()
        val sample = (0..43).map {
            assertEquals(after[it, 150], after[it + 256, 150])
            after[it, 150]
        }
        assertTrue(sample.distinct().size > 1)
    }

    @Test
    fun pendingPreloadIsSharedAndWarmWindowSeesTheTileImmediately() = withScene { scene, recomposer ->
        val tile = CompletableDeferred<MaterialNoise>()
        var loads = 0
        val window = WindowMaterialNoise(cached = { null }) {
            loads++
            tile.await()
        }
        scene.setContent {
            window.Preload()
            window.Preload()
        }
        recomposer.performFrame(16_000_000L)
        assertEquals(1, loads)
        val noise = checkNotNull(materialNoise)
        tile.complete(noise)
        recomposer.performFrame(32_000_000L)
        assertEquals(1, loads)
        assertSame(noise, window.current)
        assertSame(noise, WindowMaterialNoise().current)
    }
}
