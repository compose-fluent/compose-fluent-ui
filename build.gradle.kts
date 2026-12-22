import io.github.composefluent.plugin.build.BuildConfig
import org.jetbrains.compose.internal.de.undercouch.gradle.tasks.download.Download

plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.android.kotlin.multiplatform.library) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.build.konfig) apply false
    alias(libs.plugins.maven.publish) apply false
    id("io.github.composefluent.plugin.build")
}

group = BuildConfig.group

// Compose's offline WiX check calls Task.project to log a cache hit.
// Suppress that message while keeping the check for a missing archive.
if (gradle.startParameter.isOffline) {
    tasks.withType<Download>().configureEach {
        if (name == "downloadWix") quiet(true)
    }
}

allprojects {
    // Android configures its own boot classpath and Java compatibility.
    listOf("java", "org.jetbrains.kotlin.multiplatform").forEach { pluginId ->
        pluginManager.withPlugin(pluginId) {
            tasks.withType<JavaCompile>().configureEach {
                options.release.set(BuildConfig.Jvm.targetVersion)
            }
        }
    }

    repositories {
        google()
        mavenCentral()
        maven("https://maven.pkg.jetbrains.space/public/p/compose/dev")
        maven("https://s01.oss.sonatype.org/content/repositories/snapshots/")
    }
}
apply(from = "gradle/zig.gradle.kts")
