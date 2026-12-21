# Fluent color generator

Add `implementation(project(":fluent-color-generator"))` to the common source set.
Both composables return `io.github.composefluent.Shades` in the same order for
light and dark themes. The theme selects the appropriate variant.

```kotlin
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import io.github.composefluent.Colors
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.FluentTheme
import io.github.composefluent.color.rememberColorPalette
import io.github.composefluent.color.rememberSystemColorPalette

@OptIn(ExperimentalFluentApi::class)
@Composable
fun AppTheme(darkMode: Boolean, content: @Composable () -> Unit) {
    val shades = rememberSystemColorPalette()
    // For a custom accent, use rememberColorPalette(Color(0xFF477D83)).
    FluentTheme(colors = remember(shades, darkMode) { Colors(shades, darkMode) }) {
        content()
    }
}
```

Windows 10 and 11 use the seven RGBX entries in Explorer's AccentPalette.
Other targets use the platform accent or tint as input to the Windows 11 approximation.
The host controls when to refresh. Pass a stable `Flow<Unit>` to
`rememberSystemColorPalette(changes)` and emit when the system palette changes.
Gallery emits on ImmersiveColorSet and DWM colorization changes.
Use `rememberSystemColorPalette()` without a notification source. The library never polls.
On Linux the XDG desktop portal is queried via gdbus. JVM desktops without
an available accent fall back to the AWT selection color. Browsers can
limit access to system colors and may supply their own highlight color.

Pass the original color to the generator. Alpha is ignored, and the returned
base may differ from the input because Windows corrects custom accents.
Color.Unspecified selects the default blue preset.

## Regression samples

Run `./gradlew :fluent-color-generator:jvmTest`. The fixtures contain Windows 11
build 26340 measurements. Each row checks the base and all six variants.

| Fixture | Inputs |
| --- | ---: |
| colors.json | 48 presets |
| win11-350.json | 350 custom and boundary samples |
| win11-dark.jsonl | 394 dark mode samples |
| win11-hsl-holdout.jsonl | 36 additional HSL samples |
