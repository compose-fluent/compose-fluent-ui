package io.github.composefluent.component

import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.LocalAcrylicPopupEnabled
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalFluentApi::class, InternalComposeUiApi::class, ExperimentalUuidApi::class)
class TopNavigationPerformanceTest {
    @Test
    fun directGroupsLoadLargeListsOnDemandAndPreserveWrappedContent() {
        checkGroup(4)
        checkGroup(500)
        checkGroup(40, wrapped = true)
    }

    @Test
    fun nestedGroupsLoadLargeListsOnDemandAndPreserveWrappedContent() {
        checkGroup(4, nested = true)
        checkGroup(500, nested = true)
        checkGroup(40, nested = true, wrapped = true)
    }

    @Composable
    private fun PopupWindow(content: @Composable () -> Unit) {
        val base = LocalWindowInfo.current
        val window = remember(base) {
            object : WindowInfo by base { override val containerSize = IntSize(300, 300) }
        }
        CompositionLocalProvider(LocalWindowInfo provides window, LocalAcrylicPopupEnabled provides false, content = content)
    }

    @Test
    fun moreMenuSplitsIntervalsAndLoadsExpandedChildrenOnDemand() = withScene { scene, recomposer ->
        val expanded = mutableStateOf(false)
        val seen = mutableSetOf<Int>()
        var mounted = 0
        var headers = 0
        var splitRows = 0
        var more: Offset? = null
        var firstY = -1f
        scene.setContent {
            PopupWindow {
                NavigationView(displayMode = NavigationDisplayMode.Top, menuItems = {
                    item("prefix") {
                        assertEquals(NavigationDisplayMode.Top, displayMode)
                        Box(Modifier.size(20.dp))
                    }
                    // Only the first of these two items fits. The second keeps its local index in More.
                    items(2, key = { "row-$it" }) { index ->
                        if (displayMode == NavigationDisplayMode.Left) {
                            assertEquals(1, index)
                            DisposableEffect(Unit) {
                                splitRows++
                                onDispose { splitRows-- }
                            }
                            Box(Modifier.size(150.dp, 20.dp))
                        } else {
                            Box(Modifier.size(160.dp, 40.dp).onGloballyPositioned {
                                if (index == 0) more = it.positionInRoot() + Offset(it.size.width + 20f, 20f)
                            })
                        }
                    }
                    menuGroup("inner", expanded.value, header = { slot ->
                        assertEquals(NavigationDisplayMode.Left, displayMode)
                        assertTrue(LocalNavigationExpand.current)
                        assertEquals(0, LocalNavigationLevel.current)
                        DisposableEffect(Unit) {
                            headers++
                            onDispose { headers-- }
                        }
                        MenuItem(
                            false, {}, { Box(Modifier.size(20.dp)) }, icon = null,
                            expandItems = expanded.value, items = slot
                        )
                    }) {
                        items(500, key = { "leaf-$it" }) { index ->
                            assertEquals(1, LocalNavigationLevel.current)
                            DisposableEffect(index) {
                                mounted++
                                seen.add(index)
                                onDispose { mounted-- }
                            }
                            MenuItem(false, {}, {
                                Box(Modifier.size(18.dp).onGloballyPositioned {
                                    if (index == 0) firstY = it.positionInRoot().y
                                })
                            }, icon = null)
                        }
                    }
                }) { Box(Modifier.size(300.dp)) }
            }
        }
        val canvas = Canvas(ImageBitmap(300, 300))
        var frame = 0L
        fun settle() = repeat(32) {
            recomposer.performFrame(++frame * 16_000_000L)
            scene.measureAndLayout()
            scene.draw(canvas)
        }
        settle()
        assertEquals(0, headers)
        val point = checkNotNull(more)
        scene.sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
        scene.sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
        settle()
        assertEquals(1, headers)
        assertEquals(1, splitRows)
        assertTrue(seen.isEmpty())
        expanded.value = true
        settle()
        assertEquals(1, headers)
        assertEquals(1, splitRows)
        assertTrue(seen.size in 1..19, "Opened ${seen.size} of 500 children")
        assertTrue(mounted in 1..19)
        assertTrue(firstY in 0f..300f, "First child at $firstY")
        expanded.value = false
        settle()
        assertEquals(1, headers)
        assertEquals(1, splitRows)
        assertEquals(0, mounted)
    }

