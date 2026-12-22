package io.github.composefluent.shades

import io.github.composefluent.Shades
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.WRITE

internal object WindowsShades {
    private const val library = "fluent-shades.dll"

    private val loaded = try {
        loadLibrary()
    } catch (_: IOException) {
        false
    } catch (_: SecurityException) {
        false
    } catch (_: UnsatisfiedLinkError) {
        false
    }

    private fun loadLibrary(): Boolean {
        val supplied = System.getProperty("composefluent.shades.library.path")
        val bundled = Path.of(System.getProperty("java.home"), "bin", library)
        val dll = when {
            supplied != null -> Path.of(supplied, library)
            Files.isRegularFile(bundled) -> bundled
            else -> cachedLibrary() ?: return false
        }
        System.load(dll.toAbsolutePath().toString())
        return true
    }

    private fun cachedLibrary(): Path? {
        val arch = when (System.getProperty("os.arch")) {
            "amd64", "x86_64" -> "x86_64"
            "arm64", "aarch64" -> "aarch64"
            else -> return null
        }
        val resource = "/io/github/composefluent/shades/windows-$arch/$library"
        val hash = javaClass.getResourceAsStream("$resource.sha256")?.use {
            String(it.readNBytes(65), Charsets.US_ASCII)
        } ?: return null
        if (hash.length != 64 || hash.any { it !in '0'..'9' && it !in 'a'..'f' }) return null
        val local = System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home")
        val directory = Path.of(local, ".compose-fluent", "shades", hash)
        val dll = directory.resolve(library)
        if (Files.isRegularFile(dll)) return dll

        // Only the first process extracts the DLL. Other processes see a complete file.
        Files.createDirectories(directory)
        FileChannel.open(directory.resolve("extract.lock"), CREATE, WRITE).use { channel ->
            channel.lock().use {
                if (Files.isRegularFile(dll)) return dll
                val temp = directory.resolve("$library.tmp")
                Files.deleteIfExists(temp)
                try {
                    val input = javaClass.getResourceAsStream(resource) ?: return null
                    input.use { Files.copy(it, temp) }
                    return Files.move(temp, dll, ATOMIC_MOVE)
                } finally {
                    Files.deleteIfExists(temp)
                }
            }
        }
    }

    private external fun readAccent(): ByteArray?

    fun read(): Shades? = if (loaded) readAccent()?.let(::decodeWindowsShades) else null
}
