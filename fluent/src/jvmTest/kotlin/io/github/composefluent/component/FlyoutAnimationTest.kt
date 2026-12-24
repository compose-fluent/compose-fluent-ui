package io.github.composefluent.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.FrameRecomposer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.registerSkikoComposeImplementation
import androidx.compose.ui.scene.CanvasLayersComposeScene
import androidx.compose.ui.scene.ComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.FluentTheme
import io.github.composefluent.LocalAcrylicPopupEnabled
import io.github.composefluent.scheme.VisualState
import io.github.composefluent.scheme.VisualStateScheme
import java.awt.EventQueue
import kotlinx.coroutines.CoroutineDispatcher
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class, ExperimentalFluentApi::class, ExperimentalFoundationApi::class)
class FlyoutAnimationTest {
    @Test
    fun menuMeasuresEachLabelOnceAfterIntrinsicSizing() = withScene { scene, recomposer ->
        val calls = IntArray(12)
        scene.setContent {
            MenuFlyoutColumn(Modifier) {
                repeat(calls.size) { index ->
                    MenuFlyoutItem(
                        onClick = {},
                        modifier = Modifier.padding(horizontal = (index % 3).dp),
                        text = {
                            Box(Modifier.layout { measurable, constraints ->
                                calls[index]++
                                val child = measurable.measure(constraints)
                                layout(child.width, child.height) { child.place(0, 0) }
                            }.size(32.dp, 12.dp))
                        },
                        trailing = { Text("Ctrl+$index") }
                    )
                }
            }
        }
        recomposer.performFrame(1_000_000_000L)
        scene.measureAndLayout()
        scene.draw(Canvas(ImageBitmap(300, 300)))
        // Modifier.layout runs once for maxIntrinsicWidth and once for actual measurement.
        assertEquals(List(calls.size) { 2 }, calls.toList())
    }