    private fun checkGroup(count: Int, nested: Boolean = false, wrapped: Boolean = false) =
        withScene { scene, recomposer ->
            val navigation = NavigationState(false, Offset.Zero)
            val seen = mutableSetOf<Int>()
            val types = mutableSetOf<Int>()
            var mounted = 0
            var wrapperMounted = false
            var headerMounted = false
            var firstChild = Offset.Zero
            var point: Offset? = null
            var dismiss: (() -> Unit)? = null
            val expanded = mutableStateOf(true)
            val customHeader = mutableStateOf(false)
            fun wrap(
                slot: @Composable MenuFlyoutContainerScope.() -> Unit
            ): @Composable MenuFlyoutContainerScope.() -> Unit = {
                DisposableEffect(Unit) {
                    wrapperMounted = true
                    onDispose { wrapperMounted = false }
                }
                Box(Modifier.size(12.dp))
                slot()
            }
            scene.setContent {
                PopupWindow {
                    NavigationView(
                        state = navigation,
                        displayMode = NavigationDisplayMode.Top,
                        expandedButton = {},
                        menuItems = {
                            menuGroup("group", expanded = true, header = { slot ->
                                MenuItem(
                                    selected = false,
                                    onClick = {},
                                    text = { Box(Modifier.size(24.dp, 16.dp)) },
                                    icon = {
                                        Box(Modifier.size(16.dp).onGloballyPositioned {
                                            point = it.positionInRoot() + Offset(8f, 8f)
                                        })
                                    },
                                    expandItems = true,
                                    items = if (wrapped && !nested) wrap(slot) else slot
                                )
                            }) {
                                item { Box(Modifier.size(10.dp)) }
                                val entries: NavigationMenuScope.() -> Unit = {
                                    items(count, key = if (nested) null else { index -> "entry-$index" }, contentType = {
                                        types.add(it)
                                        "entry"
                                    }) { index ->
                                        DisposableEffect(index) {
                                            mounted++
                                            seen += index
                                            onDispose { mounted-- }
                                        }
                                        if (index == 0) SideEffect { dismiss = { flyoutDismissRequest() } }
                                        assertEquals(if (nested) 1 else 0, LocalNavigationLevel.current)
                                        MenuItem(false, {}, {
                                            Box(Modifier.size(20.dp).onGloballyPositioned {
                                                if (index == 0) firstChild = it.positionInWindow() + Offset(10f, 10f)
                                            })
                                        }, icon = null)
                                    }
                                }
                                if (nested) {
                                    menuGroup("inner", expanded = expanded.value, header = { slot ->
                                        DisposableEffect(Unit) {
                                            headerMounted = true
                                            onDispose { headerMounted = false }
                                        }
                                        if (customHeader.value) {
                                            Box(Modifier.size(14.dp))
                                        } else {
                                            MenuItem(
                                                false, {}, { Box(Modifier.size(10.dp)) }, icon = null,
                                                expandItems = expanded.value, items = if (wrapped) wrap(slot) else slot
                                            )
                                        }
                                    }, children = entries)
                                } else entries()
                            }
                        }
                    ) { Box(Modifier.size(300.dp)) }
                }
            }
            val canvas = Canvas(ImageBitmap(300, 300))
            var frame = 0L
            fun settle() = repeat(24) {
                recomposer.performFrame(++frame * 16_000_000L)
                scene.measureAndLayout()
                scene.draw(canvas)
            }
            settle()
            assertTrue(seen.isEmpty())
            val hit = checkNotNull(point)
            scene.sendPointerEvent(PointerEventType.Press, hit, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, hit, button = PointerButton.Primary)
            settle()
            assertEquals(wrapped, wrapperMounted)
            assertTrue(0 in seen)
            if (count == 500) {
                assertTrue(seen.size < 20, "Opened ${seen.size} of $count children")
                assertTrue(mounted in 1..19)
                assertTrue(0 in types)
                if (nested) {
                    expanded.value = false
                    settle()
                    assertEquals(0, mounted)
                    expanded.value = true
                    settle()
                    assertTrue(mounted in 1..19)
                    customHeader.value = true
                    settle()
                    assertEquals(0, mounted)
                    customHeader.value = false
                    settle()
                    assertTrue(mounted in 1..19)
                    assertTrue(headerMounted)
                    // Leaving the viewport disposes the header, not its expanded children.
                    val before = seen.size
                    scene.sendPointerEvent(PointerEventType.Scroll, firstChild, scrollDelta = Offset(0f, 30f))
                    settle()
                    assertFalse(headerMounted)
                    assertTrue(seen.size > before)
                    assertTrue(mounted in 1..19)
                }
            } else {
                assertEquals(count, mounted)
                assertTrue(types.isEmpty())
            }
            checkNotNull(dismiss).invoke()
            settle()
            assertEquals(0, mounted)
            assertEquals(false, wrapperMounted)
        }

