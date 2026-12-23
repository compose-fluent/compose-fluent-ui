package io.github.composefluent.window

/**
 * AppKit materials for the window background on macOS JVM and Kotlin/Native.
 *
 * Pass a value to the `macBackdrop` parameter of `WindowFrame`. [Sidebar] matches the
 * Gallery window. [None] disables the effect and is the default for `WindowFrame`.
 * Changing the selected material during recomposition updates the existing window.
 *
 * Choose a material by its intended role. AppKit determines the final appearance
 * and may substitute a blending mode. The enum ordinals are unrelated to the
 * native `NSVisualEffectMaterial` values.
 */
@ExperimentalWindowApi
enum class MacOSBackdrop(internal val nativeValue: Int) {
    None(-1),
    Titlebar(3),
    Selection(4),
    Menu(5),
    Popover(6),
    Sidebar(7),
    HeaderView(10),
    Sheet(11),
    WindowBackground(12),
    HudWindow(13),
    FullScreenUI(15),
    ToolTip(17),
    ContentBackground(18),
    UnderWindowBackground(21),
    UnderPageBackground(22)
}
