import io.github.composefluent.plugin.build.BuildConfig
import io.github.composefluent.plugin.build.applyJvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.maven.publish)
}

group = BuildConfig.group
version = BuildConfig.libraryVersion

kotlin {
    jvm { compilerOptions { applyJvmTarget() } }
    macosArm64()
    sourceSets {
        commonMain.dependencies {
            api(libs.compose.foundation)
        }
        jvmTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

val zig = rootProject.tasks.named("installZig").map { task ->
    task.outputs.files.single { it.name == "zig" || it.name == "zig.exe" }
}
val header = javaToolchains.compilerFor {
    languageVersion.set(JavaLanguageVersion.current())
}.map { it.metadata.installationPath.file("include/jni.h") }

for (arch in listOf("x86_64", "aarch64")) {
    for (os in listOf("windows", "macos")) {
        val windows = os == "windows"
        val target = if (windows) "$arch-windows-gnu" else "$arch-macos"
        val name = if (windows) "fluent-window.dll" else "libfluent-window.dylib"
        val compile = tasks.register<Exec>("compileWindow-$os-$arch") {
            val source = layout.projectDirectory.dir("src/jvmMain/c")
            val output = layout.buildDirectory.file("native/$os-$arch/$name")
            val jni = header
            val compiler = zig
            inputs.files(compiler, jni)
            inputs.dir(source)
            outputs.file(output)
            doFirst {
                commandLine(compiler.get(), "cc", "-target", target, "-Os", "-shared",
                    "-I${jni.get().asFile.parent}", "-I$source", source.file("$os.c"))
                if (windows) args("-s", "-luser32", "-lgdi32", "-ldwmapi", "-ladvapi32")
                else args("-Wl,-undefined,dynamic_lookup")
                args("-o", output.get().asFile)
            }
        }
        tasks.named<Copy>("jvmProcessResources") {
            from(compile) { into("io/github/composefluent/window/$os-$arch") }
        }
    }
}
tasks.named<org.gradle.jvm.tasks.Jar>("jvmSourcesJar") { from("src/jvmMain/c") }
