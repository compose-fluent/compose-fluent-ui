import io.github.composefluent.plugin.build.BuildConfig
import io.github.composefluent.plugin.build.applyTargets

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.maven.publish)
}

group = BuildConfig.group
version = BuildConfig.libraryVersion

kotlin {
    applyTargets(".shades")
    sourceSets {
        commonMain.dependencies {
            api(project(":fluent"))
        }
        jvmMain.dependencies {
            implementation(project(":fluent-platform-native-loader"))
            runtimeOnly(project(":fluent-shades-generator-runtime"))
        }
        jvmTest.dependencies {
            implementation(kotlin("test"))
            implementation("com.google.code.gson:gson:2.13.2")
        }
    }
}
