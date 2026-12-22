package io.github.composefluent.platform

import java.io.IOException
import java.io.InputStream
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.WRITE

/** Loads fluent-<module> from an explicit directory, a packaged JVM, or the module's resources. */
object NativeLibraryLoader {
    fun load(module: String, owner: Class<*>): Boolean {
        require(module.matches(Regex("[a-z0-9-]+")))
        return try {
            val library = System.mapLibraryName("fluent-$module")
            val supplied = System.getProperty("composefluent.$module.library.path")
            val bundled = Path.of(System.getProperty("java.home"), "bin", library)
            val file = when {
                supplied != null -> Path.of(supplied, library)
                Files.isRegularFile(bundled) -> bundled
                else -> {
                    val platform = platform(System.getProperty("os.name"), System.getProperty("os.arch"))
                        ?: return false
                    val resource = "/io/github/composefluent/$module/$platform/$library"
                    val home = System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home")
                    cachedLibrary(Path.of(home, ".compose-fluent", module), resource, owner::getResourceAsStream)
                        ?: return false
                }
            }
            System.load(file.toAbsolutePath().toString())
            true
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        } catch (_: UnsatisfiedLinkError) {
            false
        }
    }

    internal fun platform(os: String, cpu: String): String? {
        val family = when {
            os.startsWith("Windows") -> "windows"
            os.startsWith("Mac") -> "macos"
            else -> return null
        }
        val arch = when (cpu) {
            "amd64", "x86_64" -> "x86_64"
            "arm64", "aarch64" -> "aarch64"
            else -> return null
        }
        return "$family-$arch"
    }

    // File locks coordinate processes. Synchronize threads in the same JVM as well.
    @Synchronized
    internal fun cachedLibrary(root: Path, resource: String, open: (String) -> InputStream?): Path? {
        val hash = open("$resource.sha256")?.use { String(it.readNBytes(65), Charsets.US_ASCII) }
            ?: return null
        if (hash.length != 64 || hash.any { it !in '0'..'9' && it !in 'a'..'f' }) return null
        val directory = root.resolve(hash)
        val target = directory.resolve(resource.substringAfterLast('/'))
        if (Files.isRegularFile(target)) return target

        Files.createDirectories(directory)
        FileChannel.open(directory.resolve("extract.lock"), CREATE, WRITE).use { channel ->
            channel.lock().use {
                if (Files.isRegularFile(target)) return target
                val temp = directory.resolve("${target.fileName}.tmp")
                Files.deleteIfExists(temp)
                try {
                    val input = open(resource) ?: return null
                    input.use { Files.copy(it, temp) }
                    return Files.move(temp, target, ATOMIC_MOVE)
                } finally {
                    Files.deleteIfExists(temp)
                }
            }
        }
    }
}
