import java.util.Base64
import io.github.composefluent.plugin.build.BuildConfig
import io.github.composefluent.plugin.build.applyTargets
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.maven.publish)
}

group = BuildConfig.group
version = BuildConfig.libraryVersion

// Material styles are synchronous, including on web. Embed the small PNG once for all targets.
val generateNoiseAsset = tasks.register("generateNoiseAsset") {
    val png = layout.projectDirectory.file("src/commonMain/assets/NoiseAsset_256.png")
    val output = layout.buildDirectory.dir("generated/noise/commonMain")
    inputs.file(png)
    outputs.dir(output)
    doLast {
        val encoded = Base64.getEncoder().encodeToString(png.asFile.readBytes())
        val file = output.get().file("NoiseAsset.kt").asFile
        file.parentFile.mkdirs()
        file.writeText(
            "package io.github.composefluent.background\n\n" +
                "internal const val noisePngBase64 = \"$encoded\"\n"
        )
    }
}

kotlin {
    applyTargets()
    sourceSets.commonMain.get().kotlin.srcDir(generateNoiseAsset)
    sourceSets {
        commonMain.dependencies {
            api(libs.compose.foundation)
            api(project(":fluent-icons-core"))
            implementation(libs.compose.ui.util)
            implementation(libs.kotlinx.datetime)
            implementation(libs.haze)
            api(libs.haze.blur)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

dependencies {
    val processor = (project(":source-generated-processor"))
    add("kspCommonMainMetadata", processor)
}

// workaround for KSP only in Common Main.
// https://github.com/google/ksp/issues/567
tasks.withType<KotlinCompilationTask<*>>().configureEach {
    if (name != "kspCommonMainKotlinMetadata") {
        dependsOn("kspCommonMainKotlinMetadata")
    }
}

ksp {
    arg("fluent.projects.root.path", rootDir.absolutePath)
    arg("fluent.projects.current.path", projectDir.absolutePath)
    arg("fluent.projects.current.name", project.name)
}
