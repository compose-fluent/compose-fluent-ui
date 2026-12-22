package io.github.composefluent.shades

import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import io.github.composefluent.ExperimentalFluentApi
import io.github.composefluent.Shades
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.SystemColor
import java.util.concurrent.TimeUnit

private val osName = System.getProperty("os.name")
private val isWindows = osName.startsWith("Windows")

@OptIn(ExperimentalFluentApi::class)
@Composable
internal actual fun systemShades(revision: Int): Shades {
    if (isWindows) return remember(revision) { desktopShades() }

    // Desktop settings commands may block. Keep them off the UI thread.
    val fallback = remember { Shades(Color(SystemColor.textHighlight.rgb)) }
    // Restart only the read so the previous palette stays visible until it completes.
    return produceState(initialValue = fallback, key1 = revision) {
        value = withContext(Dispatchers.IO) { desktopShades() }
    }.value
}

@OptIn(ExperimentalFluentApi::class)
private fun desktopShades(): Shades {
    if (isWindows) {
        WindowsShades.read()?.let { return it }
    }
    return Shades(desktopAccent() ?: Color(SystemColor.textHighlight.rgb))
}

// Explorer stores Light3..Light1, Base, Dark1..Dark3 as RGBX, followed by an unrelated entry.
internal fun decodeWindowsShades(bytes: ByteArray): Shades? {
    if (bytes.size < 28) return null
    fun channel(i: Int) = bytes[i].toInt() and 255
    fun color(i: Int) = Color(channel(i), channel(i + 1), channel(i + 2))
    return Shades(color(12), color(8), color(4), color(0), color(16), color(20), color(24))
}

private fun desktopAccent(): Color? {
    if (osName == "Linux") {
        val result = readSetting(
            "gdbus", "call", "--session", "--dest", "org.freedesktop.portal.Desktop",
            "--object-path", "/org/freedesktop/portal/desktop", "--method",
            "org.freedesktop.portal.Settings.ReadOne", "org.freedesktop.appearance", "accent-color"
        ) ?: return null
        val rgb = result.substringAfter("<(").substringBefore(")>").split(",").mapNotNull { it.trim().toFloatOrNull() }
        if (rgb.size == 3 && rgb.all { it in 0f..1f }) return Color(rgb[0], rgb[1], rgb[2])
    }
    if (osName.startsWith("Mac")) {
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
