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
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.LocalAcrylicPopupEnabled
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalFluentApi::class, InternalComposeUiApi::class, ExperimentalUuidApi::class)
class TopNavigationPerformanceTest {
    @Test
    fun directGroupsLoadLargeListsOnDemandAndPreserveWrappedContent() {
        for ((count, wrapped) in listOf(4 to false, 500 to false, 40 to true)) withScene { scene, recomposer ->
            val navigation = NavigationState(false, Offset.Zero)
            val seen = mutableSetOf<Int>()
            val types = mutableSetOf<Int>()
            var mounted = 0
            var wrapperMounted = false
            var point: Offset? = null
            var dismiss: (() -> Unit)? = null
            scene.setContent {
                val base = LocalWindowInfo.current
                val window = remember(base) {
                    object : WindowInfo by base { override val containerSize = IntSize(300, 300) }
                }
                CompositionLocalProvider(LocalWindowInfo provides window, LocalAcrylicPopupEnabled provides false) {
                    NavigationView(
                        state = navigation,
                        displayMode = NavigationDisplayMode.Top,
                        expandedButton = {},
                        menuItems = {
                            menuGroup("group", expanded = true, header = { slot ->
                                val content: @Composable MenuFlyoutContainerScope.() -> Unit = if (wrapped) {
                                    {
                                        DisposableEffect(Unit) {
                                            wrapperMounted = true
                                            onDispose { wrapperMounted = false }
                                        }
                                        Box(Modifier.size(12.dp))
                                        slot()
                                    }
                                } else slot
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
                                    items = content
                                )
                            }) {
                                item { Box(Modifier.size(10.dp)) }
                                items(count, key = { "entry-$it" }, contentType = {
                                    types.add(it)
                                    "entry"
                                }) { index ->
                                    DisposableEffect(index) {
                                        mounted++
                                        seen += index
                                        onDispose { mounted-- }
                                    }
                                    if (index == 0) SideEffect { dismiss = { flyoutDismissRequest() } }
                                    MenuItem(false, {}, { Box(Modifier.size(20.dp)) }, icon = null)
                                }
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
            } else {
                assertEquals(count, mounted)
                assertTrue(types.isEmpty())
            }
            checkNotNull(dismiss).invoke()
            settle()
            assertEquals(0, mounted)
            assertEquals(false, wrapperMounted)
        }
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
