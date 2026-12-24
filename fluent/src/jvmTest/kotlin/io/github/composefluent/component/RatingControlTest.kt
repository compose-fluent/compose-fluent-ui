package io.github.composefluent.component

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.composefluent.LocalContentColor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class RatingControlTest {
    @Test
    fun readOnlyStarsAndCaptionMatchIdleEditableRendering() = withScene { scene, recomposer ->
        val readOnly = mutableStateOf(false)
        val direction = mutableStateOf(LayoutDirection.Ltr)
        val density = mutableStateOf(Density(1f))
        val systemIcons = mutableStateOf(false)
        val rows: @Composable () -> Unit = {
            Column {
                repeat(6) { index ->
                    RatingControl(
                        value = index.toFloat(),
                        onValueChanged = {},
                        isReadOnly = readOnly.value,
                        disabled = index == 2,
                        width = if (index == 4) 20.dp else 16.dp,
                        caption = { Box(Modifier.size(7.dp).background(LocalContentColor.current)) }
                    )
                }
            }
        }
        scene.setContent {
            CompositionLocalProvider(
                LocalDensity provides density.value,
                LocalLayoutDirection provides direction.value
            ) {
                if (systemIcons.value) ProvideFontIcon(rows) else rows()
            }
        }
        var frame = 0L
        fun pixels(static: Boolean): IntArray {
            readOnly.value = static
            repeat(6) {
                recomposer.performFrame(++frame * 16_000_000L)
                scene.measureAndLayout()
            }
            val bitmap = ImageBitmap(300, 300)
            scene.draw(Canvas(bitmap))
            return IntArray(300 * 300).also { bitmap.readPixels(it) }
        }
        for (fonts in listOf(false, true)) {
            systemIcons.value = fonts
            for (layout in LayoutDirection.entries) {
                direction.value = layout
                for (scale in listOf(Density(1f), Density(1.25f), Density(1.5f, 1.2f), Density(1f, 0.85f))) {
                    density.value = scale
                    val expected = pixels(false)
                    val actual = pixels(true)
                    assertTrue(expected.count { it != 0 } > 500)
                    assertEquals(0, expected.indices.count { expected[it] != actual[it] },
                        "System icons=$fonts, $layout, $scale")
                }
            }
        }
    }

    @Test
    fun hoverPlaceholderAndEditingSurviveSwitchesBetweenWholeAndPartialStars() = withScene { scene, recomposer ->
        val source = MutableInteractionSource()
        val value = mutableStateOf(2f)
        val readOnly = mutableStateOf(true)
        val changes = mutableListOf<Float>()
        val colors = RatingControlColor(Color.Black, Color.Red, Color.Cyan, Color.Blue)
        scene.setContent {
            RatingControl(
                value = value.value,
                onValueChanged = changes::add,
                interactionSource = source,
                colors = RatingControlDefaults.colors(default = colors, hovered = colors.copy(selectedColor = Color.Green)),
                isReadOnly = readOnly.value,
                placeholderValue = 1.5f,
                stepValue = false
            )
        }
        var frame = 0L
        fun count(color: Color): Int {
            repeat(4) {
                recomposer.performFrame(++frame * 16_000_000L)
                scene.measureAndLayout()
            }
            val bitmap = ImageBitmap(300, 300)
            scene.draw(Canvas(bitmap))
            val pixels = IntArray(300 * 300)
            bitmap.readPixels(pixels)
            return pixels.count { it == color.toArgb() }
        }
        val two = count(Color.Red)
        assertTrue(two > 0)
        val hover = HoverInteraction.Enter()
        assertTrue(source.tryEmit(hover))
        assertEquals(two, count(Color.Green))
        assertTrue(source.tryEmit(HoverInteraction.Exit(hover)))
        value.value = 1.5f
        val partial = count(Color.Red)
        assertTrue(partial in 1 until two)
        value.value = 0f
        assertEquals(partial, count(Color.Blue))
        value.value = 2f
        assertEquals(two, count(Color.Red))
        fun click() {
            val point = Offset(28f, 8f)
            scene.sendPointerEvent(PointerEventType.Move, point)
            scene.sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
        }
        click()
        assertTrue(changes.isEmpty())
        readOnly.value = false
        count(Color.Red)
        click()
        assertEquals(listOf(1.5f), changes)
    }
}
