package io.github.composefluent.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.delete
import androidx.compose.foundation.text.input.insert
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class)
class PopupPerformanceTest {
    @Test
    fun closedEditableComboDoesNotSearchOptionsOnEveryEdit() = withScene { scene, recomposer ->
        val items = List(10_000) { "item$it" }
        val state = TextFieldState()
        var reads = 0
        scene.setContent {
            EditableComboBox(
                state = state,
                items = items,
                itemText = { _, item ->
                    reads++
                    item
                },
                onSelectionChange = { _, _ -> },
                onValueConfirmed = {}
            ) { _, _ -> }
        }
        var frame = 0L
        for (text in listOf("", "x", "xy", items.first(), items.last())) {
            state.setTextAndPlaceCursorAtEnd(text)
            repeat(4) {
                recomposer.performFrame(++frame * 16_000_000L)
                scene.measureAndLayout()
            }
            assertEquals(0, reads)
        }
    }

    @Test
    fun lazyEditableComboValidatesOnlyTheIndexedCandidate() = withScene { scene, recomposer ->
        val items = List(10_000) { "item$it" }
        val state = TextFieldState("missing")
        val candidates = mutableListOf<Int>()
        scene.setContent {
            LazyEditableComboBox(
                state = state,
                items = items,
                itemText = { index, item ->
                    candidates += index
                    item
                },
                itemIndex = { text -> if (text == items.last()) items.lastIndex else null },
                matchDebounceMillis = 0,
                onSelectionChange = { _, _ -> },
                onValueConfirmed = {}
            ) { _, _ -> }
        }
        var frame = 0L
        fun settle() = repeat(4) {
            recomposer.performFrame(++frame * 16_000_000L)
            scene.measureAndLayout()
        }
        settle()
        assertTrue(candidates.isEmpty())
        state.setTextAndPlaceCursorAtEnd(items.last())
        settle()
        assertEquals(listOf(items.lastIndex), candidates)
    }

    @Test
    fun ordinaryComboBoxesComposeOnlyVisibleRowsForLargeLists() {
        for (editable in listOf(false, true)) withScene { scene, recomposer ->
            val items = List(500) { it }
            val seen = mutableSetOf<Int>()
            val state = TextFieldState("499")
            val row: @Composable (Int, Int) -> Unit = { index, _ ->
                DisposableEffect(index) {
                    seen += index
                    onDispose {}
                }
                Box(Modifier.size(30.dp, 18.dp))
            }
            scene.setContent {
                val base = LocalWindowInfo.current
                val window = object : WindowInfo by base { override val containerSize = IntSize(300, 300) }
                CompositionLocalProvider(LocalWindowInfo provides window) {
                    Box(Modifier.offset(y = 134.dp)) {
                        if (editable) {
                            EditableComboBox(
                                state = state, items = items, itemText = { _, item -> item.toString() },
                                onSelectionChange = { _, _ -> }, onValueConfirmed = {},
                                modifier = Modifier.width(160.dp), content = row
                            )
                        } else {
                            ComboBox(
                                items = items, selected = null, onSelectionChange = { _, _ -> },
                                modifier = Modifier.width(160.dp), content = row
                            )
                        }
                    }
                }
            }
            var frame = 0L
            fun settle() = repeat(20) {
                recomposer.performFrame(++frame * 16_000_000L)
                scene.measureAndLayout()
            }
            settle()
            assertTrue(seen.isEmpty())
            val point = Offset(if (editable) 144f else 32f, 150f)
            scene.sendPointerEvent(PointerEventType.Move, point)
            scene.sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
            settle()
            val target = if (editable) items.lastIndex else 0
            assertTrue(target in seen, "Missing initial row $target in $seen")
            assertTrue(seen.size < 20, "Expected a viewport of rows, composed ${seen.size}")
        }
    }

