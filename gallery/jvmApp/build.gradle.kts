import io.github.composefluent.plugin.build.BuildConfig
import io.github.composefluent.plugin.build.applyJvmTarget
import io.github.composefluent.plugin.build.applyDistributions
import io.github.composefluent.plugin.build.getTarget
import io.github.composefluent.plugin.build.mac.configureMacOSPackageTask
import org.gradle.nativeplatform.MachineArchitecture
import org.gradle.nativeplatform.OperatingSystemFamily
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.compose.desktop.application.tasks.AbstractJPackageTask
import org.jetbrains.compose.desktop.application.tasks.AbstractJLinkTask
import java.util.zip.ZipFile

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}
kotlin {
    compilerOptions { applyJvmTarget() }
}

// Match native runtime variants to the JVM that runs the desktop app.
configurations.named("runtimeClasspath") {
    val os = when {
        getTarget().startsWith("windows") -> OperatingSystemFamily.WINDOWS
        getTarget().startsWith("macos") -> OperatingSystemFamily.MACOS
        else -> OperatingSystemFamily.LINUX
    }
    val arch = when (val cpu = System.getProperty("os.arch")) {
        "amd64", "x86_64" -> MachineArchitecture.X86_64
        "arm64", "aarch64" -> MachineArchitecture.ARM64
        else -> cpu
    }
    attributes {
        attribute(OperatingSystemFamily.OPERATING_SYSTEM_ATTRIBUTE, objects.named(os))
        attribute(MachineArchitecture.ARCHITECTURE_ATTRIBUTE, objects.named(arch))
    }
}

dependencies {
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.components.resources)
    implementation(project(":gallery:sharedApp"))
}

compose.desktop {
    application {
        mainClass = "${BuildConfig.packageName}.gallery.MainKt"
        buildTypes.release.proguard {
            configurationFiles.from(
                project.file("proguard-rules.jvm.pro"),
                rootProject.file("fluent-platform-decoration-window/src/jvmMain/resources/META-INF/proguard/fluent-window.pro"),
                project.file("../sharedApp/proguard-rules.common.pro")
            )
        }
        nativeDistributions {
            applyDistributions()
            macOS {
                iconFile.set(project.file("../icons/icon.icns"))
                jvmArgs(
                    "-Dapple.awt.application.appearance=system"
                )
            }
            windows {
                iconFile.set(project.file("../icons/icon.ico"))
                upgradeUuid = "a23572e1-c6fd-4b76-98ec-1e45953eb941"
                shortcut = true
                menu = true
                perUserInstall = true
            }
            linux {
                iconFile.set(project.file("../icons/icon.png"))
            }
        }
    }
}

if (getTarget().startsWith("windows")) {
    // Both app images and installers consume the jlink runtime. Never modify the build JDK.
    val shadesRuntime = configurations.runtimeClasspath.get().incoming.artifactView {
        componentFilter { it is ProjectComponentIdentifier && it.projectPath == ":fluent-shades-generator-runtime" }
    }.files
    tasks.withType<AbstractJLinkTask>().configureEach {
        inputs.files(shadesRuntime).withPropertyName("shadesRuntime")
        val runtime = destinationDir
        doLast {
            ZipFile(shadesRuntime.singleFile).use { jar ->
                val dll = jar.entries().asSequence().single { it.name.endsWith("/fluent-shades.dll") }
                val dest = runtime.file("bin/fluent-shades.dll").get().asFile
                jar.getInputStream(dll).use { input -> dest.outputStream().use { input.copyTo(it) } }
            }
        }
    }
}

if (getTarget().startsWith("macos")) {
    tasks.withType<AbstractJPackageTask>().configureEach {
        if (targetFormat == TargetFormat.AppImage) {
            configureMacOSPackageTask(
                packageName = packageName,
                iconFile = iconFile,
                destinationDir = destinationDir,
                assetsCarFile = project.file("../icons/Assets.car"),
            )
        }
    }
}
