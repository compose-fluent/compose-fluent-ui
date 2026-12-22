# Fluent Platform Native Loader

JVM library shared by the window decoration and shades modules. It has no
Compose or Fluent UI dependency. Each module calls `NativeLibraryLoader.load`
once from its JNI object and provides its own fallback when loading fails.

For module `window` or `shades`, the loader resolves the platform-specific
name of `fluent-<module>` in this order.

1. An explicit directory set by `-Dcomposefluent.<module>.library.path`.
   A configured directory takes precedence even if its library fails to load.
2. The application's `java.home/bin`. Gallery's Windows jlink task copies
   both DLLs here for the runtime architecture.
3. A resource under `/io/github/composefluent/<module>/<os>-<arch>/`.
   The build supplies a sibling `.sha256` file containing 64 lowercase hex
   characters. The loader uses it as a version key and trusts an existing
   cached library, so a cache hit skips reading the binary from the JAR.

The cache lives under `.compose-fluent/<module>/<sha256>` in `LOCALAPPDATA`
or, when unset, `user.home`. Concurrent launches use a file lock and an atomic
move so other processes only see a complete library. The window module ships
Windows and macOS binaries for x86-64 and ARM64. Shades ships Windows binaries
for the same architectures.
