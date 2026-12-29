package io.github.composefluent.background

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.LocalHazePerformanceMode
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.component.withScene
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class, ExperimentalFluentApi::class)
class MaterialRenderingTest {
    @Test
    fun acrylicStyleIncludesGrainWithoutMaterialOverlay() = withScene { scene, recomposer ->
        val style = MaterialDefaults.customAcrylic(
            tint = Color.Gray,
            lightTintOpacity = 0f,
            lightLuminosityOpacity = 1f
        ).style
        val state = HazeState()
        scene.setContent {
            CompositionLocalProvider(LocalHazePerformanceMode provides HazePerformanceMode.Quality) {
                Box(Modifier.fillMaxSize().hazeSource(state).background(Color.Gray))
                Box(Modifier.fillMaxSize().hazeBlur(input = HazeInput.Sources(state), style = style))
            }
        }
        val image = ImageBitmap(300, 300)
        repeat(3) {
            recomposer.performFrame(1_000_000_000L + it * 16_000_000L)
            scene.draw(Canvas(image))
        }
        val pixels = image.toPixelMap()
        val samples = (0..43).map { x ->
            assertEquals(pixels[x, 150], pixels[x + 256, 150])
            pixels[x, 150].red
        }
        assertTrue(samples.distinct().size > 1)
    }

    @Test
    fun zeroOpacitiesKeepBackdropEdgesNeutralDespiteSkyBlueFallback() = withScene { scene, recomposer ->
        val surface = Color(0xFFF3F3F3)
        val material = MaterialDefaults.customAcrylic(
            tint = Color(0xFF87CEEB),
            backgroundColor = surface,
            lightTintOpacity = 0f,
            lightLuminosityOpacity = 0f
        )
        scene.setContent {
            MaterialContainer {
                Box(Modifier.fillMaxSize().behindMaterial().background(surface))
                Box(Modifier.fillMaxSize().materialOverlay(material))
            }
        }
        val image = ImageBitmap(300, 300)
        repeat(3) {
            recomposer.performFrame(1_000_000_000L + it * 16_000_000L)
            scene.draw(Canvas(image))
        }
        val corner = image.toPixelMap()[295, 5]
        assertEquals(surface.red, corner.red, 0.025f)
        assertEquals(corner.red, corner.blue, 0.01f)
    }

    @Test
    fun opaqueSkyBlueHidesBackdropAtBothLuminosityExtremes() = withScene { scene, recomposer ->
        val skyBlue = Color(0xFF87CEEB)
        scene.setContent {
            MaterialContainer {
                Box(Modifier.fillMaxSize().behindMaterial().background(Color.White)) {
                    Box(Modifier.size(150.dp, 300.dp).background(Color.Black))
                }
                for (row in 0..1) {
                    val material = MaterialDefaults.customAcrylic(
                        tint = skyBlue,
                        fallback = Color.Red,
                        lightTintOpacity = 1f,
                        lightLuminosityOpacity = row.toFloat()
                    )
                    Box(Modifier.offset(y = (row * 150).dp).size(300.dp, 150.dp).materialOverlay(material))
                }
            }
        }
        val image = ImageBitmap(300, 300)
        repeat(3) {
            recomposer.performFrame(1_000_000_000L + it * 16_000_000L)
            scene.draw(Canvas(image))
        }
        val pixels = image.toPixelMap()
        for (y in listOf(75, 225)) {
            val samples = (25..275).map { x ->
                val pixel = pixels[x, y]
                assertEquals(skyBlue.red, pixel.red, 0.025f)
                assertEquals(skyBlue.green, pixel.green, 0.025f)
                assertEquals(skyBlue.blue, pixel.blue, 0.025f)
                pixel.red
            }
            assertTrue(samples.distinct().size > 1)
        }
    }

    @Test
    fun skyBlueLuminosityPreservesMagentaAndKeepsGrayNeutral() = withScene { scene, recomposer ->
        val material = MaterialDefaults.customAcrylic(
            tint = Color(0xFF87CEEB),
            lightTintOpacity = 0f,
            lightLuminosityOpacity = 1f
        )
        scene.setContent {
            MaterialContainer {
                Box(Modifier.fillMaxSize().behindMaterial().background(Color.LightGray)) {
                    Box(Modifier.size(150.dp, 300.dp).background(Color.Magenta))
                }
                Box(Modifier.fillMaxSize().materialOverlay(material))
            }
        }
        val image = ImageBitmap(300, 300)
        repeat(3) {
            recomposer.performFrame(1_000_000_000L + it * 16_000_000L)
            scene.draw(Canvas(image))
        }
        val pixels = image.toPixelMap()
        val pink = pixels[75, 150]
        val gray = pixels[225, 150]
        assertTrue(pink.red > 0.95f && pink.blue > 0.95f && pink.green < 0.65f)
        for (pixel in listOf(pink, gray)) {
            val luminosity = 0.30f * pixel.red + 0.59f * pixel.green + 0.11f * pixel.blue
            assertEquals(0.737f, luminosity, 0.025f)
        }
        assertEquals(gray.red, gray.green, 0.025f)
        assertEquals(gray.red, gray.blue, 0.025f)
    }

