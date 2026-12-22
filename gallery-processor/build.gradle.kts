import io.github.composefluent.plugin.build.BuildConfig
import io.github.composefluent.plugin.build.applyJvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

group = BuildConfig.group
version = BuildConfig.libraryVersion

kotlin {
    jvm { compilerOptions { applyJvmTarget() } }
    sourceSets {
        jvmMain.dependencies {
            implementation(libs.squareup.kotlinpoet)
            implementation("com.google.devtools.ksp:symbol-processing-api:${libs.versions.ksp.get()}")
            implementation("com.google.devtools.ksp:symbol-processing-aa-embeddable:${libs.versions.ksp.get()}")
            implementation(kotlin("compiler"))
        }
    }
}