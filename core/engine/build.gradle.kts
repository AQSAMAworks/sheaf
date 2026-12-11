// SPDX-License-Identifier: GPL-3.0-or-later
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

// The Rust core (crates/sheaf-core) is built by Cargo from the repo root. Desktop gets the library for the
// machine it builds on as a JNA classpath resource; Android gets per-ABI libraries in :app:android.
val cargoRelease = providers.gradleProperty("sheaf.rustRelease").map { it.toBoolean() }.orElse(false).get()
val cargoProfileDir = if (cargoRelease) "release" else "debug"
val osName = System.getProperty("os.name").lowercase()
val osArch = System.getProperty("os.arch").lowercase()
val jnaArch = when (osArch) {
    "amd64", "x86_64" -> "x86-64"
    "aarch64", "arm64" -> "aarch64"
    else -> osArch
}
val (jnaOs, hostLibrary) = when {
    osName.startsWith("mac") -> "darwin" to "libsheaf_core.dylib"
    osName.startsWith("windows") -> "win32" to "sheaf_core.dll"
    else -> "linux" to "libsheaf_core.so"
}

val cargoBuildHost = tasks.register<Exec>("cargoBuildHost") {
    group = "rust"
    description = "Builds the Rust core for this machine."
    workingDir = rootDir
    commandLine(listOf("cargo", "build", "--locked", "-p", "sheaf-core") + if (cargoRelease) listOf("--release") else emptyList())
    inputs.files(rootDir.resolve("Cargo.toml"), rootDir.resolve("Cargo.lock"))
    inputs.dir(rootDir.resolve("crates/sheaf-core/src"))
    outputs.file(rootDir.resolve("target/$cargoProfileDir/$hostLibrary"))
}

val hostNativeResources = tasks.register<Sync>("hostNativeResources") {
    from(cargoBuildHost) { into("$jnaOs-$jnaArch") }
    into(layout.buildDirectory.dir("generated/rust/jvm"))
}

kotlin {
    android {
        namespace = "app.sheaf.core.engine"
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
            api(projects.core.model)
        }
        // The generated UniFFI bindings and their adapter run on JNA on both JVM targets.
        androidMain {
            kotlin.srcDir("src/jvmShared/kotlin")
            dependencies {
                implementation("${libs.jna.get()}@aar")
            }
        }
        jvmMain {
            kotlin.srcDir("src/jvmShared/kotlin")
            resources.srcDir(hostNativeResources)
            dependencies {
                implementation(libs.jna)
            }
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
