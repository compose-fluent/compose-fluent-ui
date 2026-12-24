package io.github.composefluent.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.composefluent.layout.overflow.OverflowActionScope
import io.github.composefluent.layout.overflow.OverflowRow
import io.github.composefluent.layout.overflow.OverflowRowScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class OverflowContentTest {
    @Test
    fun replacingOnlyTheActionUpdatesTheExistingSlot() = withScene { scene, recomposer ->
        val alternate = mutableStateOf(false)
        var displayed = 0
        val first: @Composable OverflowActionScope.() -> Unit = {
            displayed = 1
            Box(Modifier.size(20.dp))
        }
        val second: @Composable OverflowActionScope.() -> Unit = {
            displayed = 2
            Box(Modifier.size(20.dp))
        }
        val content: OverflowRowScope.() -> Unit = {
            items(8) { Box(Modifier.size(24.dp)) }
        }
        scene.setContent {
            OverflowRow(
                Modifier.width(100.dp),
                overflowAction = if (alternate.value) second else first,
                content = content
            )
        }
        repeat(3) { index ->
            alternate.value = index == 1
            recomposer.performFrame((index + 1) * 16_000_000L)
            scene.measureAndLayout()
            assertEquals(if (index == 1) 2 else 1, displayed)
        }
    }

    @Test
    fun openCommandBarTracksReplacedAndRemovedPrimaryCommands() = withScene { scene, recomposer ->
        val expanded = mutableStateOf(true)
        val data = mutableStateOf("initial" to 80)
        val mounted = mutableSetOf<String>()
        var hasPrimary: Boolean? = null
        scene.setContent {
            val base = LocalWindowInfo.current
            val window = object : WindowInfo by base { override val containerSize = IntSize(300, 300) }
            CompositionLocalProvider(LocalWindowInfo provides window) {
                val (name, count) = data.value
                CommandBar(
                    expanded = expanded.value,
                    onExpandedChanged = { expanded.value = it },
                    modifier = Modifier.width(160.dp),
                    secondary = {
                        hasPrimary = it
                        Box(Modifier.size(48.dp, 20.dp))
                    }
                ) {
                    items(count, key = { index -> index }) { index ->
                        if (isOverflow) {
                            val id = "$name-$index"
                            DisposableEffect(id) {
                                mounted.add(id)
                                onDispose { mounted.remove(id) }
                            }
                        }
                        Box(Modifier.size(48.dp, 20.dp))
                    }
                }
            }
        }
        var time = 0L
        fun settle() = repeat(24) {
            recomposer.performFrame(++time * 16_000_000L)
            scene.measureAndLayout()
        }
        fun verify(name: String, count: Int) {
            data.value = name to count
            settle()
            assertTrue(mounted.isNotEmpty() && mounted.size < 20, "$name: $mounted")
            assertTrue(mounted.all { it.startsWith("$name-") }, "$name: $mounted")
        }
        verify("initial", 80)
        verify("replaced", 80)
        verify("short", 6)
        assertEquals(true, hasPrimary)
        data.value = "empty" to 0
        settle()
        assertTrue(mounted.isEmpty())
        assertEquals(false, hasPrimary)

        expanded.value = false
        settle()
        val more = Offset(136f, 20f)
        scene.sendPointerEvent(PointerEventType.Press, more, button = PointerButton.Primary)
        scene.sendPointerEvent(PointerEventType.Release, more, button = PointerButton.Primary)
        settle()
        assertTrue(expanded.value)
        verify("restored", 100)
    }
}
