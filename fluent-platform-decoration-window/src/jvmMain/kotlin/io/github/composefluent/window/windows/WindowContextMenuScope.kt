package io.github.composefluent.window

import androidx.compose.ui.graphics.painter.Painter
import io.github.composefluent.window.windows.WindowCommand
import io.github.composefluent.window.windows.WindowMenuRequest

/** Builds the Windows caption menu in declaration order each time it opens. */
@ExperimentalWindowApi
class WindowContextMenuScope internal constructor(private val request: WindowMenuRequest) {
    private val entries = mutableListOf<WindowMenuItem>()
    private var pendingSeparator = false

    internal fun build(content: (WindowContextMenuScope.() -> Unit)?): List<WindowMenuItem> {
        if (content == null) {
            restore()
            move()
            resize()
            minimize()
            maximize()
            separator()
            close()
        } else content()
        return entries.toList()
    }

    fun restore() = standard(WindowCommand.Restore)
    fun move() = standard(WindowCommand.Move)
    fun resize() = standard(WindowCommand.Size)
    fun minimize() = standard(WindowCommand.Minimize)
    fun maximize() = standard(WindowCommand.Maximize)
    fun close() = standard(WindowCommand.Close)

    /** Adjacent and leading or trailing separators are ignored. */
    fun separator() {
        pendingSeparator = entries.isNotEmpty()
    }

    /**
     * [shortcut] is display text. The application owns the keyboard binding.
     * Set [checked] for a toggle, and update the checked value in [onClick].
     * [icon] is drawn at 16 dp. [mnemonic] is active only while the menu is open.
     */
    fun item(
        text: String,
        icon: Painter? = null,
        shortcut: String? = null,
        checked: Boolean? = null,
        enabled: Boolean = true,
        mnemonic: Char? = null,
        onClick: () -> Unit
    ) {
        entries += WindowMenuItem(entries.size, text, pendingSeparator, enabled, mnemonic, shortcut,
            icon = icon, checked = checked, onClick = onClick)
        pendingSeparator = false
    }

    private fun standard(command: WindowCommand) {
        val label = request.labels[command.ordinal]
        val title = label.substringBefore('\t')
        entries += WindowMenuItem(
            index = entries.size,
            text = title.replace("&", ""),
            separatorBefore = pendingSeparator,
            enabled = request.enabledMask and (1 shl command.ordinal) != 0,
            mnemonic = title.substringAfter('&', "").firstOrNull(),
            shortcut = label.substringAfter('\t', if (command == WindowCommand.Close) "Alt+F4" else "").ifEmpty { null },
            command = command
        )
        pendingSeparator = false
    }
}

internal class WindowMenuItem(
    // The declaration order is fixed for the lifetime of an open menu.
    val index: Int,
    val text: String,
    val separatorBefore: Boolean,
    val enabled: Boolean,
    val mnemonic: Char?,
    val shortcut: String?,
    val command: WindowCommand? = null,
    val icon: Painter? = null,
    val checked: Boolean? = null,
    val onClick: (() -> Unit)? = null
)
