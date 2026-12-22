package io.github.composefluent.window.macos

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.test.Test
import kotlin.test.assertEquals

class MacTitleBarTest {
    @Test
    fun macTrafficLightInsetsFollowAppKitEvenWhenContentDirectionDiffers() {
        val density = Density(1.5f)
        for (direction in LayoutDirection.entries) {
            for (right in listOf(false, true)) {
                val buttons = macButtonInsets(false, right)
                assertEquals(if (right) 0 else 120, buttons.getLeft(density, direction))
                assertEquals(if (right) 120 else 0, buttons.getRight(density, direction))
                val hidden = macButtonInsets(true, right)
                assertEquals(0, hidden.getLeft(density, direction))
                assertEquals(0, hidden.getRight(density, direction))
            }
        }
    }
}
