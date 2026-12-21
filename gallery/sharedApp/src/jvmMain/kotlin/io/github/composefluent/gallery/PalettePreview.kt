package io.github.composefluent.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.rememberWindowState
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.color.rememberColorPalette
import io.github.composefluent.component.Text

@OptIn(ExperimentalFluentApi::class)
@Composable
fun PalettePreview(onClose: () -> Unit) {
    Window(
        onCloseRequest = onClose,
        title = "Palette · #477D83",
        state = rememberWindowState(width = 280.dp, height = 420.dp)
    ) {
        val shades = rememberColorPalette(Color(0xFF477D83))
        val entries = with(shades) {
            listOf(
                "Light 3" to light3, "Light 2" to light2, "Light 1" to light1,
                "Base" to base,
                "Dark 1" to dark1, "Dark 2" to dark2, "Dark 3" to dark3
            )
        }
        Column(Modifier.fillMaxSize().background(Color.White).padding(16.dp)) {
            entries.forEach { (name, shade) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(72.dp, 48.dp).background(shade))
                    Text("$name  #${shade.toArgb().toHexString().takeLast(6).uppercase()}",
                        modifier = Modifier.padding(start = 12.dp), color = Color.Black)
                }
            }
        }
    }
}
