package io.github.composefluent.platform

import java.nio.file.Files
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NativeLibraryLoaderTest {
    private val root = Files.createTempDirectory("fluent-test")
    private val resource = "/windows-x86_64/fluent-window.dll"
    private val hash = "ab".repeat(32)

    @AfterTest
    fun cleanUp() {
        root.toFile().deleteRecursively()
    }

    @Test
    fun mapsJvmArchitecturesToBundledResources() {
        assertEquals("windows-x86_64", NativeLibraryLoader.platform("Windows 11", "amd64"))
        assertEquals("windows-aarch64", NativeLibraryLoader.platform("Windows 10", "aarch64"))
        assertEquals("macos-aarch64", NativeLibraryLoader.platform("Mac OS X", "arm64"))
        assertEquals("macos-x86_64", NativeLibraryLoader.platform("Mac OS X", "x86_64"))
        assertNull(NativeLibraryLoader.platform("Linux", "amd64"))
        assertNull(NativeLibraryLoader.platform("Windows 10", "x86"))
    }

    @Test
    fun concurrentLoadsExtractOnceAndCacheHitsOnlyReadTheChecksum() {
        val reads = AtomicInteger()
        val task = Callable {
            NativeLibraryLoader.cachedLibrary(root, resource) { path ->
                when (path) {
                    "$resource.sha256" -> hash.byteInputStream()
                    resource -> "library".byteInputStream().also { reads.incrementAndGet() }
                    else -> error(path)
                }
            }
        }
        val expected = root.resolve(hash).resolve("fluent-window.dll")
        val pool = Executors.newFixedThreadPool(4)
        try {
            pool.invokeAll(List(8) { task }).forEach { assertEquals(expected, it.get()) }
        } finally {
            pool.shutdownNow()
        }
        assertEquals("library", Files.readString(expected))
        assertEquals(expected, task.call())
        assertEquals(1, reads.get())
    }

    @Test
    fun invalidMetadataNeverOpensBinary() {
        for (value in listOf(null, "..", "z".repeat(64), hash + "0")) {
            assertNull(NativeLibraryLoader.cachedLibrary(root, resource) {
                assertEquals("$resource.sha256", it)
                value?.byteInputStream()
            })
        }
    }
}
