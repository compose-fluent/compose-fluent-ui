package io.github.composefluent.component

import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.InternalComposeUiApi
import java.util.LinkedList
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher

@OptIn(InternalComposeUiApi::class)
class ComboBoxIndexTest {
    @Test
    fun sequentialSearchSeeksOncePerContiguousGapAndStopsAtTheFirstHit() {
        val dispatcher = MatchDispatcher()
        withScene(dispatcher) { scene, recomposer ->
            val items = object : LinkedList<Int>(List(4097) { it }) {
                val starts = mutableListOf<Int>()
                override fun listIterator(index: Int): MutableListIterator<Int> {
                    starts.add(index)
                    return super.listIterator(index)
                }
            }
            val query = mutableStateOf("0")
            val prefix = mutableStateOf("")
            var reads = 0
            var match: Int? = null
            val label: (Int, Int) -> String = { index, value ->
                assertEquals(index, value)
                reads++
                if (value in 512..767 || value in 1024..1535) prefix.value + value else value.toString()
            }
            scene.setContent { match = rememberLazyComboBoxMatch(items, label, query.value) }
            var frame = 0L
            fun checkSearch(expected: Int?, expectedReads: Int, vararg starts: Int) {
                repeat(6) {
                    recomposer.performFrame(++frame * 16_000_000L)
                    scene.measureAndLayout()
                    dispatcher.flush { job ->
                        val before = reads
                        job.run()
                        assertTrue(reads - before <= 256)
                    }
                }
                assertEquals(expected, match)
                assertEquals(expectedReads, reads)
                assertEquals(starts.toList(), items.starts)
                reads = 0
                items.starts.clear()
            }
            checkSearch(0, 1, 0)
            query.value = "missing"
            checkSearch(null, items.size - 1, 1)
            prefix.value = "v"
            checkSearch(null, 768, 512, 1024)
            query.value = "v1535"
            checkSearch(1535, 0)
            query.value = "4096"
            checkSearch(4096, 0)
        }
    }

    @Test
    fun iteratorBackedByAnObservableListTracksEachBatch() {
        val dispatcher = MatchDispatcher()
        withScene(dispatcher) { scene, recomposer ->
            val source = mutableStateOf(List(1025) { it })
            val items = object : AbstractList<Int>() {
                override val size = 1025
                override fun get(index: Int) = source.value[index]
                override fun listIterator(index: Int) = source.value.listIterator(index)
            }
            var match: Int? = null
            val label: (Int, Int) -> String = { _, value -> value.toString() }
            scene.setContent { match = rememberLazyComboBoxMatch(items, label, "768") }
            var frame = 0L
            fun settle() = repeat(6) {
                recomposer.performFrame(++frame * 16_000_000L)
                scene.measureAndLayout()
                dispatcher.flush()
            }
            settle()
            assertEquals(768, match)
            source.value = List(items.size) { it - 1 }
            settle()
            assertEquals(769, match)
        }
    }

    @Test
    fun sameSizeStructuralEditBetweenBatchesDiscardsTheOldCursor() {
        for (reversed in listOf(false, true)) {
            val source = List(1025) { it }
            val items: MutableList<Int> = if (reversed) {
                source.asReversed().toMutableStateList().asReversed()
            } else LinkedList(source)
            var reads = 0
            var edited = false
            val published = mutableListOf<Int>()
            val label: (Int, Int) -> String = { _, value -> reads++; value.toString() }
            // Intercept the dispatch of the continuation itself. The first
            // batch may run before the first queued job is drained.
            val dispatcher = MatchDispatcher {
                if (!edited && reads == 256) {
                    edited = true
                    items.add(items.removeAt(0))
                    Snapshot.sendApplyNotifications()
                }
            }
            withScene(dispatcher) { scene, recomposer ->
                val query = mutableStateOf<String?>(null)
                scene.setContent {
                    val result = rememberLazyComboBoxMatch(items, label, query.value)
                    SideEffect { if (result != null) published.add(result) }
                }
                repeat(10) { frame ->
                    if (frame == 2) query.value = "256"
                    recomposer.performFrame((frame + 1) * 16_000_000L)
                    scene.measureAndLayout()
                    dispatcher.flush()
                }
                assertTrue(edited, "reversed=$reversed, reads=$reads, published=$published")
                assertEquals(listOf(255), published.distinct(), "reversed=$reversed")
            }
        }
    }

