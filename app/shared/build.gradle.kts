// SPDX-License-Identifier: GPL-3.0-or-later
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

composeCompiler {
    stabilityConfigurationFiles.add(rootProject.layout.projectDirectory.file("compose-stability.conf"))
}

kotlin {
    android {
        namespace = "app.sheaf.app.shared"
        compileSdk {
            version = release(libs.versions.android.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
            }
        }
        minSdk = libs.versions.android.minSdk.get().toInt()
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    jvm {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    sourceSets {
        commonMain.dependencies {
            api(projects.core.designsystem)
            api(projects.feature.editor)
            api(projects.core.sync)
            api(projects.core.service)
            implementation(projects.feature.notes)
            implementation(libs.lifecycle.viewmodel.compose)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.datetime)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        // The design capture harness (Screenshots.kt) renders screens on the desktop JVM.
        jvmTest.dependencies {
            implementation(libs.compose.ui.test)
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutines.swing)
        }
    }
}

// `-Dsheaf.shots=<text>` makes the capture harness render only the shots whose names contain the text.
val shotFilter = providers.systemProperty("sheaf.shots").orElse("")
// `-Dsheaf.speed=<notes>` times the app on a library that size (Speed.kt).
val speedNotes = providers.systemProperty("sheaf.speed").orElse("")
// `-Dsheaf.frames=<lines>` times each frame of what moves, over a note that long (Frames.kt); `-Dsheaf.frames.only=<text>` some of it,
// `-Dsheaf.frames.names=true` says which composables ran, and `-Dsheaf.frames.drawn=true` draws every pixel.
val frameLines = providers.systemProperty("sheaf.frames").orElse("")
val framesOnly = providers.systemProperty("sheaf.frames.only").orElse("")
val framesDrawn = providers.systemProperty("sheaf.frames.drawn").orElse("")
val frameNames = providers.systemProperty("sheaf.frames.names").orElse("")
val skipScreenshots = providers.gradleProperty("sheaf.skipScreenshots").map { it.toBoolean() }.orElse(false)
tasks.withType<Test>().configureEach {
    // Spread screenshot shards and UI tests across all available CPU cores.
    maxParallelForks = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
    systemProperty("sheaf.shots", shotFilter.get())
    systemProperty("sheaf.speed", speedNotes.get())
    systemProperty("sheaf.frames", frameLines.get())
    systemProperty("sheaf.frames.only", framesOnly.get())
    systemProperty("sheaf.frames.names", frameNames.get())
    systemProperty("sheaf.frames.drawn", framesDrawn.get())
    if (speedNotes.get().isNotEmpty() || frameLines.get().isNotEmpty()) testLogging.showStandardStreams = true
    if (skipScreenshots.get()) {
        exclude("**/*Screenshots*.class")
    }
    outputs.dir(layout.buildDirectory.dir("hillclimb"))
    // The capture harness copies the editor's own captures; when both run, let the editor's land first.
    mustRunAfter(":feature:editor:jvmTest")
}
