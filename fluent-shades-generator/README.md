# Fluent shades generator

Add the generator to your common or JVM dependencies.

```kotlin
implementation("io.github.compose-fluent:fluent-shades-generator:$version")
```

Within this repository, use `implementation(project(":fluent-shades-generator"))`.
All entry points return `io.github.composefluent.Shades` in the same order for
light and dark themes. The theme selects the appropriate variant.

Outside a composition, use the `@Stable` factory to generate shades directly.

```kotlin
import androidx.compose.ui.graphics.Color
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.shades.Shades

@OptIn(ExperimentalFluentApi::class)
val brandShades = Shades(Color(0xFF477D83))
```

In a composable, use `rememberShades(color)` to reuse the result across recompositions.

```kotlin
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import io.github.composefluent.Colors
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.FluentTheme
import io.github.composefluent.shades.rememberShades
import io.github.composefluent.shades.rememberSystemShades

@OptIn(ExperimentalFluentApi::class)
@Composable
fun AppTheme(darkMode: Boolean, content: @Composable () -> Unit) {
    val shades = rememberSystemShades()
    // For a custom accent, use rememberShades(Color(0xFF477D83)).
    FluentTheme(colors = remember(shades, darkMode) { Colors(shades, darkMode) }) {
        content()
    }
}
```

Windows 10 and 11 use the seven RGBX entries in Explorer's AccentPalette.
Other targets use the platform accent or tint as input to the Windows 11 approximation.
The host controls when to refresh. Pass a stable `Flow<Unit>` to
`rememberSystemShades(changes)` and emit when the system shades change.
Gallery emits on ImmersiveColorSet and DWM colorization changes.
Use `rememberSystemShades()` without a notification source. The library never polls.
On Linux the XDG desktop portal is queried via gdbus. JVM desktops without
an available accent fall back to the AWT selection color. Browsers can
limit access to system colors and may supply their own highlight color.

Pass the original color to the generator. Alpha is ignored, and the returned
base may differ from the input because Windows corrects custom accents.
Color.Unspecified selects the default blue preset.

## Windows JVM runtime

The JVM artifact brings in `fluent-shades-generator-runtime` transitively.
No separate runtime dependency, architecture setting or DLL copy task is required.
By default, JVM consumers get a universal runtime JAR containing both Windows DLLs.
On Windows, the loader extracts and loads only the DLL for the running JVM.

To reduce the package size, [Gallery's desktop build](../gallery/jvmApp/build.gradle.kts)
sets `OperatingSystemFamily` and `MachineArchitecture` on its runtime classpath.
Gradle then selects a Windows x64 or ARM64 JAR, or no DLL on Linux and macOS.
This selection happens during dependency resolution, before packaging.

The [shared JVM loader](../fluent-platform-native-loader/README.md)
checks the directory specified by `-Dcomposefluent.shades.library.path`
first. Without an override, it looks for `fluent-shades.dll` in `java.home/bin`.

To speed up Windows startup, [Gallery's desktop build](../gallery/jvmApp/build.gradle.kts)
copies both `fluent-shades.dll` and `fluent-window.dll` for the target architecture into the app's own `java.home/bin`
in `:gallery:jvmApp:createRuntimeImage`. Both `createDistributable` and
`createReleaseDistributable` run this task automatically. Other Compose Desktop
apps can use the same `AbstractJLinkTask` configuration to skip JAR extraction
and cache lookup on startup. Running `:gallery:jvmApp:run` uses the development
JDK and does not benefit from the packaged runtime.

If the runtime has no DLL, the loader reads the build-time SHA-256 from the JAR
and uses `%LOCALAPPDATA%\.compose-fluent\shades\<sha256>` as a per-user cache.
On a miss, a file lock and an atomic move protect concurrent launches. On a hit,
the loader trusts the cached file and skips reading the DLL from the JAR.

If native loading is unavailable or the registry value is missing, the JVM
uses the AWT selection color. Applications using a shrinker should preserve
the JNI names as in [Gallery's ProGuard rules](../gallery/jvmApp/proguard-rules.jvm.pro).

To build both DLLs and the runtime JARs, run
`./gradlew :fluent-shades-generator-runtime:assemble`. Gradle verifies the
Zig 0.14.1 archive for the build host and uses its C cross-compiler with JDK 17
headers. This needs `tar` on the build host. Applications do not need Zig,
a Windows SDK or JNA for the generator.

## Regression samples

Run `./gradlew :fluent-shades-generator:jvmTest`. The fixtures contain Windows 11
build 26340 measurements. Each row checks the base and all six variants.

| Fixture | Inputs |
| --- | ---: |
| colors.json | 48 presets |
| win11-350.json | 350 custom and boundary samples |
| win11-dark.jsonl | 394 dark mode samples |
| win11-hsl-holdout.jsonl | 36 additional HSL samples |
