package io.github.composefluent.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class ComboBoxPositionTest {
    @Test
    fun lazyIndexAllocatesOnlyThePrefixItSearchesAndKeepsItThroughDebounce() = withScene { scene, recomposer ->
        // The backing list is virtual. Creating one state for each possible batch would
        // allocate over eight million states before the first query could run.
        val values = object : AbstractList<Int>() {
            override val size = Int.MAX_VALUE
            override fun get(index: Int): Int {
                check(index in 0..767)
                return index
            }
        }
        var reads = 0
        var match: Int? = null
        val query = mutableStateOf<String?>(null)
        val label: (Int, Int) -> String = { _, value ->
            reads++
            value.toString()
        }
        scene.setContent { match = rememberLazyComboBoxMatch(values, label, query.value) }
        var frame = 0L
        fun search(target: Int?, expectedReads: Int) {
            query.value = target?.toString()
            repeat(6) {
                recomposer.performFrame(++frame * 16_000_000L)
                scene.measureAndLayout()
            }
            assertEquals(target, match)
            assertEquals(expectedReads, reads)
        }
        search(null, 0)
        search(0, 1)
        search(1, 32)
        search(31, 32)
        search(32, 256)
        search(256, 512)
        search(null, 512)
        search(511, 512)
        search(512, 768)
        search(0, 768)
    }

    @Test
    fun lazyIndexChecksPartialFinalBatchesAndKeepsTheFirstMatch() = withScene { scene, recomposer ->
        val values = List(513) { if (it == 511) 32 else it }
        val query = mutableStateOf("missing")
        val label: (Int, Int) -> String = { _, value -> value.toString() }
        var match: Int? = null
        scene.setContent { match = rememberLazyComboBoxMatch(values, label, query.value) }
        var frame = 0L
        fun check(text: String, expected: Int?) {
            query.value = text
            repeat(6) {
                recomposer.performFrame(++frame * 16_000_000L)
                scene.measureAndLayout()
            }
            assertEquals(expected, match)
        }
        check("missing", null)
        check("512", 512)
        check("32", 32)
    }

    @Test
    fun earlyMatchesReadAndReuseOnlyAPrefix() = withScene { scene, recomposer ->
        val values = List(10_000) { it % 100 }
        val query = mutableStateOf<String?>("0")
        var match: Int? = null
        var reads = 0
        val label: (Int, Int) -> String = { _, value ->
            reads++
            value.toString()
        }
        scene.setContent { match = rememberComboBoxMatch(values, label, query.value) }
        var frame = 0L
        fun check(text: String?, expected: Int?, expectedReads: Int) {
            query.value = text
            repeat(3) {
                recomposer.performFrame(++frame * 16_000_000L)
                scene.measureAndLayout()
            }
            assertEquals(expected, match)
            assertEquals(expectedReads, reads)
        }
        check("0", 0, 1)
        check("6", 6, 8)
        check(null, null, 8)
        check("7", 7, 8)
        check("8", 8, 16)
        check("absent", null, values.size)
        check("6", 6, values.size)
    }

    @Test
    fun liveViewCanAppendAndShrinkWithoutChangingIdentity() {
        for (lazy in listOf(false, true)) withScene { scene, recomposer ->
            val source = List(600) { it }.toMutableStateList()
            val view = source.asReversed()
            val label: (Int, Int) -> String = { _, value -> value.toString() }
            var match: Int? = null
            scene.setContent {
                match = if (lazy) rememberLazyComboBoxMatch(view, label, "600")
                else rememberComboBoxMatch(view, label, "600")
            }
            var frame = 0L
            fun check(expected: Int?) {
                repeat(8) {
                    recomposer.performFrame(++frame * 16_000_000L)
                    scene.measureAndLayout()
                }
                assertEquals(expected, match, "lazy=$lazy, size=${view.size}")
            }
            check(null)
            source.add(0, 600)
            check(600)
            source.removeAt(0)
            check(null)
            source.subList(0, 540).clear()
            check(null)
            source.add(0, 600)
            check(60)
            source.clear()
            check(null)
        }
    }

    @Test
    fun distantMatchesJumpDirectlyAndNearbyMatchesAnimate() = withSelectionList { list ->
        select(800)
        assertEquals(800, list.firstVisibleItemIndex)
        select(50)
        assertEquals(50, list.firstVisibleItemIndex)
        select(56)
        assertTrue(list.firstVisibleItemIndex < 56)
        render(80)
        assertEquals(56, list.firstVisibleItemIndex)
    }

    @Test
    fun manualScrollWinsOnlyForThePendingOpeningQuery() = withSelectionList { list ->
        scrollAway(list)
        select(800)
        render(60)
        assertEquals(30, list.firstVisibleItemIndex)
        edit("900")
        select(900)
        assertEquals(900, list.firstVisibleItemIndex)
    }

    @Test
    fun firstMatchAfterEditingAnUnmatchedQueryFollowsTheInput() {
        for (async in listOf(false, true)) withSelectionList(async) { list ->
            scrollAway(list)
            edit("900")
            select(900)
            assertEquals(900, list.firstVisibleItemIndex)
        }
    }

    @Test
    fun retypingTheOpeningTextAlsoCountsAsANewQuery() = withSelectionList { list ->
        scrollAway(list)
        edit("other")
        edit("800")
        select(800)
        assertEquals(800, list.firstVisibleItemIndex)
    }

    private fun withSelectionList(
        async: Boolean = true,
        block: SelectionList.(LazyListState) -> Unit
    ) = withScene { scene, recomposer ->
        var frame = 0L
        val fixture = SelectionList { count ->
            repeat(count) {
                recomposer.performFrame(++frame * 16_000_000L)
                scene.measureAndLayout()
            }
        }
        lateinit var list: LazyListState
        scene.setContent {
            list = rememberLazyListState()
            PositionEditableSelection(list, fixture.selected.value, if (async) fixture.field else null)
            LazyColumn(Modifier.height(100.dp), state = list) {
                items(1000) { Box(Modifier.size(20.dp)) }
            }
        }
        fixture.render(3)
        fixture.block(list)
    }

    private class SelectionList(val render: (Int) -> Unit) {
        val field = TextFieldState("800")
        val selected = mutableStateOf<Int?>(null)

        fun edit(text: String) {
            field.setTextAndPlaceCursorAtEnd(text)
            selected.value = null
            render(3)
        }

        fun select(index: Int) {
            selected.value = index
            render(3)
        }

        fun scrollAway(list: LazyListState) {
            list.dispatchRawDelta(600f)
            render(3)
            assertEquals(30, list.firstVisibleItemIndex)
        }
    }
}
