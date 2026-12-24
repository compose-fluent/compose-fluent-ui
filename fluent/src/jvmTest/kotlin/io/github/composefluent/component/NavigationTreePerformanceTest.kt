package io.github.composefluent.component

import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.LocalAcrylicPopupEnabled
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalFluentApi::class, InternalComposeUiApi::class)
class NavigationTreePerformanceTest {
    @Test
    fun expandedTreeComposesOnlyTheVisibleChildrenAndRestoresScrolledState() = withScene { scene, recomposer ->
        val navigation = NavigationState(true, Offset.Zero)
        val open = mutableStateOf(false)
        var firstState: MutableState<Int>? = null
        val composed = mutableSetOf<Int>()
        var firstX = 0f
        var secondX = 0f
        var secondY = 0f
        var childX = 0f
        scene.setContent {
            NavigationView(
                state = navigation,
                expandedButton = {},
                menuItems = {
                    menuGroup("root", expanded = true, header = { slot ->
                        MenuItem(
                            selected = false,
                            onClick = {},
                            text = { Box(Modifier.size(10.dp).onGloballyPositioned { firstX = it.positionInRoot().x }) },
                            icon = null,
                            expandItems = true,
                            items = slot
                        )
                    }) {
                        menuGroup("nested", expanded = open.value, header = { slot ->
                            MenuItem(
                                selected = false,
                                onClick = { open.value = !open.value },
                                text = {
                                    Box(Modifier.size(10.dp).onGloballyPositioned {
                                        secondX = it.positionInRoot().x
                                        secondY = it.positionInRoot().y
                                    })
                                },
                                icon = null,
                                expandItems = open.value,
                                items = slot
                            )
                        }) {
                            items(500, key = { "leaf-$it" }, contentType = { "leaf" }) { index ->
                                assertEquals(2, LocalNavigationLevel.current)
                                val saved = rememberSaveable { mutableStateOf(0) }
                                SideEffect {
                                    composed.add(index)
                                    if (index == 0) firstState = saved
                                }
                                MenuItem(
                                    selected = index == 499,
                                    onClick = {},
                                    text = { Box(Modifier.size(10.dp).onGloballyPositioned { childX = it.positionInRoot().x }) },
                                    icon = null
                                )
                            }
                        }
                    }
                    item(key = "tail") { Box(Modifier.size(20.dp)) }
                }
            ) {}
        }
        var time = 1_000_000_000L
        fun settle() {
            repeat(20) {
                recomposer.performFrame(time)
                time += 16_000_000L
                scene.measureAndLayout()
            }
        }
        settle()
        val list = checkNotNull(navigation.menuListState)
        assertEquals(3, list.layoutInfo.totalItemsCount)
        assertTrue(composed.isEmpty())
        val label = Offset(secondX + 5f, secondY + 5f)
        scene.sendPointerEvent(PointerEventType.Press, label, button = PointerButton.Primary)
        scene.sendPointerEvent(PointerEventType.Release, label, button = PointerButton.Primary)
        settle()
        assertTrue(open.value)
        assertEquals(503, list.layoutInfo.totalItemsCount)
        assertTrue(0 in composed && composed.size < 20, "Composed ${composed.size} leaves")
        assertEquals(28f, secondX - firstX)
        assertEquals(28f, childX - secondX)
        checkNotNull(firstState).value = 7
        firstState = null
        list.requestScrollToItem(501)
        settle()
        assertTrue(499 in composed)
        assertTrue(navigation.indicatorState.selectedItem.targetState.y > 0f)
        list.requestScrollToItem(0)
        settle()
        assertEquals(7, firstState?.value)
        open.value = false
        settle()
        assertEquals(3, list.layoutInfo.totalItemsCount)
    }