    @Test
    fun staleLabelsUseTheSameBatchesAsColdLabelsAndStopAtFirstMatch() {
        val dispatcher = MatchDispatcher()
        withScene(dispatcher) { scene, recomposer ->
            val items = List(2049) { it }
            val query = mutableStateOf("a2048")
            val prefix = mutableStateOf("a")
            val replacement = mutableStateOf<String?>(null)
            var reads = 0
            var match: Int? = null
            val published = mutableListOf<Int>()
            val label: (Int, Int) -> String = { _, value ->
                reads++
                if (value == 1024) replacement.value ?: (prefix.value + value)
                else prefix.value + value
            }
            scene.setContent {
                val result = rememberLazyComboBoxMatch(items, label, query.value)
                SideEffect {
                    match = result
                    if (result != null) published.add(result)
                }
            }

            var frame = 0L
            fun flush() = dispatcher.flush { job ->
                val before = reads
                job.run()
                assertTrue(reads - before <= 256, "One task resolved ${reads - before} labels")
            }
            fun checkMatch(expected: Int?, expectedReads: Int) {
                repeat(8) {
                    flush()
                    val before = reads
                    recomposer.performFrame(++frame * 16_000_000L)
                    scene.measureAndLayout()
                    assertEquals(before, reads, "Resolved labels synchronously during a frame")
                    flush()
                }
                assertEquals(expected, match)
                assertTrue(published.all { it == expected }, "Unexpected intermediate results $published")
                published.clear()
                assertEquals(expectedReads, reads)
                reads = 0
            }
            checkMatch(2048, items.size)
            query.value = "missing"
            checkMatch(null, 0)
            prefix.value = "b"
            checkMatch(null, items.size)
            // Switching labels and query together must never publish the first
            // match in the previous cache, even before queued invalidations run.
            prefix.value = "bb"
            query.value = "b0"
            checkMatch(null, items.size)
            prefix.value = "c"
            query.value = "c0"
            checkMatch(0, 1)
            query.value = "c2048"
            checkMatch(2048, items.size - 1)
            // Only one batch observes this replacement. It can introduce and
            // remove an earlier match without invalidating the rest of the index.
            replacement.value = "c2048"
            checkMatch(1024, 256)
            replacement.value = null
            checkMatch(2048, 256)
        }
    }

    @Test
    fun replacingTheLastItemDoesNotCompareTheSnapshotAgain() {
        val dispatcher = MatchDispatcher()
        for (lazy in listOf(false, true)) withScene(dispatcher) { scene, recomposer ->
            var comparisons = 0
            fun row(id: Int) = Row(id) { comparisons++ }
            val items = List(2049, ::row).toMutableStateList()
            val query = mutableStateOf("0")
            val label: (Int, Row) -> String = { _, item -> item.id.toString() }
            var match: Int? = null
            scene.setContent {
                match = if (lazy) rememberLazyComboBoxMatch(items, label, query.value)
                else rememberComboBoxMatch(items, label, query.value)
            }
            var frame = 0L
            fun checkMatch(expected: Int) {
                repeat(6) {
                    dispatcher.flush()
                    recomposer.performFrame(++frame * 16_000_000L)
                    scene.measureAndLayout()
                    dispatcher.flush()
                }
                assertEquals(expected, match)
            }
            checkMatch(0)
            items[items.lastIndex] = row(-1)
            // Exclude the comparisons intrinsic to modifying SnapshotStateList.
            comparisons = 0
            checkMatch(0)
            assertEquals(0, comparisons, "lazy=$lazy")
            query.value = "-1"
            checkMatch(items.lastIndex)
        }
    }

    private class MatchDispatcher(private val onDispatch: () -> Unit = {}) : CoroutineDispatcher() {
        private val jobs = ConcurrentLinkedQueue<Runnable>()

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            jobs.add(block)
            onDispatch()
        }

        fun flush(run: (Runnable) -> Unit = { it.run() }) {
            var iterations = 0
            while (true) {
                val job = jobs.poll() ?: return
                check(++iterations < 2048)
                run(job)
            }
        }
    }

    private class Row(val id: Int, val compare: () -> Unit) {
        override fun equals(other: Any?): Boolean {
            compare()
            return other is Row && id == other.id
        }

        override fun hashCode() = id
    }
}
