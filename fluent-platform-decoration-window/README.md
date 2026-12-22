# Fluent Platform Decoration Window

A Compose Foundation title bar for Compose Desktop on Windows and macOS, with a
macOS arm64 Kotlin/Native target. No Fluent theme or icon dependency is needed.

```kotlin
import io.github.composefluent.window.WindowFrame

val state = rememberWindowState()
Window(onCloseRequest = ::exitApplication, state = state) {
    WindowFrame(
        onCloseRequest = ::exitApplication,
        state = state,
        title = "Example",
        foreground = Color.Black
    ) { bar, controls ->
        Box(Modifier.fillMaxSize().windowInsetsPadding(bar)) {
            // App content
        }
    }
}
```

Use a normal decorated window. Apply the first inset to put content below the
caption, or use the second inset's horizontal sides to lay out tabs alongside
the window buttons. Both are zero while the title bar is hidden or on unsupported desktops.
Set the foreground to match the app theme. The title bar background comes
from the underlying content.

Use the optional `leading` slot for navigation, branding or other app controls.
The app owns the back action, enabled state, animation and icon.

## Windows fullscreen

`isFullScreen` defaults to `state.placement == WindowPlacement.Fullscreen`.
Both fullscreen insets animate with the bar. Moving the pointer to the top physical
pixel slides the transparent caption over the page. Leaving the bar hides it.
The middle button invokes `onExitFullScreenClick` instead of maximizing.
By default it returns to `WindowPlacement.Floating`. Supply a callback to
restore the previous placement or update an app-owned fullscreen state.
The Gallery main window and TabView Window each bind F11 to toggle fullscreen.

## Windows caption hit testing

By default, regions with Compose pointer input receive events and empty areas
drag the window. A Material 3 surface can have pointer input even when its
background should drag. Mark the surface and its interactive children explicitly.

```kotlin
import io.github.composefluent.window.CaptionHitTest
import io.github.composefluent.window.captionHitTest

// Inside WindowFrame content, at the top of the window
Surface(Modifier.fillMaxWidth().height(48.dp).captionHitTest(CaptionHitTest.Drag)) {
    Row {
        IconButton(onClick = onBack, modifier = Modifier.captionHitTest(CaptionHitTest.Client)) {
            // App navigation icon
        }
    }
}
```

The resize borders and window buttons (including Snap) always take precedence.
Within the caption the highest `priority` wins. Ties prefer `Client`, then
`Drag`, then `Auto`. Use `Modifier.captionHitTest(CaptionHitTest.Auto, priority = 1)`
to restore automatic detection inside a draggable parent. Regions follow the
layout and are removed when the component leaves composition.

For unmarked points, pass a window-relative pixel rule to `WindowFrame`, e.g.
`captionHitTest = { if (it.x < 120f) CaptionHitTest.Client else CaptionHitTest.Drag }`.
This runs synchronously on the Windows message thread. Avoid blocking or
reading live layout objects. Only `Auto` queries Compose pointer input.
macOS uses AppKit for title bar interaction.

## Platform details

Windows retains system resize borders and uses JNI for non-client hit testing.
Compose draws the caption buttons using Segoe Fluent Icons,
then Segoe MDL2 Assets, with Canvas paths as a fallback when both are absent. Hit testing
uses internal Compose scene APIs, so check dragging and interactive tabs when
upgrading Compose. The JVM jar includes shrinker rules in
`META-INF/proguard/fluent-window.pro`.

macOS keeps its native traffic lights. The JVM target uses AWT full-window
content and Skiko's JNI header layout where supported, plus JNI for system
color notifications. On macOS 26 and later with a non-JetBrains JDK, AppKit
keeps the default button placement. Kotlin/Native uses AppKit directly.

Build with `./gradlew :fluent-platform-decoration-window:jvmJar`. The shared
Zig toolchain builds Windows and macOS libraries for x86-64 and ARM64.
`:fluent-platform-decoration-window:jvmTest` exercises window attachment on
a Windows desktop and the notification bridge on macOS.