    @Test
    fun defaultComboTypeDoesNotFetchItemsForLazyLayoutMetadata() {
        val selected = 50_000
        var defaultReads = 0
        for (customType in listOf(false, true)) withScene { scene, recomposer ->
            var reads = 0
            var typeQueries = 0
            val items = object : AbstractList<Int>() {
                override val size = 100_000
                override fun get(index: Int): Int {
                    reads++
                    return index + 1
                }
            }
            val seen = mutableSetOf<Int>()
            val row: @Composable (Int, Int) -> Unit = { index, value ->
                assertEquals(index + 1, value)
                seen += index
                Box(Modifier.size(30.dp, 18.dp))
            }
            scene.setContent {
                val base = LocalWindowInfo.current
                val window = object : WindowInfo by base { override val containerSize = IntSize(300, 300) }
                CompositionLocalProvider(LocalWindowInfo provides window) {
                    val modifier = Modifier.offset(y = 134.dp).width(160.dp)
                    if (customType) {
                        LazyComboBox(
                            items, selected, { _, _ -> }, modifier,
                            contentType = { index, value ->
                                assertEquals(index + 1, value)
                                typeQueries++
                                null
                            },
                            content = row
                        )
                    } else {
                        LazyComboBox(items, selected, { _, _ -> }, modifier, content = row)
                    }
                }
            }
            var frame = 0L
            fun settle() = repeat(20) {
                recomposer.performFrame(++frame * 16_000_000L)
                scene.measureAndLayout()
            }
            settle()
            reads = 0
            seen.clear()
            val point = Offset(32f, 150f)
            scene.sendPointerEvent(PointerEventType.Move, point)
            scene.sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
            settle()
            assertTrue(selected in seen && seen.size in 2..20)
            if (customType) {
                assertTrue(typeQueries > 0)
                // Both paths return a null type. Only an explicit factory needs
                // the item for each metadata request in addition to row reads.
                assertEquals(defaultReads + typeQueries, reads)
            } else {
                defaultReads = reads
            }
        }
    }

    @Test
    fun clampedLazyPopupWithoutSelectionKeepsFirstRow() = withScene { scene, recomposer ->
        val items = List(500) { it }
        val seen = mutableSetOf<Int>()
        val mounted = mutableSetOf<Int>()
        scene.setContent {
            Box(Modifier.offset(y = 8.dp).size(120.dp, 32.dp)) {
                LazyComboBoxPopup(
                    expanded = true,
                    minWidth = 120.dp,
                    maxHeight = 244.dp,
                    items = items,
                    selectedIndex = null,
                    key = null,
                    contentType = { _, _ -> null },
                    onItemSelected = { _, _ -> },
                    onDismissRequest = {}
                ) { index, _ ->
                    DisposableEffect(index) {
                        seen += index
                        mounted += index
                        onDispose { mounted -= index }
                    }
                    Box(Modifier.size(30.dp, 18.dp))
                }
            }
        }
        repeat(40) {
            recomposer.performFrame((it + 1) * 16_000_000L)
            scene.measureAndLayout()
        }
        assertTrue(0 in mounted, "Opening without a selection scrolled to $mounted")
        assertTrue(seen.size < 20, "Expected a viewport of rows, composed ${seen.size}")
    }

    @Test
    fun suggestionsAndTeachingTipKeepTheirContentWhilePositioning() {
        for (tip in listOf(false, true)) withScene { scene, recomposer ->
            var entries = 0
            var exits = 0
            val visible = mutableStateOf(true)
            val body: @Composable () -> Unit = {
                DisposableEffect(Unit) {
                    entries++
                    onDispose { exits++ }
                }
                Box(Modifier.size(80.dp, 50.dp))
            }
            scene.setContent {
                if (tip) {
                    TeachingTip(
                        visible = visible.value,
                        onDismissRequest = {},
                        target = Rect(120f, 228f, 150f, 260f),
                        content = body
                    )
                } else {
                    AutoSuggestBoxDefaults.suggestFlyout(
                        expanded = visible.value, onDismissRequest = {}, content = body
                    )
                }
            }
            var frame = 0L
            fun settle() = repeat(30) {
                recomposer.performFrame(++frame * 16_000_000L)
                scene.measureAndLayout()
            }
            settle()
            assertEquals(1, entries)
            assertEquals(0, exits)
            visible.value = false
            settle()
            assertEquals(1, exits)
        }
    }

