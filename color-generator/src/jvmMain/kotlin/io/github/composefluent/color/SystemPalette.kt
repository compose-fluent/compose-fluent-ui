package io.github.composefluent.color

import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.sun.jna.Platform
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinReg
import io.github.composefluent.Shades
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext
import java.awt.SystemColor
import java.util.concurrent.TimeUnit

@Composable
internal actual fun systemPalette(): Shades = produceState(initialValue = remember { initialPalette() }) {
    while (true) {
        value = withContext(Dispatchers.IO) { desktopPalette() }
        delay(if (Platform.isWindows()) 1000L else 5000L)
    }
}.value

private fun initialPalette(): Shades =
    if (Platform.isWindows()) desktopPalette() else generatePalette(Color(SystemColor.textHighlight.rgb))

/** Use native window notifications instead of polling when the host provides them. */
@Composable
fun rememberSystemColorPalette(changes: Flow<Unit>): Shades =
    produceState(initialValue = remember { initialPalette() }, key1 = changes) {
        observeSystemPalette(changes, { withContext(Dispatchers.IO) { desktopPalette() } }) {
            value = it
        }
    }.value

internal suspend fun observeSystemPalette(
    changes: Flow<Unit>,
    read: suspend () -> Shades,
    publish: (Shades) -> Unit
) {
    changes.onStart { emit(Unit) }.collectLatest {
        publish(read())
        // Explorer can finish writing AccentPalette after broadcasting the change.
        delay(250)
        publish(read())
    }
}

private fun desktopPalette(): Shades {
    if (Platform.isWindows()) {
        val bytes = runCatching {
            Advapi32Util.registryGetBinaryValue(
                WinReg.HKEY_CURRENT_USER,
                "Software\\Microsoft\\Windows\\CurrentVersion\\Explorer\\Accent",
                "AccentPalette"
            )
        }.getOrNull()
        bytes?.let { decodeWindowsPalette(it) }?.let { return it }
    }
    return generatePalette(desktopAccent() ?: Color(SystemColor.textHighlight.rgb))
}

// Explorer stores Light3..Light1, Base, Dark1..Dark3 as RGBX, followed by an unrelated entry.
internal fun decodeWindowsPalette(bytes: ByteArray): Shades? {
    if (bytes.size < 28) return null
    fun channel(i: Int) = bytes[i].toInt() and 255
    fun color(i: Int) = Color(channel(i), channel(i + 1), channel(i + 2))
    return Shades(color(12), color(8), color(4), color(0), color(16), color(20), color(24))
}

private fun desktopAccent(): Color? {
    if (Platform.isLinux()) {
        val result = readSetting(
            "gdbus", "call", "--session", "--dest", "org.freedesktop.portal.Desktop",
            "--object-path", "/org/freedesktop/portal/desktop", "--method",
            "org.freedesktop.portal.Settings.ReadOne", "org.freedesktop.appearance", "accent-color"
        ) ?: return null
        val rgb = result.substringAfter("<(").substringBefore(")>").split(",").mapNotNull { it.trim().toFloatOrNull() }
        if (rgb.size == 3 && rgb.all { it in 0f..1f }) return Color(rgb[0], rgb[1], rgb[2])
    }
    if (Platform.isMac()) {
        return when (readSetting("defaults", "read", "-g", "AppleAccentColor")) {
            "-1" -> Color(0xff8e8e93)
            "0" -> Color(0xffff3b30)
            "1" -> Color(0xffff9500)
            "2" -> Color(0xffffcc00)
            "3" -> Color(0xff34c759)
            "4" -> Color(0xff007aff)
            "5" -> Color(0xffaf52de)
            "6" -> Color(0xffff2d55)
            else -> Color(0xff007aff)
        }
    }
    return null
}

private fun readSetting(vararg command: String): String? = try {
    val process = ProcessBuilder(*command).redirectError(ProcessBuilder.Redirect.DISCARD).start()
    if (!process.waitFor(2, TimeUnit.SECONDS)) process.destroyForcibly()
    process.inputStream.bufferedReader().use { it.readText().trim() }
} catch (_: java.io.IOException) {
    null
}
