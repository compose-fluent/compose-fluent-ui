package io.github.composefluent.shades

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.HexFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class WindowsShadesTest {
    @Test
    fun bundlesWindowsLibrariesForBothArchitectures() {
        for ((arch, machine) in mapOf("x86_64" to 0x8664, "aarch64" to 0xaa64)) {
            val resource = "windows-$arch/fluent-shades.dll"
            val bytes = assertNotNull(javaClass.getResourceAsStream(resource), resource).use { it.readBytes() }
            val hash = assertNotNull(javaClass.getResource("$resource.sha256")).readText()
            assertEquals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)), hash)
            val image = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val pe = image.getInt(0x3c)
            assertEquals(0x4550, image.getInt(pe), resource)
            assertEquals(machine, image.getShort(pe + 4).toInt() and 0xffff, resource)
        }
    }

    @Test
    fun nativeShadesMatchWindowsRegistry() {
        if (!System.getProperty("os.name").startsWith("Windows")) return
        if (System.getProperty("os.arch") !in setOf("amd64", "x86_64", "arm64", "aarch64")) return

        // A fresh Windows profile may not have an accent configured yet.
        val query = ProcessBuilder(
            "reg.exe", "query", "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Explorer\\Accent",
            "/v", "AccentPalette"
        ).redirectErrorStream(true).start()
        val output = query.inputStream.bufferedReader().use { it.readText() }
        if (query.waitFor() != 0) return
        val hex = output.substringAfter("REG_BINARY").trim()
        val bytes = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        assertEquals(assertNotNull(decodeWindowsShades(bytes)), WindowsShades.read())
    }
}
