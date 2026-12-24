package io.github.composefluent.component

import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.dp
import io.github.composefluent.animation.FluentDuration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class ProgressRingTest {
    @Test
    fun arcFollowsAnimationClockAndStrokeTracksWidthChanges() = withScene { scene, recomposer ->
        val width = mutableStateOf(2.dp)
        scene.setContent {
            Row {
                ProgressRing(width = width.value, color = Color.Red)
                ProgressRing(progress = 0.5f, width = width.value, color = Color.Red)
            }
        }
        fun frame(ms: Int) = ImageBitmap(300, 300).also {
            recomposer.performFrame(1_000_000_000L + ms * 1_000_000L)
            scene.measureAndLayout()
            scene.draw(Canvas(it))
        }.toPixelMap()

        repeat(2) { frame(0) }
        val cycle = FluentDuration.VeryLongDuration
        // After half a turn, the growing arc lies in the lower right quadrant.
        val first = frame(cycle / 2)
        assertTrue(first[23, 29].alpha > 0f)
        assertEquals(Color.Transparent, first[8, 2])
        assertEquals(Color.Transparent, first[61, 16])

        width.value = 8.dp
        val second = frame(cycle)
        assertTrue(second[8, 2].alpha > 0f)
        assertEquals(Color.Transparent, second[23, 29])
        assertEquals(Color.Red, second[61, 16])
        assertEquals(Color.Transparent, second[34, 16])
    }
}
