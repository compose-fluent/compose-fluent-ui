package io.github.composefluent.gallery.screen.basicinput

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import io.github.composefluent.component.ProgressRing
import io.github.composefluent.component.Switcher
import io.github.composefluent.component.Text
import io.github.composefluent.gallery.annotation.Component
import io.github.composefluent.gallery.annotation.Sample
import io.github.composefluent.gallery.component.ComponentPagePath
import io.github.composefluent.gallery.component.GalleryPage
import io.github.composefluent.source.generated.FluentSourceFile

@Component(index = 13, description = "A switch that can be toggled between 2 states.")
@Composable
fun ToggleSwitchScreen() {
    GalleryPage(
        title = "ToggleSwitch",
        description = "Use ToggleSwitch controls to present users with exactly two mutually exclusive options (like on/off), where choosing an option results in an immediate commit. A toggle switch should have a single label.",
        componentPath = FluentSourceFile.Switcher,
        galleryPath = ComponentPagePath.ToggleSwitchScreen
    ) {
        Section(
            title = "A simple ToggleSwitch.",
            sourceCode = sourceCodeOfToggleSwitchSample,
            content = { ToggleSwitchSample() }
        )
        Section(
            title = "A ToggleSwitch with custom header and content.",
            sourceCode = sourceCodeOfToggleSwitchContentSample,
            content = { ToggleSwitchContentSample() }
        )
    }
}

@Sample
@Composable
private fun ToggleSwitchSample() {
    var checked by remember { mutableStateOf(false) }
    Switcher(
        checked = checked,
        onCheckStateChange = { checked = it },
        onContent = { Text("On") },
        offContent = { Text("Off") }
    )
}

@Sample
@Composable
private fun ToggleSwitchContentSample() {
    var checked by remember { mutableStateOf(true) }
    Row(horizontalArrangement = Arrangement.spacedBy(50.dp), verticalAlignment = Alignment.CenterVertically) {
        Switcher(
            checked = checked,
            onCheckStateChange = { checked = it },
            header = { Text("Toggle work") },
            onContent = { Text("Working") },
            offContent = { Text("Do work") }
        )
        if (checked) ProgressRing()
    }
}
