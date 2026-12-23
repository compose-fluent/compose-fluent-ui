import io.github.composefluent.plugin.build.BuildConfig
import org.gradle.nativeplatform.MachineArchitecture
import org.gradle.nativeplatform.OperatingSystemFamily
import java.security.MessageDigest
import java.util.HexFormat

plugins {
    `java-library`
    alias(libs.plugins.maven.publish)
}

group = BuildConfig.group
version = BuildConfig.libraryVersion

java {
    withSourcesJar()
}

val installZig = rootProject.tasks.named("installZig")
val zigCompiler = installZig.map { task -> task.outputs.files.single { it.name == "zig" || it.name == "zig.exe" } }
val jniHeader = javaToolchains.compilerFor(java.toolchain).map { it.metadata.installationPath.file("include/jni.h") }
val windowsLibraries = mapOf("X64" to "x86_64", "Arm64" to "aarch64").mapValues { (target, arch) ->
    tasks.register<Exec>("compileWindowsShades$target") {
        dependsOn(installZig)
        val source = layout.projectDirectory.dir("src/main/c")
        val zig = zigCompiler
        val dll = layout.buildDirectory.file("generated/windowsShades/windows-$arch/fluent-shades.dll")
        val checksum = layout.buildDirectory.file("generated/windowsShades/windows-$arch/fluent-shades.dll.sha256")
        inputs.dir(source)
        inputs.file(jniHeader)
        inputs.file(zigCompiler)
        outputs.files(dll, checksum)
        val header = jniHeader
        doFirst {
            commandLine(zig.get(), "cc", "-target", "$arch-windows-gnu", "-Os", "-s", "-shared",
                "-I${header.get().asFile.parent}", "-I$source", source.file("shades.c"),
                "-ladvapi32", "-o", dll.get().asFile)
        }
        doLast {
            val hash = MessageDigest.getInstance("SHA-256").digest(dll.get().asFile.readBytes())
            checksum.get().asFile.writeText(HexFormat.of().formatHex(hash))
        }
    }
}

fun Jar.bundleDll(target: String) {
    from(windowsLibraries.getValue(target)) {
        val arch = if (target == "X64") "x86_64" else "aarch64"
        into("io/github/composefluent/shades/windows-$arch")
    }
}

// Maven and JVM consumers without platform attributes use the universal JAR.
tasks.jar {
    windowsLibraries.keys.forEach { bundleDll(it) }
}
tasks.named<Jar>("sourcesJar") {
    from("src/main/c")
}

val javaComponent = components["java"] as AdhocComponentWithVariants
fun registerRuntime(os: String, target: String? = null, machine: String? = null) {
    val suffix = os.replaceFirstChar { it.uppercase() } + target.orEmpty()
    val runtimeJar = target?.let {
        tasks.register<Jar>("windows${target}Jar") {
            archiveClassifier.set("windows-${target.lowercase()}")
            bundleDll(target)
        }.also { jar -> tasks.assemble { dependsOn(jar) } }
    }
    val variant = configurations.create("${suffix}RuntimeElements") {
        isCanBeResolved = false
        isCanBeConsumed = true
        attributes {
            attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
            attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category.LIBRARY))
            attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, objects.named(LibraryElements.JAR))
            attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.EXTERNAL))
            attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, BuildConfig.Jvm.targetVersion)
            attribute(OperatingSystemFamily.OPERATING_SYSTEM_ATTRIBUTE, objects.named(os))
            if (machine != null) attribute(MachineArchitecture.ARCHITECTURE_ATTRIBUTE, objects.named(machine))
        }
        // Linux and macOS use JVM code only and require no native artifact.
        if (runtimeJar != null) outgoing.artifact(runtimeJar)
    }
    javaComponent.addVariantsFromConfiguration(variant) { mapToMavenScope("runtime") }
}

registerRuntime(OperatingSystemFamily.WINDOWS, "X64", MachineArchitecture.X86_64)
registerRuntime(OperatingSystemFamily.WINDOWS, "Arm64", MachineArchitecture.ARM64)
registerRuntime(OperatingSystemFamily.LINUX)
registerRuntime(OperatingSystemFamily.MACOS)
