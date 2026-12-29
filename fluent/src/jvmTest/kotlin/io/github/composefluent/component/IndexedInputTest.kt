package io.github.composefluent.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.delete
import androidx.compose.foundation.text.input.insert
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class IndexedInputTest {
    @Test
    fun firstMatchSurvivesDebounceAndRebuildsWhenLabelsOrDataChange() = withScene { scene, recomposer ->
        val data = List(500) { it }.toMutableStateList()
        val prefix = mutableStateOf("")
        val query = mutableStateOf<String?>("missing")
        var reads = 0
        var match: Int? = null
        val label: (Int, Int) -> String = { _, value ->
            reads++
            prefix.value + (value % 100)
        }
        scene.setContent { match = rememberComboBoxMatch(data, label, query.value) }
        var frame = 0L
        fun settle() = repeat(4) {
            recomposer.performFrame(++frame * 16_000_000L)
            scene.measureAndLayout()
        }
        settle()
        assertEquals(null, match)
        assertEquals(500, reads)
        query.value = null
        settle()
        assertEquals(null, match)
        query.value = "42"
        settle()
        assertEquals(42, match)
        assertEquals(500, reads)
        data[42] = 0
        settle()
        assertEquals(142, match)
        prefix.value = "v"
        settle()
        assertEquals(null, match)
        query.value = "v42"
        settle()
        assertEquals(142, match)
    }

    @Test
    fun lazySearchStopsAtTheFirstMatchingBatchAndRestartsAfterDataChanges() = withScene { scene, recomposer ->
        val items = List(10_000) { it }.toMutableStateList()
        val query = mutableStateOf<String?>("v1")
        val prefix = mutableStateOf("v")
        var reads = 0
        var selected: Int? = null
        val label: (Int, Int) -> String = { _, value ->
            reads++
            prefix.value + (value % 1000)
        }
        scene.setContent { selected = rememberLazyComboBoxMatch(items, label, query.value) }
        var frame = 0L
        fun settle() = repeat(6) {
            recomposer.performFrame(++frame * 16_000_000L)
            scene.measureAndLayout()
        }
        settle()
        assertEquals(1, selected)
        assertTrue(reads in 2..256, "A match in the first batch read $reads labels")
        val initial = reads
        query.value = null
        settle()
        assertEquals(null, selected)
        query.value = "v2"
        settle()
        assertEquals(2, selected)
        assertEquals(initial, reads)
        items[2] = 3
        settle()
        assertEquals(1002, selected)
        prefix.value = "other"
        query.value = "other3"
        settle()
        assertEquals(2, selected)
        items.clear()
        settle()
        assertEquals(null, selected)
    }

    @Test
    fun closedFieldsSkipLabelSearchAndOpenFieldsReuseIt() {
        for (mode in listOf("ordinary", "lazy", "external")) withScene { scene, recomposer ->
            val data = List(10_000) { "row$it" }
            val state = TextFieldState("absent")
            var reads = 0
            var lookups = 0
            val label: (Int, String) -> String = { _, item -> reads++; item }
            val mounted = mutableSetOf<Int>()
            val row: @Composable (Int, String) -> Unit = { i, _ ->
                DisposableEffect(i) {
                    mounted.add(i)
                    onDispose { mounted.remove(i) }
                }
                Box(Modifier.size(30.dp, 18.dp))
            }
            scene.setContent {
                val base = LocalWindowInfo.current
                val window = remember(base) {
                    object : WindowInfo by base { override val containerSize = IntSize(300, 300) }
                }
                CompositionLocalProvider(LocalWindowInfo provides window) {
                    Box(Modifier.offset(y = 134.dp)) {
                        val field = Modifier.width(160.dp)
                        when (mode) {
                            "ordinary" -> EditableComboBox(
                                state, data, label, { _, _ -> }, {}, modifier = field, content = row
                            )
                            "lazy" -> LazyEditableComboBox(
                                state, data, label, { _, _ -> }, {}, modifier = field,
                                matchDebounceMillis = 0, content = row
                            )
                            else -> EditableComboBox(
                                state, data, label, { _, _ -> }, {}, modifier = field, content = row,
                                itemIndex = {
                                    lookups++
                                    when (it) {
                                        "stale" -> 3
                                        "invalid" -> data.size
                                        data.last() -> data.lastIndex
                                        else -> null
                                    }
                                }
                            )
                        }
                    }
                }
            }
            var frame = 0L
            fun settle() = repeat(12) {
                recomposer.performFrame(++frame * 16_000_000L)
                scene.measureAndLayout()
            }
            settle()
            state.setTextAndPlaceCursorAtEnd("unknown")
            settle()
            assertEquals(0, reads)
            assertEquals(0, lookups)
            val point = Offset(144f, 150f)
            scene.sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
            settle()
            assertTrue(mounted.size in 1..20, "$mode loaded ${mounted.size} rows")
            assertEquals(if (mode == "external") 0 else data.size, reads)
            reads = 0
            for (value in listOf("foo", "foob", "foobar", "invalid")) {
                state.setTextAndPlaceCursorAtEnd(value)
                settle()
            }
            assertEquals(0, reads)
            if (mode == "external") {
                assertTrue(lookups > 0)
                state.setTextAndPlaceCursorAtEnd("stale")
                settle()
                assertEquals(1, reads)
            }
        }
    }

    @Test
    fun decoratedTextUsesTheRenderedValueAndForwardsLayout() {
        for (hasPlaceholder in listOf(false, true)) withScene { scene, recomposer ->
            val state = TextFieldState("input")
            var calls = 0
            var displayed: String? = null
            var showing = false
            val transform = OutputTransformation {
                calls++
                if (asCharSequence().toString() == "hidden") delete(0, length) else insert(0, "(")
            }
            scene.setContent {
                TextField(
                    state, modifier = Modifier.width(180.dp), outputTransformation = transform,
                    placeholder = if (hasPlaceholder) {
                        {
                            DisposableEffect(Unit) {
                                showing = true
                                onDispose { showing = false }
                            }
                        }
                    } else null,
                    onTextLayout = { getResult -> displayed = getResult()?.layoutInput?.text?.text }
                )
            }
            var frame = 0L
            fun settle() = repeat(6) {
                recomposer.performFrame(++frame * 16_000_000L)
                scene.measureAndLayout()
            }
            settle()
            val point = Offset(12f, 12f)
            scene.sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
            settle()
            for (text in listOf("a", "ab", "hidden", "", "text")) {
                calls = 0
                state.setTextAndPlaceCursorAtEnd(text)
                settle()
                assertEquals(1, calls, "duplicate transform for '$text'")
                assertEquals(if (text == "hidden") "" else "($text", displayed)
                assertEquals(hasPlaceholder && text == "hidden", showing)
                assertEquals(text, state.text.toString())
            }
        }
    }
}