    @Test
    fun scaleKeepsResolvedEdgeFixedOnEntryAndExit() {
        for (above in listOf(false, true)) withScene { scene, recomposer ->
            val visible = mutableStateOf(true)
            val origin = mutableStateOf(TransformOrigin.Center)
            val provider = object : FlyoutPositionProvider(Density(1f)) {
                override fun calculatePosition(
                    anchorBounds: IntRect,
                    windowSize: IntSize,
                    layoutDirection: LayoutDirection,
                    popupContentSize: IntSize
                ): IntOffset {
                    origin.value = TransformOrigin(0.5f, if (above) 1f else 0f)
                    applyAnimation = true
                    return IntOffset(100, 100)
                }
            }
            scene.setContent {
                BasicFlyout(
                    visible = visible.value,
                    onDismissRequest = {},
                    positionProvider = provider,
                    scaleOrigin = { origin.value },
                    useAcrylic = false,
                    contentPadding = PaddingValues(0.dp),
                    elevation = 0.dp
                ) {
                    Box(Modifier.size(100.dp).background(Color.Red))
                }
            }
            fun frame(ms: Long): List<Int> {
                recomposer.performFrame(1_000_000_000L + ms * 1_000_000L)
                scene.measureAndLayout()
                val image = ImageBitmap(300, 300)
                scene.draw(Canvas(image))
                val pixels = image.toPixelMap()
                return (0 until 300).filter { pixels[150, it].alpha > 0.1f }
            }
            fun assertPartial(rows: List<Int>) {
                assertTrue(rows.size in 1..99, "Expected scaled popup, got $rows")
                if (above) assertEquals(199, rows.last()) else assertEquals(100, rows.first())
            }
            repeat(3) { assertTrue(frame(0).isEmpty()) }
            assertPartial(frame(30))
            assertEquals((100..199).toList(), frame(230))
            visible.value = false
            frame(240)
            frame(250)
            assertPartial(frame(280))
            assertTrue(frame(480).isEmpty())
        }
    }

    @Test
    fun decorationsWithoutPlaceholderOrClearButtonDoNotFormatAgain() {
        fun callsPerEdit(fluent: Boolean): List<Int> {
            val counts = mutableListOf<Int>()
            withScene { scene, recomposer ->
                val state = TextFieldState("a")
                var calls = 0
                val format = OutputTransformation {
                    calls++
                    insert(0, "(")
                }
                scene.setContent {
                    if (fluent) TextField(state, isClearable = false, outputTransformation = format)
                    else BasicTextField(state, outputTransformation = format)
                }
                var frame = 0L
                fun settle() = repeat(4) {
                    recomposer.performFrame(++frame * 16_000_000L)
                    scene.measureAndLayout()
                }
                settle()
                for (text in listOf("ab", "abc", "abcd")) {
                    calls = 0
                    state.setTextAndPlaceCursorAtEnd(text)
                    settle()
                    counts += calls
                }
            }
            return counts
        }
        assertEquals(callsPerEdit(false), callsPerEdit(true))
    }

    @Test
    fun placeholderFollowsTransformedEmptiness() = withScene { scene, recomposer ->
        val state = TextFieldState("hidden")
        var placeholderVisible = false
        val format = OutputTransformation {
            if (length == 0) insert(0, "(") else delete(0, length)
        }
        scene.setContent {
            TextField(
                state = state,
                outputTransformation = format,
                placeholder = {
                    DisposableEffect(Unit) {
                        placeholderVisible = true
                        onDispose { placeholderVisible = false }
                    }
                }
            )
        }
        var frame = 0L
        fun settle() = repeat(4) {
            recomposer.performFrame(++frame * 16_000_000L)
            scene.measureAndLayout()
        }
        settle()
        assertTrue(placeholderVisible)
        state.setTextAndPlaceCursorAtEnd("")
        settle()
        assertTrue(!placeholderVisible)
    }
}
