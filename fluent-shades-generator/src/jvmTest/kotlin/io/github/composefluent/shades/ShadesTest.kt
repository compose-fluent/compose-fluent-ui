package io.github.composefluent.shades

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.google.gson.JsonParser
import io.github.composefluent.ExperimentalFluentApi
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalFluentApi::class)
class ShadesTest {
    @Test fun factoryIgnoresAlphaAndUsesDefaultBlueForUnspecified() {
        assertEquals(Shades(Color(0xFF477D83)), Shades(Color(0x00477D83)))
        assertEquals(Shades(Color(0xFF0078D4)), Shades(Color.Unspecified))
    }

    @Test fun refreshOnlyFollowsHostNotifications() = runBlocking {
        assertEquals(listOf(0), emptyFlow<Unit>().shadeRevisions().toList())
        assertEquals(listOf(0, 1, 2), flowOf(Unit, Unit).shadeRevisions().toList())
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
            val shades = Shades(Color(input.takeLast(6).toInt(16) or 0xff000000.toInt()))
            fun checkShade(key: String, color: Color) {
                assertEquals(row[key].asString.takeLast(6).uppercase(), "%06X".format(color.toArgb() and 0xffffff),
                    "$file $input $key")
            }
            with(shades) {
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

    @Test fun windowsShadesUseAllSevenNativeEntries() {
        assertNull(decodeWindowsShades(ByteArray(27)))
        val shades = checkNotNull(decodeWindowsShades(ByteArray(32) { it.toByte() }))
        assertEquals(listOf(0x0c0d0e, 0x08090a, 0x040506, 0x000102, 0x101112, 0x141516, 0x18191a),
            with(shades) { listOf(base, light1, light2, light3, dark1, dark2, dark3) }.map { it.toArgb() and 0xffffff })
    }
}
