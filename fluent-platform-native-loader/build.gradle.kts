import io.github.composefluent.plugin.build.BuildConfig
import io.github.composefluent.plugin.build.applyJvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.maven.publish)
}

group = BuildConfig.group
version = BuildConfig.libraryVersion

kotlin {
    compilerOptions { applyJvmTarget() }
}

dependencies {
    testImplementation(kotlin("test"))
}