    @Test
    fun onlyPreviouslyAndCurrentlySelectedRowsRecompose() = withScene { scene, recomposer ->
        val selection = MenuBarSelection()
        val keys = List(30) { MenuBarItem(Uuid.random()) }
        val updates = IntArray(keys.size)
        val selected = BooleanArray(keys.size)
        val attached = mutableStateOf(true)
        scene.setContent {
            if (attached.value) keys.forEachIndexed { index, item ->
                ObserveSelection(selection, item) { active ->
                    updates[index]++
                    selected[index] = active
                }
            }
        }
        var frame = 0L
        fun settle() = repeat(3) {
            recomposer.performFrame(++frame * 16_000_000L)
            scene.measureAndLayout()
        }
        settle()
        selection.currentItem = keys[0]
        settle()
        updates.fill(0)
        repeat(10) {
            selection.currentItem = keys[1 - it % 2]
            settle()
        }
        assertEquals(10, updates[0])
        assertEquals(10, updates[1])
        assertEquals(0, updates.drop(2).sum())
        assertTrue(selected[0] && !selected[1])
        attached.value = false
        settle()
        selection.currentItem = keys[4]
        attached.value = true
        settle()
        assertTrue(selected[4] && !selected[0])
    }

    @Composable
    private fun ObserveSelection(selection: MenuBarSelection, item: MenuBarItem, observe: (Boolean) -> Unit) {
        val active = selection.isSelected(item)
        SideEffect { observe(active) }
    }

    @Test
    fun externalMenuScopeCanSupplyItsOwnCurrentItemGetter() = withScene { scene, recomposer ->
        val key = MenuBarItem(Uuid.random())
        val scope = object : MenuBarScope {
            override var currentItem: MenuBarItem? = null
            @Composable
            override fun registerMenuBarItem(interactionSource: InteractionSource) = key
        }
        val width = mutableStateOf(60.dp)
        var open = false
        scene.setContent {
            CompositionLocalProvider(LocalAcrylicPopupEnabled provides false) {
                with(scope) {
                    MenuBarItem(
                        items = {
                            DisposableEffect(Unit) {
                                open = true
                                onDispose { open = false }
                            }
                            Box(Modifier.size(20.dp))
                        },
                        modifier = Modifier.width(width.value)
                    ) { Box(Modifier.size(16.dp)) }
                }
            }
        }
        var frame = 0L
        fun settle() = repeat(24) {
            recomposer.performFrame(++frame * 16_000_000L)
            scene.measureAndLayout()
        }
        settle()
        assertEquals(false, open)
        scope.currentItem = key
        width.value = 80.dp
        settle()
        assertTrue(open)
        scope.currentItem = null
        width.value = 60.dp
        settle()
        assertEquals(false, open)
    }
}
