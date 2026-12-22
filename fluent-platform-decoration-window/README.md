# Fluent Platform Decoration Window

A Compose Foundation title bar for Compose Desktop on Windows and macOS, with a
macOS arm64 Kotlin/Native target. No Fluent theme or icon dependency is needed.

Windows places caption buttons at the end of the Compose layout, with Close
at the outer edge. In RTL the controls move left and Alt+Space opens the
menu from the right. On macOS the reserved space follows AppKit's native
traffic lights, even if the content uses a different layout direction.
Use `captionBarInset.only(WindowInsetsSides.Start)` and
`captionBarInset.only(WindowInsetsSides.End)` for tab headers and footers.

Windows caption buttons use localized USER32 labels for accessibility and
tooltips, with English fallbacks. Exit fullscreen has English and Chinese
labels. A non-activating popup displays Compose content over DWM Acrylic
where supported, with an opaque fallback. Timing follows the Windows hover
and accessibility settings. An open tooltip slides and resizes between
buttons over 250 ms when Windows animations are enabled. With Snap Layouts
enabled, hovering maximize or restore directly leaves the flyout to Windows.
An existing tooltip fades away if the pointer stops on either button.

Right-click a draggable caption region or press Alt+Space to open the
window menu. Compose draws the menu in an owned popup with native acrylic.
It opens above the anchor when there is insufficient space below it on
the current monitor. JNI reads the localized system menu labels,
mnemonics, and enabled commands. Arrow keys, Home, End, Enter, and Escape
work while the menu is open. Close calls `onCloseRequest`. Windows handles
the other standard commands. High contrast, fullscreen, and extended system
menus retain native menu handling.

Omit `windowContextMenu` to keep the six standard commands. Supply a builder
to choose their order, mix in app actions, or replace the menu entirely.
The builder runs each time the menu opens. The app owns toggle state and
keyboard shortcuts. `shortcut` displays a hint, while `mnemonic` handles a
single key when the menu is open. Custom items also accept a 16 dp `Painter`
via `icon` and an `enabled` flag.

```kotlin
val pinned = remember { mutableStateOf(false) }
Window(onCloseRequest = ::exitApplication, state = state, alwaysOnTop = pinned.value) {
    WindowFrame(
        onCloseRequest = ::exitApplication,
        state = state,
        windowContextMenu = {
            restore()
            move()
            resize()
            minimize()
            maximize()
            separator()
            item("Always on top", checked = pinned.value, mnemonic = 'T') {
                pinned.value = !pinned.value
            }
            separator()
            close()
        }
    ) { bar, controls -> /* App content */ }
}
```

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
For a composited Windows fullscreen window, toggle an app-owned boolean passed
to `isFullScreen` and reset it in `onExitFullScreenClick`. Leave `state.placement`
unchanged. The frame fills the current monitor and restores the saved Windows
placement on exit. The Gallery main window and TabView Window use this approach
for F11. AWT exclusive fullscreen can bypass desktop composition.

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

For Windows system backdrops, start the JVM with `-Dcompose.interop.blending=true`
and `-Dsun.java2d.d3d=false`. The latter selects GDI for Java2D across the JVM
so Swing repaints preserve the DWM material. Skiko still uses Direct3D for
Compose. Keep the AWT window decorated and opaque.
Pass `windowsBackdrop = WindowsBackdrop.Mica` and your theme's `darkMode` to
`WindowFrame`. Other options are `MicaAlt`, `Acrylic` and `None` (default).
Leave the Compose root clear where the material should show through. Paint
an opaque fallback when `LocalWindowsBackdrop.current == WindowsBackdrop.None`,
including with missing startup flags, unsupported Windows versions or non-Direct3D Skiko renderers.
Windows controls the material's appearance and may substitute a solid color.

The JVM target uses [fluent-platform-native-loader](../fluent-platform-native-loader/README.md).
Set `-Dcomposefluent.window.library.path` to a directory containing `fluent-window.dll`
or `libfluent-window.dylib` to override the packaged library. Gallery bundles the
Windows DLL in its runtime alongside `fluent-shades.dll`.

macOS keeps its native traffic lights. The JVM target uses AWT full-window
content and Skiko's JNI header layout where supported, plus JNI for system
color notifications. On macOS 26 and later with a non-JetBrains JDK, AppKit
keeps the default button placement. Kotlin/Native uses AppKit directly.

Build with `./gradlew :fluent-platform-decoration-window:jvmJar`. The shared
Zig toolchain builds Windows and macOS libraries for x86-64 and ARM64.
`:fluent-platform-decoration-window:jvmTest` exercises window attachment on
a Windows desktop and the notification bridge on macOS.

## Acknowledgments

Thanks to HO-COOH and the [WinUIEssentials](https://github.com/HO-COOH/WinUIEssentials)
contributors for inspiring the customizable Windows title bar context menu.