    @Test
    fun compactGroupUsesAnIndependentLazyFlyout() = withScene { scene, recomposer ->
        val state = NavigationState(false, Offset.Zero)
        val composed = mutableSetOf<Int>()
        var point = Offset.Zero
        scene.setContent {
            CompositionLocalProvider(LocalAcrylicPopupEnabled provides false) {
                NavigationView(
                    displayMode = NavigationDisplayMode.LeftCompact,
                    state = state,
                    expandedButton = {},
                    menuItems = {
                        menuGroup("group", expanded = true, header = { slot ->
                            MenuItem(
                                selected = false,
                                onClick = {},
                                text = {},
                                icon = {
                                    Box(Modifier.size(16.dp).onGloballyPositioned {
                                        point = it.positionInRoot() + Offset(8f, 8f)
                                    })
                                },
                                expandItems = true,
                                items = slot
                            )
                        }) {
                            items(500) { index ->
                                SideEffect { composed.add(index) }
                                MenuItem(false, {}, { Box(Modifier.size(20.dp)) }, icon = null)
                            }
                        }
                    }
                ) { Box(Modifier.size(300.dp)) }
            }
        }
        var time = 1_000_000_000L
        val canvas = Canvas(ImageBitmap(300, 300))
        fun settle() {
            repeat(20) {
                recomposer.performFrame(time)
                time += 16_000_000L
                scene.measureAndLayout()
                scene.draw(canvas)
            }
        }
        settle()
        assertTrue(composed.isEmpty())
        scene.sendPointerEvent(PointerEventType.Press, point, button = PointerButton.Primary)
        scene.sendPointerEvent(PointerEventType.Release, point, button = PointerButton.Primary)
        settle()
        assertTrue(0 in composed && composed.size < 20, "Composed ${composed.size} flyout children")
        assertEquals(1, state.menuListState?.layoutInfo?.totalItemsCount)
    }

    @Test
    fun unsupportedKeyHistoryIsBoundedEvenWhenRowsAreReplacedInPlace() {
        data class Opaque(val value: Int) {
            override fun hashCode() = 0
        }
        val registry = SaveableStateRegistry(restoredValues = null) { it !is Opaque }
        val keys = SideMenuKeys(registry)
        keys.resize(3)
        val original = List(3) { keys.resolve(Opaque(it)) }
        assertEquals(3, original.toSet().size)
        assertEquals(original.reversed(), (2 downTo 0).map { keys.resolve(Opaque(it)) })
        repeat(100) { keys.resolve(Opaque(3 + it)) }
        assertNotEquals(original.first(), keys.resolve(Opaque(0)))
        val last = keys.resolve(Opaque(102))
        keys.resize(0)
        keys.resize(3)
        assertNotEquals(last, keys.resolve(Opaque(102)))
        assertEquals("id", keys.resolve("id"))
    }

    @Test
    fun sideItemFillAnimatesWithoutRecomposingItsContent() = withScene { scene, recomposer ->
        val source = MutableInteractionSource()
        var compositions = 0
        val normal = NavigationItemColor(Color.Red, Color.Black, Color.Black, Color.Black)
        scene.setContent {
            SideNavItem(
                selected = false,
                onSelectedChanged = {},
                indicatorState = null,
                expand = true,
                interactionSource = source,
                colors = NavigationDefaults.defaultSideItemColors(
                    default = normal,
                    hovered = normal.copy(fillColor = Color.Blue)
                ),
                text = { SideEffect { compositions++ } }
            )
        }
        var time = 1_000_000_000L
        fun frame(): Color {
            recomposer.performFrame(time)
            time += 16_000_000L
            scene.measureAndLayout()
            val image = ImageBitmap(300, 300)
            scene.draw(Canvas(image))
            return image.toPixelMap()[40, 18]
        }
        assertEquals(Color.Red, frame())
        source.tryEmit(HoverInteraction.Enter())
        repeat(2) { frame() }
        val before = compositions
        val middle = frame()
        assertTrue(middle.blue > 0f && middle.red > 0f)
        repeat(12) { frame() }
        assertEquals(Color.Blue, frame())
        assertEquals(before, compositions)
    }
}
