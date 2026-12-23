import java.security.MessageDigest

// The Maven publication is built on macOS. Use the same Windows cross-compiler
// there and on developer machines, without requiring a Windows SDK.
val zigVersion = "0.14.1"
val host = when {
    System.getProperty("os.name").startsWith("Windows") -> "windows"
    System.getProperty("os.name").startsWith("Mac") -> "macos"
    else -> "linux"
}
val cpu = when (val arch = System.getProperty("os.arch")) {
    "amd64", "x86_64" -> "x86_64"
    "arm64", "aarch64" -> "aarch64"
    else -> arch
}
val zigHost = "$cpu-$host"
val zigChecksums = mapOf(
    "x86_64-windows" to "554f5378228923ffd558eac35e21af020c73789d87afeabf4bfd16f2e6feed2c",
    "aarch64-windows" to "b5aac0ccc40dd91e8311b1f257717d8e3903b5fefb8f659de6d65a840ad1d0e7",
    "x86_64-macos" to "b0f8bdfb9035783db58dd6c19d7dea89892acc3814421853e5752fe4573e5f43",
    "aarch64-macos" to "39f3dc5e79c22088ce878edc821dedb4ca5a1cd9f5ef915e9b3cc3053e8faefa",
    "x86_64-linux" to "24aeeec8af16c381934a6cd7d95c807a8cb2cf7df9fa40d359aa884195c4716c",
    "aarch64-linux" to "f7a654acc967864f7a050ddacfaa778c7504a0eca8d2b678839c21eea47c992b"
)
repositories.exclusiveContent {
    forRepository {
        repositories.ivy("https://ziglang.org/download") {
            patternLayout { artifact("[revision]/zig-[module]-[revision].[ext]") }
            metadataSources { artifact() }
        }
    }
    filter { includeGroup("org.ziglang") }
}
val zigArchive = configurations.create("zigArchive") { isCanBeConsumed = false }
val archiveType = if (host == "windows") "zip" else "tar.xz"
dependencies.add(zigArchive.name, "org.ziglang:$zigHost:$zigVersion@$archiveType")
val zigHome = layout.buildDirectory.dir("toolchain/zig-$zigVersion")
val zigCompiler = zigHome.map { it.file(if (host == "windows") "zig.exe" else "zig") }

tasks.register<Exec>("installZig") {
    val archive = zigArchive.incoming.files
    val checksum = zigChecksums.getValue(zigHost)
    val destination = zigHome.get().asFile
    inputs.files(archive)
    inputs.property("sha256", checksum)
    // Snapshot the compiler and SDK entry points instead of the entire toolchain.
    outputs.files(zigCompiler, destination.resolve("lib/libc/include/any-windows-any/windows.h"))
    doFirst {
        val file = archive.singleFile
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(65536)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        check(digest.digest().joinToString("") { "%02x".format(it) } == checksum) {
            "Unexpected SHA-256 for ${file.name}"
        }
        commandLine("tar", "-xf", file, "-C", destination, "--strip-components", "1")
    }
}