    @Test
    fun thinAcrylicBlursEdgesOnSparseBackdrop() = withScene { scene, recomposer ->
        scene.setContent {
            MaterialContainer(Modifier.background(Color.White)) {
                Box(Modifier.fillMaxSize().behindMaterial()) {
                    Box(Modifier.size(150.dp, 300.dp).background(Color.Magenta))
                }
                val thin = MaterialDefaults.thinAcrylic(isDark = false)
                Box(Modifier.fillMaxSize().materialOverlay(thin))
            }
        }
        val image = ImageBitmap(300, 300)
        repeat(3) {
            recomposer.performFrame(1_000_000_000L + it * 16_000_000L)
            scene.draw(Canvas(image))
        }
        val pixels = image.toPixelMap()
        // The magenta source ends at x=150. Only the smooth blur and grain should remain.
        assertTrue(pixels[90, 150].green + 0.1f < pixels[210, 150].green)
        assertEquals(pixels[149, 150].green, pixels[150, 150].green, 0.04f)
    }

    @Test
    fun micaStaysUniformWithAcrylicNoiseAlreadyLoaded() = withScene { scene, recomposer ->
        checkNotNull(materialNoise)
        scene.setContent {
            CompositionLocalProvider(LocalHazePerformanceMode provides HazePerformanceMode.Quality) {
                Mica(background = { Box(Modifier.fillMaxSize().background(Color.Gray)) }) {}
            }
        }
        val image = ImageBitmap(300, 300)
        repeat(3) {
            recomposer.performFrame(1_000_000_000L + it * 16_000_000L)
            scene.draw(Canvas(image))
        }
        val pixels = image.toPixelMap()
        assertEquals(243f / 255, pixels[150, 150].red, 0.025f)
        for (x in 0 until 300) {
            assertEquals(pixels[150, 150], pixels[x, 150])
        }
    }

    @Test
    fun micaAltOverlayHasNoGrain() = withScene { scene, recomposer ->
        scene.setContent {
            CompositionLocalProvider(LocalHazePerformanceMode provides HazePerformanceMode.Quality) {
                MaterialContainer {
                    Box(Modifier.fillMaxSize().behindMaterial().background(Color.Gray))
                    Box(Modifier.fillMaxSize().materialOverlay(MaterialDefaults.micaAlt()))
                }
            }
        }
        val image = ImageBitmap(300, 300)
        repeat(3) {
            recomposer.performFrame(1_000_000_000L + it * 16_000_000L)
            scene.draw(Canvas(image))
        }
        val pixels = image.toPixelMap()
        assertTrue(pixels[150, 150].red > 0.8f)
        for (x in 0 until 300) {
            assertEquals(pixels[150, 150], pixels[x, 150])
        }
    }

    @Test
    fun grayTintPreservesBackdropLuminosityAndShowsGrain() = withScene { scene, recomposer ->
        val material = MaterialDefaults.customAcrylic(
            tint = Color.Gray.copy(alpha = 0.5f),
            isDark = false,
            lightTintOpacity = 1f,
            lightLuminosityOpacity = 0f
        )
        scene.setContent {
            MaterialContainer {
                Box(Modifier.fillMaxSize().behindMaterial().background(Color.Red))
                Box(Modifier.fillMaxSize().materialOverlay(material))
            }
        }
        val image = ImageBitmap(300, 300)
        repeat(3) {
            recomposer.performFrame(1_000_000_000L + it * 16_000_000L)
            scene.draw(Canvas(image))
        }
        val pixels = image.toPixelMap()
        // Half-alpha gray blends red with neutral gray at the same luminosity (0.30).
        val samples = (100..200).map { x ->
            val pixel = pixels[x, 150]
            assertEquals(0.65f, pixel.red, 0.03f)
            assertEquals(0.15f, pixel.green, 0.03f)
            assertEquals(pixel.green, pixel.blue, 0.01f)
            pixel.red
        }
        assertTrue(samples.distinct().size > 1)
    }

    @Test
    fun highElevationUsesSameOutlineWithIndependentOffsets() = withScene { scene, recomposer ->
        scene.setContent {
            Box(Modifier.offset(100.dp, 100.dp).size(100.dp)
                .platformElevation(40.dp, RectangleShape, isDarkTheme = false))
        }
        val image = ImageBitmap(300, 300)
        recomposer.performFrame(1_000_000_000L)
        scene.draw(Canvas(image))
        val actual = image.toPixelMap()
        val expected = ImageBitmap(300, 300)
        val canvas = Canvas(expected)
        fun shadow(offset: Float, radius: Float, opacity: Float) {
            canvas.drawRect(Rect(101f, 101f + offset, 199f, 199f + offset), Paint().apply {
                color = Color.Black.copy(alpha = opacity)
                isAntiAlias = false
                applyShadowMaskFilter(radius)
            })
        }
        shadow(10f, 20f, 0.19f)
        shadow(2f, 6.68f, 0.15f)
        val reference = expected.toPixelMap()
        for (y in listOf(97, 99, 200, 202, 205)) {
            assertEquals(reference[150, y].alpha, actual[150, y].alpha, 0.01f, "y=$y")
        }
        assertEquals(0f, actual[150, 150].alpha)
    }
}