    @Test
    fun menuAlignsMixedIconsAndShortcutsOnFirstFrame() {
        for (direction in LayoutDirection.entries) withScene { scene, recomposer ->
            scene.setContent {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    MenuFlyoutColumn(Modifier) {
                        MenuFlyoutItem(
                            onClick = {},
                            text = { Box(Modifier.size(62.dp, 12.dp).background(Color.Red)) },
                            trailing = { Box(Modifier.size(16.dp, 12.dp).background(Color.Blue)) }
                        )
                        MenuFlyoutSeparator()
                        MenuFlyoutItem(
                            onClick = {},
                            icon = { Box(Modifier.size(16.dp).background(Color.Green)) },
                            text = { Box(Modifier.size(20.dp, 12.dp).background(Color.Red)) },
                            trailing = { Box(Modifier.size(48.dp, 12.dp).background(Color.Blue)) }
                        )
                        // A plain list item in the same subtree keeps its own layout.
                        ListItem(onClick = {}, text = { Box(Modifier.size(12.dp).background(Color.Magenta)) })
                    }
                }
            }
            recomposer.performFrame(1_000_000_000L)
            scene.measureAndLayout()
            val image = ImageBitmap(300, 300)
            scene.draw(Canvas(image))
            val pixels = image.toPixelMap()
            fun starts(color: Color) = (0 until 150).mapNotNull { y ->
                (0 until 184).firstOrNull { x ->
                    pixels[if (direction == LayoutDirection.Ltr) x else 183 - x, y] == color
                }
            }
            assertEquals(List(12) { 17 }, starts(Color.Magenta), direction.name)
            assertEquals(List(16) { 17 }, starts(Color.Green), direction.name)
            assertEquals(List(24) { 45 }, starts(Color.Red), direction.name)
            assertEquals(List(24) { 119 }, starts(Color.Blue), direction.name)
        }
    }

    @Test
    fun menuAlignsLabelsAndShortcutsAcrossDifferentRowInsets() {
        for (direction in LayoutDirection.entries) withScene { scene, recomposer ->
            scene.setContent {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    MenuFlyoutColumn(Modifier.size(220.dp, 100.dp)) {
                        MenuFlyoutItem(
                            onClick = {},
                            modifier = Modifier.padding(horizontal = 6.dp),
                            text = { Box(Modifier.size(30.dp, 8.dp).background(Color.Red)) },
                            trailing = { Box(Modifier.size(12.dp, 8.dp).background(Color.Blue)) }
                        )
                        MenuFlyoutItem(
                            onClick = {},
                            icon = { Box(Modifier.size(16.dp)) },
                            text = { Box(Modifier.size(24.dp, 8.dp).background(Color.Red)) },
                            trailing = { Box(Modifier.size(30.dp, 8.dp).background(Color.Blue)) }
                        )
                    }
                }
            }
            recomposer.performFrame(1_000_000_000L)
            scene.measureAndLayout()
            val image = ImageBitmap(300, 300)
            scene.draw(Canvas(image))
            val pixels = image.toPixelMap()
            fun starts(color: Color) = (0 until 100).mapNotNull { y ->
                (0 until 220).firstOrNull { x ->
                    pixels[if (direction == LayoutDirection.Ltr) x else 219 - x, y] == color
                }
            }
            assertEquals(List(16) { 51 }, starts(Color.Red), direction.name)
            assertEquals(List(16) { 167 }, starts(Color.Blue), direction.name)
        }
    }

    @Test
    fun menuUpdatesOtherRowsWhenIconChangesAtFixedWidth() = withScene { scene, recomposer ->
        val hasIcon = mutableStateOf(false)
        scene.setContent {
            MenuFlyoutColumn(Modifier.size(200.dp, 110.dp)) {
                MenuFlyoutItem(onClick = {}, text = { Box(Modifier.size(14.dp).background(Color.Red)) })
                MenuFlyoutItem(
                    onClick = {},
                    icon = if (hasIcon.value) ({ Box(Modifier.size(16.dp)) }) else null,
                    text = { Box(Modifier.size(14.dp)) }
                )
            }
        }
        listOf(false, true, false).forEachIndexed { index, visible ->
            hasIcon.value = visible
            recomposer.performFrame(1_000_000_000L + index * 16_000_000L)
            scene.measureAndLayout()
            val image = ImageBitmap(300, 300)
            scene.draw(Canvas(image))
            val pixels = image.toPixelMap()
            val start = (0 until 200).first { x -> (0 until 50).any { y -> pixels[x, y] == Color.Red } }
            assertEquals(if (visible) 45 else 17, start)
        }
    }

    @Test
    fun submenuArrowLeavesRoomForNewLabel() = withScene { scene, recomposer ->
        var menuLines = 0
        var standaloneLines = 0
        scene.setContent {
            val container = rememberNavigationItemsFlyoutScope(true) {}
            MenuFlyoutColumn(Modifier) {
                val scope = rememberMenuContainerScope(container)
                scope.MenuFlyoutItem(
                    items = {},
                    text = { Text("New", onTextLayout = { menuLines = it.lineCount }) }
                )
                scope.MenuFlyoutItem(onClick = {}, text = { Text("Open") })
            }
            container.MenuFlyoutItem(
                items = {},
                modifier = Modifier.size(108.dp, 100.dp),
                text = { Text("New", onTextLayout = { standaloneLines = it.lineCount }) }
            )
        }
        recomposer.performFrame(1_000_000_000L)
        scene.measureAndLayout()
        scene.draw(Canvas(ImageBitmap(300, 300)))
        assertEquals(1, menuLines)
        assertEquals(1, standaloneLines)
    }

    @Test
    fun openMenuAcrylicTracksDrawOnlyBackgroundChanges() = checkLiveAcrylic(FlyoutMotion.Menu)

    @Test
    fun openFlyoutAcrylicTracksDrawOnlyBackgroundChanges() = checkLiveAcrylic(FlyoutMotion.Popup)

    private fun checkLiveAcrylic(motion: FlyoutMotion) = withScene { scene, recomposer ->
        val color = mutableStateOf(Color.Red)
        val provider = object : FlyoutPositionProvider(Density(1f), FlyoutPlacement.Bottom) {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize
            ): IntOffset {
                applyAnimation = true
                return IntOffset(70, 70)
            }
        }
        scene.setContent {
            FluentTheme(useAcrylicPopup = true) {
                Box(Modifier.size(300.dp).background(Color.White)) {
                    Box(Modifier.size(300.dp).graphicsLayer().drawBehind { drawRect(color.value) })
                    BasicFlyout(visible = true, onDismissRequest = {}, positionProvider = provider, motion = motion) {
                        Box(Modifier.size(160.dp))
                    }
                }
            }
        }
        val image = ImageBitmap(300, 300)
        val canvas = Canvas(image)
        var time = 1_000_000_000L
        fun frame() {
            recomposer.performFrame(time)
            time += 16_666_667L
            scene.measureAndLayout()
            scene.draw(canvas)
        }
        repeat(24) { frame() }
        val red = image.toPixelMap()[150, 150]
        // Invalidate only the source layer after the popup has finished opening.
        color.value = Color.Blue
        frame()
        val blue = image.toPixelMap()[150, 150]
        assertTrue(red != Color.Red && blue != Color.Blue)
        assertTrue(red.red > red.blue && blue.blue > blue.red, "$red -> $blue")
    }

    @Test
    fun comboBoxMeasuresEachOptionOnceAfterFindingTheWidestLabel() = withScene { scene, recomposer ->
        val calls = IntArray(10)
        val widths = IntArray(calls.size)
        scene.setContent {
            ComboBoxPopup(true, 80.dp, 100.dp, false, {}) {
                repeat(calls.size) { index ->
                    Item(selected = false) {
                        Box(Modifier.layout { measurable, constraints ->
                            calls[index]++
                            val child = measurable.measure(constraints)
                            widths[index] = constraints.maxWidth
                            layout(child.width, child.height) { child.place(0, 0) }
                        }.size(if (index == calls.lastIndex) 160.dp else 40.dp, 30.dp))
                    }
                }
            }
        }
        recomposer.performFrame(1_000_000_000L)
        scene.measureAndLayout()
        assertEquals(List(calls.size) { 2 }, calls.toList())
        assertEquals(List(widths.size) { 160 }, widths.toList())
    }

    @Test
    fun commandBarRevealsSecondaryItemsWithoutRemeasuringOrRemovingThemEarly() = withScene { scene, recomposer ->
        val expanded = mutableStateOf(false)
        var measures = 0
        var mounted = false
        scene.setContent {
            CommandBarFlyout(
                visible = true,
                onDismissRequest = {},
                expanded = expanded.value,
                onExpandedChanged = { expanded.value = it },
                positionProvider = rememberFlyoutPositionProvider(FlyoutPlacement.Bottom),
                secondary = {
                    DisposableEffect(Unit) {
                        mounted = true
                        onDispose { mounted = false }
                    }
                    MenuFlyoutItem(onClick = {}, text = {
                        Box(Modifier.layout { measurable, constraints ->
                            measures++
                            val child = measurable.measure(constraints)
                            layout(child.width, child.height) { child.place(0, 0) }
                        }.size(50.dp, 12.dp))
                    })
                }
            ) {
                items(2) { Box(Modifier.size(48.dp, 32.dp)) }
            }
        }
        val canvas = Canvas(ImageBitmap(300, 300))
        var time = 1_000_000_000L
        fun frame() {
            recomposer.performFrame(time)
            time += 16_666_667L
            scene.measureAndLayout()
            scene.draw(canvas)
        }
        repeat(26) { frame() }
        for (open in listOf(true, false)) {
            expanded.value = open
            repeat(3) { frame() }
            measures = 0
            repeat(5) {
                frame()
                assertTrue(mounted)
            }
            assertEquals(0, measures)
            repeat(10) { frame() }
            assertEquals(open, mounted)
        }
    }

    @Test
    fun menuAnimationKeepsMeasurementStable() = withScene { scene, recomposer ->
        var popupMeasures = 0
        var contentMeasures = 0
        val provider = FlyoutPositionProvider(Density(1f), FlyoutPlacement.Bottom, PaddingValues(0.dp), false)
        scene.setContent {
            BasicFlyout(
                visible = true,
                onDismissRequest = {},
                positionProvider = provider,
                motion = FlyoutMotion.Menu,
                useAcrylic = false,
                modifier = Modifier.layout { measurable, constraints ->
                    popupMeasures++
                    val child = measurable.measure(constraints)
                    layout(child.width, child.height) { child.place(0, 0) }
                }
            ) {
                MenuFlyoutColumn(Modifier.layout { measurable, constraints ->
                    contentMeasures++
                    val child = measurable.measure(constraints)
                    layout(child.width, child.height) { child.place(0, 0) }
                }) {
                    repeat(6) { index ->
                        MenuFlyoutItem(
                            onClick = {},
                            text = { Box(Modifier.size(60.dp, 12.dp)) },
                            trailing = { Box(Modifier.size((10 + index).dp, 12.dp)) }
                        )
                    }
                }
            }
        }
        val canvas = Canvas(ImageBitmap(300, 300))
        fun frame(ms: Int) {
            recomposer.performFrame(1_000_000_000L + ms * 1_000_000L)
            scene.measureAndLayout()
            scene.draw(canvas)
        }
        repeat(3) { frame(0) }
        popupMeasures = 0
        contentMeasures = 0
        repeat(16) { frame((it + 1) * 16) }
        assertEquals(0, popupMeasures)
        assertEquals(0, contentMeasures)
    }

    @Test
    fun menuOpensUpFromFirstFrame() = checkFrames(FlyoutMotion.Menu, 250, 50)

    @Test
    fun submenuOpensDownFromFirstFrame() = checkFrames(FlyoutMotion.Submenu, 20, 33)

    @Test
    fun popupSlidesFromAnchor() = checkFrames(FlyoutMotion.Popup, 250, 0)

    @Test
    fun dropdownTracksAnchorOnReopen() = checkFrames(FlyoutMotion.Menu, 250, 50, dropdown = true)

    @Test
    fun explicitSidePlacementsOpenFromTheAnchor() {
        for (placement in listOf(
            FlyoutPlacement.Start, FlyoutPlacement.StartAlignedTop, FlyoutPlacement.StartAlignedBottom,
            FlyoutPlacement.End, FlyoutPlacement.EndAlignedTop, FlyoutPlacement.EndAlignedBottom
        )) {
            checkFrames(FlyoutMotion.Menu, 140, 50, placement)
            checkFrames(FlyoutMotion.Popup, 140, 0, placement)
        }
    }

    @Test
    fun commandBarRecoversWhenResizedBelowItsPadding() = withScene { scene, recomposer ->
        val width = mutableStateOf(240)
        var placed = 0
        scene.setContent {
            LargeCommandBar(
                expanded = false,
                onExpandedChanged = {},
                modifier = Modifier.size(width.value.dp, 60.dp)
            ) {
                items(3) {
                    Box(Modifier.layout { measurable, constraints ->
                        val child = measurable.measure(constraints)
                        layout(child.width, child.height) {
                            placed++
                            child.place(0, 0)
                        }
                    }.size(40.dp))
                }
            }
        }
        val canvas = Canvas(ImageBitmap(300, 300))
        listOf(240, 16, 8, 0, 240).forEachIndexed { index, w ->
            width.value = w
            placed = 0
            recomposer.performFrame(1_000_000_000L + index * 16_000_000L)
            scene.measureAndLayout()
            scene.draw(canvas)
            if (w == 240) assertTrue(placed > 0)
        }
    }

    @Test
    fun moreButtonReopensAfterOutsideClick() = withScene { scene, recomposer ->
        var visibleItems = 0
        scene.setContent {
            CompositionLocalProvider(LocalAcrylicPopupEnabled provides false) {
                OverflowMenuBar(Modifier.offset(0.dp, 150.dp).size(110.dp, 48.dp)) {
                    items(3) {
                        if (isOverflow) {
                            DisposableEffect(Unit) {
                                visibleItems++
                                onDispose { visibleItems-- }
                            }
                        }
                        Box(Modifier.size(110.dp, 32.dp))
                    }
                }
            }
        }
        val canvas = Canvas(ImageBitmap(300, 300))
        var time = 1_000_000_000L
        fun settle() {
            repeat(8) {
                time += 60_000_000L
                recomposer.performFrame(time)
                scene.measureAndLayout()
                scene.draw(canvas)
            }
        }
        fun click(position: Offset) {
            scene.sendPointerEvent(PointerEventType.Move, position)
            scene.sendPointerEvent(PointerEventType.Press, position, button = PointerButton.Primary)
            scene.sendPointerEvent(PointerEventType.Release, position, button = PointerButton.Primary)
            settle()
        }
        settle()
        val more = Offset(20f, 174f)
        click(more)
        assertEquals(3, visibleItems, "open")
        click(Offset(270f, 260f))
        assertEquals(0, visibleItems, "dismiss")
        click(more)
        assertEquals(3, visibleItems, "reopen")
    }

    @Test
    fun overflowMenuFlipsAboveButtonAndKeepsEndAlignment() {
        val provider = FlyoutPositionProvider(
            Density(1f), FlyoutPlacement.BottomAlignedEnd, PaddingValues(0.dp), adaptivePlacement = true
        )
        for (direction in LayoutDirection.entries) {
            val x = if (direction == LayoutDirection.Ltr) 240 else 20
            fun position(y: Int) = provider.calculatePosition(
                IntRect(x, y, x + 40, y + 32), IntSize(300, 400), direction, IntSize(116, 198)
            )
            val left = if (direction == LayoutDirection.Ltr) 164 else 20
            assertEquals(IntOffset(left, 72), position(40))
            assertEquals(FlyoutPlacement.BottomAlignedEnd, provider.targetPlacement)
            assertEquals(IntOffset(left, 122), position(320))
            assertEquals(FlyoutPlacement.TopAlignedEnd, provider.targetPlacement)
        }
    }

    @Test
    fun commandBarFlipsWhenCollapsedOrExpandedNearWindowBottom() {
        val provider = FlyoutPositionProvider(
            Density(1f), FlyoutPlacement.BottomAlignedStart, adaptivePlacement = true
        )
        fun position(top: Int, height: Int, left: Int = 20) = provider.calculatePosition(
            IntRect(left, top, left + 100, top + 100), IntSize(400, 400), LayoutDirection.Ltr, IntSize(250, height)
        )
        assertEquals(IntOffset(20, 218), position(290, 64))
        assertEquals(IntOffset(20, 308), position(200, 64))
        assertEquals(IntOffset(20, 52), position(200, 140))
        assertEquals(IntOffset(20, 0), position(150, 170))
        assertEquals(IntOffset(140, 52), position(200, 140, 290))
        assertEquals(FlyoutPlacement.TopAlignedEnd, provider.targetPlacement)
    }

    @Test
    fun adaptiveTopFlipsOnlyWhenThereIsNotEnoughRoom() {
        val provider = FlyoutPositionProvider(Density(1f), FlyoutPlacement.Top, adaptivePlacement = true)
        for (y in listOf(250, 20)) {
            provider.calculatePosition(IntRect(100, y, 200, y + 20), IntSize(300, 300), LayoutDirection.Ltr, IntSize(100, 100))
            assertEquals(if (y == 250) FlyoutPlacement.Top else FlyoutPlacement.Bottom, provider.targetPlacement)
        }
    }

    @Test
    fun shadowFollowsSurfaceDuringFade() {
        checkFrames(FlyoutMotion.Popup, 250, 0, shadow = true)
        checkFrames(FlyoutMotion.Menu, 250, 50, shadow = true)
    }

    @Test
    fun submenuParentStaysHighlightedWithoutPointerUntilClosed() = withScene { scene, recomposer ->
        lateinit var setExpanded: (Boolean) -> Unit
        val menu = object : MenuFlyoutScope {
            @Composable
            override fun registerHoveredMenuItem(
                interaction: MutableInteractionSource,
                onDelayedHoveredChanged: (Boolean) -> Unit
            ) {
                setExpanded = onDelayedHoveredChanged
            }
        }
        var parentState: VisualState? = null
        scene.setContent {
            val colors = ListItemDefaults.defaultListItemColors()
            menu.MenuFlyoutItem(
                items = { Box(Modifier.size(50.dp)) },
                text = {},
                colors = VisualStateScheme {
                    parentState = it
                    colors.schemeFor(it)
                }
            )
        }
        fun frame(ms: Long) {
            recomposer.performFrame(1_000_000_000L + ms * 1_000_000L)
            scene.measureAndLayout()
            scene.draw(Canvas(ImageBitmap(300, 300)))
        }
        frame(0)
        assertEquals(VisualState.Default, parentState)
        setExpanded(true)
        frame(16)
        frame(300)
        assertEquals(VisualState.Hovered, parentState)
        setExpanded(false)
        frame(320)
        frame(500)
        assertEquals(VisualState.Default, parentState)
    }

    @Test
    fun submenuOverlapIsIncludedWhenChoosingSides() {
        for (scale in listOf(1, 2)) {
            val provider = SubMenuFlyoutPositionProvider(Density(scale.toFloat()), FlyoutPlacement.Auto, PaddingValues(0.dp))
            fun position(x: Int, y: Int, direction: LayoutDirection) = provider.calculatePosition(
                IntRect(x * scale, y * scale, (x + 100) * scale, (y + 32) * scale),
                IntSize(400 * scale, 300 * scale), direction, IntSize(120 * scale, 100 * scale)
            )
            // A 120 dp submenu needs 114 dp of free space with a 6 dp overlap.
            assertEquals(280 * scale, position(186, 40, LayoutDirection.Ltr).x)
            assertEquals(73 * scale, position(187, 40, LayoutDirection.Ltr).x)
            assertEquals(72 * scale, position(186, 40, LayoutDirection.Rtl).x)
            assertEquals(194 * scale, position(100, 40, LayoutDirection.Rtl).x)
            assertEquals(40 * scale, position(186, 40, LayoutDirection.Ltr).y)
            assertEquals(182 * scale, position(186, 250, LayoutDirection.Ltr).y)
        }
    }

    private fun checkFrames(
        motion: FlyoutMotion,
        y: Int,
        initialHeight: Int,
        side: FlyoutPlacement? = null,
        dropdown: Boolean = false,
        shadow: Boolean = false
    ) {
        withScene { scene, recomposer ->
            val visible = mutableStateOf(true)
            val anchorY = mutableStateOf(y)
            var mounts = 0
            // The headless scene reports a zero-sized platform window.
            val provider = if (dropdown) DropdownMenuPositionProvider(Density(1f), DpOffset.Zero)
            else object : FlyoutPositionProvider(
                Density(1f), side ?: FlyoutPlacement.Bottom, PaddingValues(0.dp), adaptivePlacement = side == null
            ) {
                override fun calculatePosition(
                    anchorBounds: IntRect,
                    windowSize: IntSize,
                    layoutDirection: LayoutDirection,
                    popupContentSize: IntSize
                ) = super.calculatePosition(anchorBounds, IntSize(300, 300), layoutDirection, popupContentSize)
            }
            scene.setContent {
                Box(Modifier.offset(100.dp, anchorY.value.dp).size(100.dp, 20.dp)) {
                    BasicFlyout(
                        visible = visible.value,
                        onDismissRequest = {},
                        motion = motion,
                        positionProvider = provider,
                        contentPadding = PaddingValues(0.dp),
                        useAcrylic = false,
                        elevation = if (shadow) 32.dp else 0.dp
                    ) {
                        DisposableEffect(Unit) {
                            mounts++
                            onDispose {}
                        }
                        Box(Modifier.size(100.dp).background(Color.Red))
                    }
                }
            }
            var shadowAlpha = 0f
            var alpha = 0f
            fun frame(ms: Long): List<Int> {
                recomposer.performFrame(1_000_000_000L + ms * 1_000_000L)
                scene.measureAndLayout()
                val image = ImageBitmap(300, 300)
                scene.draw(Canvas(image))
                val pixels = image.toPixelMap()
                shadowAlpha = pixels[96, 220].alpha
                if (side != null) return (0 until 300).filter { pixels[it, 150].alpha > 0.1f }
                alpha = pixels[150, if (anchorY.value == 250) 210 else 60].alpha
                return (0 until 300).filter { pixels[150, it].alpha > 0.1f }
            }

            // Attach the popup layer and draw its first frame without advancing the clock.
            frame(0)
            val gap = if (dropdown) 4 else 0
            val first = frame(0)
            if (shadow) {
                frame(125)
                val entering = shadowAlpha
                frame(400)
                val settled = shadowAlpha
                assertTrue(settled > 0f)
                assertEquals(if (motion == FlyoutMotion.Popup) settled / 2 else settled, entering, 0.008f)
                visible.value = false
                frame(410)
                frame(420)
                frame(460)
                assertEquals(settled / 2, shadowAlpha, 0.008f)
                frame(530)
                assertEquals(0f, shadowAlpha)
                return@withScene
            }
            assertEquals(initialHeight, first.size)
            if (side != null) {
                val left = side.name.startsWith("Start")
                val middle = frame(125)
                val last = frame(400)
                assertEquals(if (left) (0..99).toList() else (200..299).toList(), last, side.name)
                if (motion == FlyoutMotion.Menu) {
                    assertEquals(if (left) 99 else 200, if (left) first.last() else first.first())
                    assertTrue(middle.size in 51..99)
                } else {
                    assertTrue(if (left) middle.last() > 99 else middle.first() < 200)
                }
                return@withScene
            }
            val early = frame(30)
            val middle = frame(125)
            if (motion == FlyoutMotion.Popup) {
                assertTrue(early.isEmpty())
                assertEquals(0.506f, alpha, 0.01f)
                assertTrue(middle.last() in 253..254)
            } else {
                assertTrue(middle.size in (initialHeight + 1)..99)
                if (y == 250) assertEquals(249 - gap, first.last())
                else assertEquals(40 + gap, first.first())
            }
            val last = frame(400)
            assertEquals(100, last.size)
            assertEquals(1, mounts)
            visible.value = false
            frame(410)
            frame(420)
            frame(460)
            assertEquals(0.52f, alpha, 0.03f)
            assertTrue(frame(530).isEmpty())

            // Reuse the provider after the anchor changes sides.
            frame(550)
            anchorY.value = if (y == 250) 20 else 250
            visible.value = true
            frame(600)
            val reopened = frame(600)
            assertEquals(2, mounts)
            assertEquals(initialHeight, reopened.size)
            if (motion == FlyoutMotion.Popup) {
                assertTrue(frame(725).first() in 35..36)
            } else {
                if (y == 250) assertEquals(40 + gap, reopened.first())
                else assertEquals(249 - gap, reopened.last())
                frame(625)
                visible.value = false
                frame(630)
                val interrupted = frame(640)
                assertTrue(interrupted.size < 100)
                assertEquals(interrupted, frame(670))
                assertTrue(frame(750).isEmpty())
            }
        }
    }

    @Test
    fun comboBoxShadowFadesInAfterSplitAndDisappearsWithPopup() = withScene { scene, recomposer ->
        val visible = mutableStateOf(true)
        scene.setContent {
            CompositionLocalProvider(LocalAcrylicPopupEnabled provides false) {
                // Draw the field content separately so the popup cannot obscure its opacity.
                Box(Modifier.offset(180.dp, 40.dp).size(20.dp).comboBoxContentOpacity(visible.value).background(Color.Blue))
                Box(Modifier.offset(0.dp, 40.dp).size(100.dp, 20.dp)) {
                    ComboBoxPopup(visible.value, 100.dp, 100.dp, hasSelectedItem = true, onDismissRequest = {}) {
                        Item(selected = true) {
                            Box(Modifier.size(100.dp, 92.dp).background(Color.Red))
                        }
                    }
                }
            }
        }
        data class Frame(val height: Int, val shadow: Float, val opacity: Float, val field: Float, val edge: Float)
        fun frame(ms: Long): Frame {
            recomposer.performFrame(1_000_000_000L + ms * 1_000_000L)
            scene.measureAndLayout()
            val image = ImageBitmap(300, 300)
            scene.draw(Canvas(image))
            val pixels = image.toPixelMap()
            val height = (0 until 120).count { pixels[50, it].alpha > 0.2f }
            val firstRow = (0 until 120).firstOrNull { pixels[50, it].alpha > 0.2f }
            val edge = firstRow?.let { pixels[2, it].alpha } ?: 0f
            return Frame(height, pixels[103, 50].alpha, pixels[50, 50].alpha, pixels[190, 50].alpha, edge)
        }
        repeat(6) { frame(0) }
        val initial = frame(0)
        assertEquals(50, initial.height)
        assertEquals(1f, initial.edge)
        assertEquals(0.5f, frame(83).field, 0.01f)
        assertEquals(0f, initial.shadow)
        // The two translucent border rows can fall below the pixel threshold.
        val opening = frame(125)
        assertTrue(opening.height in 92..94)
        assertEquals(0f, opening.shadow)
        val opened = frame(250)
        assertTrue(opened.height in 98..100)
        assertEquals(0f, opened.shadow)
        val firstShadowFrame = frame(267)
        val fadingIn = frame(333)
        val settled = frame(750)
        assertTrue(firstShadowFrame.shadow <= 1f / 255f)
        assertTrue(firstShadowFrame.shadow < fadingIn.shadow)
        assertTrue(fadingIn.shadow > 0f && fadingIn.shadow < settled.shadow)
        assertEquals(1f, fadingIn.opacity)
        visible.value = false
        assertEquals(Frame(0, 0f, 0f, 1f, 0f), frame(800))
        visible.value = true
        repeat(6) { frame(820) }
        assertEquals(initial, frame(820))
        visible.value = false
        assertEquals(Frame(0, 0f, 0f, 1f, 0f), frame(850))
    }

    @Test
    fun tooltipFallsBackAndMirrorsLogicalSides() {
        fun position(anchor: IntRect, side: TooltipPlacement, direction: LayoutDirection = LayoutDirection.Ltr) =
            tooltipPosition(anchor, IntSize(300, 200), IntSize(80, 30), direction, side, 20)

        val anchor = IntRect(130, 80, 170, 120)
        assertEquals(IntOffset(110, 30), position(anchor, TooltipPlacement.Auto))
        assertEquals(IntOffset(220, 41), position(IntRect(290, 21, 290, 21), TooltipPlacement.Auto))
        assertEquals(IntOffset(30, 85), position(IntRect(130, 10, 170, 190), TooltipPlacement.Auto))
        assertEquals(IntOffset(110, 30), position(anchor, TooltipPlacement.Top))
        assertEquals(IntOffset(110, 140), position(anchor, TooltipPlacement.Bottom))
        assertEquals(IntOffset(30, 85), position(anchor, TooltipPlacement.Start))
        assertEquals(IntOffset(190, 85), position(anchor, TooltipPlacement.Start, LayoutDirection.Rtl))
        assertEquals(IntOffset(220, 41), position(IntRect(290, 21, 290, 21), TooltipPlacement.Top))
        assertEquals(IntOffset(0, 140), position(IntRect(5, 190, 5, 190), TooltipPlacement.Bottom))
        assertEquals(IntOffset(220, 85), position(IntRect(90, 10, 200, 190), TooltipPlacement.Auto))
        assertEquals(IntOffset(110, 41), position(IntRect(90, 10, 210, 21), TooltipPlacement.End))

        val crowded = IntRect(90, 10, 210, 190)
        assertEquals(IntOffset(110, 0), position(crowded, TooltipPlacement.Auto))
        assertEquals(IntOffset(110, 170), position(crowded, TooltipPlacement.Bottom))
        assertEquals(IntOffset(220, 85), position(crowded, TooltipPlacement.Start, LayoutDirection.Rtl))
        assertEquals(IntOffset(0, 85), position(crowded, TooltipPlacement.End, LayoutDirection.Rtl))
    }

    @Test
    fun tooltipWithoutStateFollowsMovingAnchor() {
        val provider = TooltipPopupPositionProvider(null, Density(1.5f), TooltipPlacement.Auto, 2.dp)
        fun position(anchor: IntRect) = provider.calculatePosition(
            anchor, IntSize(300, 200), LayoutDirection.Ltr, IntSize(80, 30)
        )
        assertEquals(IntOffset(110, 29), position(IntRect(130, 80, 170, 120)))
        assertEquals(IntOffset(140, 71), position(IntRect(160, 10, 200, 50)))
    }

    @Test
    fun tooltipFadesAtPointerUntilDismissalCompletes() = withScene { scene, recomposer ->
        val state = TooltipState(initialIsVisible = true).apply {
            pointerPosition = Offset(20f, 10f)
            pointerType = PointerType.Mouse
        }
        val provider = TooltipPopupPositionProvider(state, Density(1f), TooltipPlacement.Auto, 0.dp)
        fun position() = provider.calculatePosition(
            IntRect(100, 150, 200, 190), IntSize(300, 300), LayoutDirection.Ltr, IntSize(48, 30)
        )
        assertEquals(IntOffset(96, 110), position())
        scene.setContent {
            CompositionLocalProvider(LocalAcrylicPopupEnabled provides false) {
                Box(Modifier.offset(100.dp, 150.dp)) {
                    TooltipBox(state = state, positionProvider = provider, tooltip = {
                        Box(Modifier.size(30.dp, 16.dp).background(Color.Red))
                    }) { Box(Modifier.size(100.dp, 40.dp)) }
                }
            }
        }
        fun alpha(ms: Long): Float {
            recomposer.performFrame(1_000_000_000L + ms * 1_000_000L)
            scene.measureAndLayout()
            val image = ImageBitmap(300, 300)
            scene.draw(Canvas(image))
            // BasicTooltipBox clips to the headless platform window (zero size),
            // so its layer is drawn at (0, 0). Verify placement separately above.
            return image.toPixelMap()[24, 15].alpha
        }
        repeat(6) { alpha(0) }
        assertEquals(IntOffset(96, 110), position())
        assertEquals(0.5f, alpha(84), 0.02f)
        assertEquals(1f, alpha(170))
        state.pointerPosition = null
        state.pointerType = null
        state.dismiss()
        assertEquals(IntOffset(96, 110), position())
        repeat(3) { alpha(200) }
        assertEquals(0.5f, alpha(284), 0.02f)
        assertEquals(0f, alpha(370))
    }
}

@OptIn(InternalComposeUiApi::class)
internal fun withScene(
    context: CoroutineContext = EmptyCoroutineContext,
    block: (ComposeScene, FrameRecomposer) -> Unit
) {
    EventQueue.invokeAndWait {
        registerSkikoComposeImplementation()
        val recomposer = FrameRecomposer(object : CoroutineDispatcher() {
            override fun isDispatchNeeded(context: CoroutineContext) = !EventQueue.isDispatchThread()
            override fun dispatch(context: CoroutineContext, block: Runnable) = EventQueue.invokeLater(block)
        } + context)
        val scene = CanvasLayersComposeScene(recomposer, size = IntSize(300, 300))
        try {
            block(scene, recomposer)
        } finally {
            scene.close()
            recomposer.close()
        }
    }
}
