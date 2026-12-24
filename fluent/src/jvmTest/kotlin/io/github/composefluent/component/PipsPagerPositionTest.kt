package io.github.composefluent.component

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.scene.ComposeScene
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(InternalComposeUiApi::class)
class PipsPagerPositionTest {
    private fun ComposeScene.clickCenter(point: Offset) {
        sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
        sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
    }

    @Test
    fun changingPageCountDoesNotStarveShortAndLongJumps() = withScene { scene, recomposer ->
        val count = mutableIntStateOf(10_000)
        val selected = mutableIntStateOf(2)
        var clicked = -1
        scene.setContent {
            HorizontalPipsPager(selected.intValue, { clicked = it }, count.intValue, visibleCount = 5)
        }
        var frame = 0L
        fun jump(target: Int, countDelta: Int) {
            selected.intValue = target
            repeat(100) {
                count.intValue += countDelta
                recomposer.performFrame(++frame * 16_000_000L)
                scene.measureAndLayout()
            }
            clicked = -1
            scene.clickCenter(Offset(50f, 10f))
            assertEquals(target, clicked)
        }
        jump(2, 0)
        jump(4, 1)
        jump(5_000, 1)
        jump(20, -1)
    }

    @Test
    fun appendingAndRemovingPagesRepositionsTheSelectionAtTheEnd() = withScene { scene, recomposer ->
        val count = mutableIntStateOf(10)
        var clicked = -1
        scene.setContent {
            VerticalPipsPager(9, { clicked = it }, count.intValue, visibleCount = 5)
        }
        var frame = 0L
        fun checkCenter(pages: Int, expected: Int?) {
            count.intValue = pages
            repeat(80) {
                recomposer.performFrame(++frame * 16_000_000L)
                scene.measureAndLayout()
            }
            if (expected == null) return
            clicked = -1
            scene.clickCenter(Offset(10f, 50f))
            assertEquals(expected, clicked, "page count $pages")
        }
        checkCenter(10, 7)
        checkCenter(11, 8)
        checkCenter(12, 9)
        checkCenter(10, 7)
        // The selected index temporarily falls outside the list, then becomes valid again.
        checkCenter(6, null)
        checkCenter(20, 9)
    }
}
