// SPDX-License-Identifier: GPL-3.0-or-later
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

composeCompiler {
    stabilityConfigurationFiles.add(rootProject.layout.projectDirectory.file("compose-stability.conf"))
}

kotlin {
    android {
        namespace = "app.sheaf.feature.editor"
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
            api(projects.core.data)
            implementation(projects.core.designsystem)
            implementation(libs.lifecycle.viewmodel.compose)
            implementation(libs.coil.compose)
            implementation(libs.kotlinx.datetime)
        }
        // What both JVM targets do alike: reading files.
        androidMain {
            kotlin.srcDir("src/jvmShared/kotlin")
            dependencies { implementation(libs.androidx.activity.compose) }
        }
        jvmMain { kotlin.srcDir("src/jvmShared/kotlin") }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
        // EditorScreenshots.kt renders the editor on the desktop JVM for design review.
        jvmTest.dependencies {
            implementation(libs.compose.ui.test)
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutines.swing)
        }
    }
}

val shotFilter = providers.systemProperty("sheaf.shots").orElse("")
val skipScreenshots = providers.gradleProperty("sheaf.skipScreenshots").map { it.toBoolean() }.orElse(false)
tasks.withType<Test>().configureEach {
    // Spread editor capture classes and UI tests across all available CPU cores.
    maxParallelForks = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
    systemProperty("sheaf.shots", shotFilter.get())
    if (skipScreenshots.get()) {
        exclude("**/*Screenshots*.class")
    }
    outputs.dir(layout.buildDirectory.dir("hillclimb"))
}
