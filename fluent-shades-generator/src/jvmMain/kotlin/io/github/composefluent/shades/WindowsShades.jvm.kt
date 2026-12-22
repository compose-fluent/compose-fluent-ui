package io.github.composefluent.shades

import io.github.composefluent.Shades
import io.github.composefluent.platform.NativeLibraryLoader

internal object WindowsShades {
    private val loaded = NativeLibraryLoader.load("shades", javaClass)

    private external fun readAccent(): ByteArray?

    fun read(): Shades? = if (loaded) readAccent()?.let(::decodeWindowsShades) else null
}
