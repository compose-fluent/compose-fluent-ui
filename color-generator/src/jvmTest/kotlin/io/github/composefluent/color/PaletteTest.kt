package io.github.composefluent.color

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.google.gson.JsonParser
import io.github.composefluent.Shades
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PaletteTest {
    @Test fun nativeChangesRefreshVariantsEvenWhenTheBaseStaysTheSame() = runBlocking {
        withTimeout(5_000) {
            val changes = MutableSharedFlow<Unit>()
            val updates = Channel<Shades>(Channel.UNLIMITED)
            val original = Shades.default()
            var current = original
            val observer = launch {
                observeSystemPalette(changes, { current }) { updates.trySend(it) }
            }
            assertEquals(original, updates.receive())
            assertEquals(original, updates.receive())

            // The first notification precedes the registry write.
            changes.emit(Unit)
            assertEquals(original, updates.receive())
            current = original.copy(light2 = Color.Magenta)
            assertEquals(current, updates.receive())

            current = original.copy(dark1 = Color.Red)
            changes.emit(Unit)
            assertEquals(current, updates.receive())
            observer.cancelAndJoin()
        }
    }

    @Test fun presets() = verify("colors.json", 48)
    @Test fun custom() = verify("win11-350.json", 350)
    @Test fun darkMode() = verify("win11-dark.jsonl", 394)
    @Test fun hslHoldout() = verify("win11-hsl-holdout.jsonl", 36)

    private fun verify(file: String, count: Int) {
        val raw = checkNotNull(javaClass.getResourceAsStream("/$file")).bufferedReader().use { it.readText() }
        val rows = if (file.endsWith(".jsonl")) {
            raw.lines().filter { it.isNotBlank() }.map { JsonParser.parseString(it) }
        } else {
            JsonParser.parseString(raw).asJsonArray.toList()
        }
        assertEquals(count, rows.size)
        rows.forEach { element ->
            val row = element.asJsonObject
            val input = row[if (file == "colors.json") "accent" else "input"].asString
            val palette = generatePalette(Color(input.takeLast(6).toInt(16) or 0xff000000.toInt()))
            fun checkShade(key: String, color: Color) {
                assertEquals(row[key].asString.takeLast(6).uppercase(), "%06X".format(color.toArgb() and 0xffffff),
                    "$file $input $key")
            }
            with(palette) {
                checkShade("accent", base)
                checkShade("light1", light1)
                checkShade("light2", light2)
                checkShade("light3", light3)
                checkShade("dark1", dark1)
                checkShade("dark2", dark2)
                checkShade("dark3", dark3)
            }
        }
    }

    @Test fun windowsPaletteUsesAllSevenNativeEntries() {
        assertNull(decodeWindowsPalette(ByteArray(27)))
        val palette = checkNotNull(decodeWindowsPalette(ByteArray(32) { it.toByte() }))
        assertEquals(listOf(0x0c0d0e, 0x08090a, 0x040506, 0x000102, 0x101112, 0x141516, 0x18191a),
            with(palette) { listOf(base, light1, light2, light3, dark1, dark2, dark3) }.map { it.toArgb() and 0xffffff })
    }
}
