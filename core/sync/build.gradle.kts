// SPDX-License-Identifier: GPL-3.0-or-later
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.kotlin.serialization)
}

/**
 * Writes the ids Google gave this build of Sheaf (docs/google-drive.md) into a Kotlin file. They come from Gradle
 * properties or the environment, never from the repository; without them the app says Google Drive isn't set up.
 */
abstract class DriveClientsTask : DefaultTask() {
    @get:Input
    abstract val ids: MapProperty<String, String>

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun write() {
        val lines = ids.get().toSortedMap().map { (name, value) ->
            require(value.all { it.isLetterOrDigit() || it in "-._" }) { "$name doesn't look like an id from Google" }
            "    const val $name = \"$value\""
        }
        val file = output.get().asFile.resolve("app/sheaf/core/sync/DriveClients.kt")
        file.parentFile.mkdirs()
        file.writeText("package app.sheaf.core.sync\n\ninternal object DriveClients {\n" + lines.joinToString("\n") + "\n}\n")
    }
}

fun fromBuild(property: String, variable: String) =
    providers.gradleProperty(property).orElse(providers.environmentVariable(variable)).orElse("").map(String::trim)

val driveClients = tasks.register<DriveClientsTask>("driveClients") {
    description = "Writes this build's Google client ids into the source."
    ids.put("ANDROID_ID", fromBuild("sheaf.google.androidClientId", "SHEAF_GOOGLE_ANDROID_CLIENT_ID"))
    ids.put("DESKTOP_ID", fromBuild("sheaf.google.desktopClientId", "SHEAF_GOOGLE_DESKTOP_CLIENT_ID"))
    ids.put("DESKTOP_SECRET", fromBuild("sheaf.google.desktopClientSecret", "SHEAF_GOOGLE_DESKTOP_CLIENT_SECRET"))
    output.set(layout.buildDirectory.dir("generated/driveClients"))
}

kotlin {
    android {
        namespace = "app.sheaf.core.sync"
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
        // What the screens see. The rest needs files and sockets, so it is compiled into both JVM targets.
        commonMain {
            kotlin.srcDir(driveClients)
            dependencies {
                api(projects.core.data)
            }
        }
        androidMain {
            kotlin.srcDir("src/jvmShared/kotlin")
            dependencies {
                implementation(libs.okhttp)
                implementation(libs.kotlinx.serialization.json)
            }
        }
        jvmMain {
            kotlin.srcDir("src/jvmShared/kotlin")
            dependencies {
                implementation(libs.okhttp)
                implementation(libs.kotlinx.serialization.json)
            }
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
