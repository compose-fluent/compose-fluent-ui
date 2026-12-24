package io.github.composefluent.window.windows

import io.github.composefluent.window.WindowMenuItem
import kotlin.test.Test
import kotlin.test.assertEquals

class WindowMenuLayoutTest {
    @Test
    fun visibleRowsAndHitTestsRespectSeparatorsAndClippedEdges() {
        val items = List(500) { WindowMenuItem("Item $it", it % 3 == 1, true, null, null) }
        val layout = WindowMenuLayout(items, row = 32, pad = 3, line = 2, maxHeight = 99)
        for (offset in listOf(0, 1, 5, 10, 34, 35, 36, 37, 4960, layout.tops.last() - 64)) {
            val expected = items.indices.filter { layout.tops[it] + 32 > offset && layout.tops[it] - 2 < offset + 99 }
            assertEquals(expected, layout.visibleIndices(offset).toList())
            for (y in offset until offset + 99) {
                val index = items.indices.firstOrNull { y in layout.tops[it] until layout.tops[it] + 32 }
                assertEquals(index?.let(items::get), layout.at(y))
            }
        }
    }
}
