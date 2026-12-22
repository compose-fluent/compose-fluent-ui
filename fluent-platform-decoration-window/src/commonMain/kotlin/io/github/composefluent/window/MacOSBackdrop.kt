package io.github.composefluent.window

/**
 * AppKit window materials. The values match NSVisualEffectMaterial, not enum ordinals.
 * AppKit controls the resulting appearance and may substitute a blending mode.
 */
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
