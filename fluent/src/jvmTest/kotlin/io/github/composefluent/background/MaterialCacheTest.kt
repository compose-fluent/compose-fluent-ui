package io.github.composefluent.background

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.component.withScene
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class, ExperimentalFluentApi::class)
class MaterialCacheTest {
    @Test
    fun flyoutTileIsSharedAcrossSizesAndFitsTheLayerAtDoubleDensity() = withScene { _, _ ->
        val color = Color.Black.copy(alpha = 0.26f)
        fun tile(width: Float): ShadowPatch? {
            val rect = RoundRect(Rect(0f, 0f, width - 4f, 276f), CornerRadius(16f))
            return shadowPatch(Outline.Rounded(rect), Size(width, 280f), 2f, 64f, color)
        }
        val patch = checkNotNull(tile(400f))
        assertSame(patch, tile(500f))
        assertTrue(tile(80f) == null)
        val image = ImageBitmap(600, 480)
        val canvas = Canvas(image)
        canvas.translate(100f, 100f)
        CanvasDrawScope().draw(Density(2f), LayoutDirection.Ltr, canvas, Size(400f, 280f)) {
            patch.draw(this)
        }
        val pixels = image.toPixelMap()
        val margin = shadowOutsets(32.dp)
        val left = 100 - (margin.left.value * 2).toInt()
        val right = 500 + (margin.right.value * 2).toInt()
        val top = 100 - (margin.top.value * 2).toInt()
        val bottom = 380 + (margin.bottom.value * 2).toInt()
        assertTrue(pixels[300, 382].alpha > 0f)
        for (y in 0 until 480) for (x in 0 until 600) {
            if (x !in left until right || y !in top until bottom) {
                assertTrue(pixels[x, y].alpha == 0f, "Clipped shadow at ($x, $y)")
            }
        }
    }

    @Test
    fun micaTracksBrushAndKeepsForegroundLive() = withScene { scene, recomposer ->
        val background = mutableStateOf(Color.Red)
        val foreground = mutableStateOf(Color.Green)
        scene.setContent {
            Mica(background = SolidColor(background.value)) {
                Box(Modifier.size(30.dp).background(foreground.value))
            }
        }
        var now = 1_000_000_000L
        fun render(): ImageBitmap {
            val image = ImageBitmap(300, 300)
            repeat(8) {
                recomposer.performFrame(now)
                now += 16_000_000L
                scene.draw(Canvas(image))
            }
            return image
        }
        val first = render().toPixelMap()
        assertTrue(first[150, 150].red > first[150, 150].blue)
        foreground.value = Color.Blue
        val next = render().toPixelMap()
        assertTrue(first[150, 150] == next[150, 150])
        assertTrue(next[15, 15] == Color.Blue)
        background.value = Color.Blue
        val last = render().toPixelMap()
        assertTrue(last[150, 150].blue > last[150, 150].red)
    }

    @Test
    fun presetsReuseMatchingColorsAndKeepThemeOverridesSeparate() = withScene { scene, recomposer ->
        scene.setContent {
            val light = MaterialDefaults.acrylicDefault(false)
            assertNotSame(light, MaterialDefaults.acrylicDefault(true))
            assertSame(light, MaterialDefaults.acrylicDefault(false))
            val accent = MaterialDefaults.accentAcrylicBase(Color.Red, Color.Black)
            assertSame(accent, MaterialDefaults.accentAcrylicBase(Color.Red, Color.Black))
            assertNotSame(accent, MaterialDefaults.accentAcrylicBase(Color.Red, Color.White))
            assertNotSame(accent, MaterialDefaults.accentAcrylicBase(Color.Blue, Color.Black))
            assertSame(MaterialDefaults.mica(), MaterialDefaults.mica())
        }
        recomposer.performFrame(1_000_000_000L)
    }

    @Test
    fun flyoutTilesMatchDirectMasksAcrossDensities() = withScene { _, _ ->
        val color = Color.Black.copy(alpha = 0.14f)
        for (scale in listOf(1f, 1.25f, 1.5f, 2f)) {
            val density = Density(scale)
            val width = (180 * scale).roundToInt()
            val height = (230 * scale).roundToInt()
            val margin = (48 * scale).roundToInt()
            val size = Size(width.toFloat(), height.toFloat())
            val inset = scale
            val elevation = 32 * scale
            val rect = RoundRect(
                Rect(0f, 0f, width - 2 * inset, height - 2 * inset),
                CornerRadius(8 * scale)
            )
            val tile = checkNotNull(shadowPatch(Outline.Rounded(rect), size, inset, elevation, color))
            val actual = ImageBitmap(width + 2 * margin, height + 2 * margin)
            val expected = ImageBitmap(actual.width, actual.height)
            val canvas = Canvas(actual).apply { translate(margin.toFloat(), margin.toFloat()) }
            CanvasDrawScope().draw(density, LayoutDirection.Ltr, canvas, size) { tile.draw(this) }
            val path = Path().apply { addRoundRect(rect) }
            Canvas(expected).apply {
                translate(margin + inset, margin + inset)
                clipPath(path, ClipOp.Difference)
                translate(0f, elevation * 0.25f)
                drawPath(path, shadowPaint(color, elevation * 0.5f))
            }
            assertShadowMatches(expected, actual, scale)
        }
    }

    @Test
    fun stretchedFlyoutShadowMatchesDirectMaskIncludingCorners() = withScene { scene, recomposer ->
        scene.setContent {
            Box(Modifier.offset(50.dp, 70.dp).size(200.dp, 140.dp)
                .platformElevation(32.dp, RoundedCornerShape(8.dp), false))
        }
        recomposer.performFrame(1_000_000_000L)
        val image = ImageBitmap(300, 300)
        scene.draw(Canvas(image))
        val expected = ImageBitmap(300, 300)
        val path = Path().apply {
            addRoundRect(RoundRect(Rect(51f, 71f, 249f, 209f), CornerRadius(8f)))
        }
        Canvas(expected).apply {
            clipPath(path, ClipOp.Difference)
            translate(0f, 8f)
            drawPath(path, shadowPaint(Color.Black.copy(alpha = 0.14f), 16f))
        }
        assertShadowMatches(expected, image, 1f)
    }

    private fun assertShadowMatches(expected: ImageBitmap, image: ImageBitmap, scale: Float) {
        val reference = expected.toPixelMap()
        val actual = image.toPixelMap()
        var maxError = 0f
        for (y in 0 until image.height) for (x in 0 until image.width) {
            maxError = maxOf(maxError, abs(actual[x, y].alpha - reference[x, y].alpha))
        }
        assertTrue(maxError <= 1.01f / 255f, "Max shadow alpha error at density $scale: $maxError")
    }
}
