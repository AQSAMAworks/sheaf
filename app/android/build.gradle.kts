// SPDX-License-Identifier: GPL-3.0-or-later
import javax.inject.Inject

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "app.sheaf.android"
    compileSdk {
        version = release(libs.versions.android.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "io.github.aqsama.sheaf"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "0.1.0"
    }

    // A shared, public key for builds anyone can make, so a newer preview installs over an older one and keeps
    // the notes. It proves nothing about who built the APK; store releases get their own key later.
    signingConfigs {
        create("preview") {
            storeFile = file("preview.keystore")
            storePassword = "sheaf-preview"
            keyAlias = "preview"
            keyPassword = "sheaf-preview"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("preview")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Until release signing exists, sign with the preview key so the build is installable.
            signingConfig = signingConfigs.getByName("preview")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    // The app icons are drawn once, where settings and the desktop window read them too.
    sourceSets.named("main") {
        res.directories.add("../../core/designsystem/src/commonMain/composeResources")
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

/** Builds the Rust core for each Android ABI with cargo-ndk, laid out as jniLibs. */
@CacheableTask
abstract class CargoNdkTask : DefaultTask() {
    @get:Inject
    abstract val exec: ExecOperations

    @get:Internal
    abstract val workspace: DirectoryProperty

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    @get:IgnoreEmptyDirectories
    abstract val sources: ConfigurableFileCollection

    @get:Input
    abstract val abis: ListProperty<String>

    @get:Input
    abstract val release: Property<Boolean>

    @get:Input
    abstract val minSdk: Property<Int>

    @get:Input
    abstract val ndkVersion: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun build() {
        val out = outputDir.get().asFile
        out.deleteRecursively()
        exec.exec {
            workingDir = workspace.get().asFile
            commandLine(
                buildList {
                    addAll(listOf("cargo", "ndk", "--platform", minSdk.get().toString(), "-o", out.absolutePath))
                    abis.get().forEach { addAll(listOf("-t", it)) }
                    addAll(listOf("build", "--locked", "-p", "sheaf-core"))
                    if (release.get()) add("--release")
                },
            )
        }
    }
}

val androidAbis = providers.gradleProperty("sheaf.androidAbis")
    .map { it.split(",").map(String::trim).filter(String::isNotEmpty) }
    .orElse(listOf("arm64-v8a", "x86_64"))

// Releases say which version they are (scripts/ship.py works it out). Other builds of one version differ by the commit
// they were made from, which Settings, About shows: the same letters as in the name of the APK that CI makes. Nothing
// where there is no git. Both are read when the manifest is written, so a new commit does not configure the build anew.
val commit = providers.exec {
    commandLine("git", "rev-parse", "--short", "HEAD")
    isIgnoreExitValue = true
}.standardOutput.asText.map { it.trim() }
val appVersion = providers.gradleProperty("sheaf.versionName")
    .orElse(commit.map { if (it.isEmpty()) "0.1.0" else "0.1.0 ($it)" })
val appVersionCode = providers.gradleProperty("sheaf.versionCode").map { it.toInt() }.orElse(1)

androidComponents {
    onVariants { variant ->
        variant.outputs.forEach {
            it.versionName.set(appVersion)
            it.versionCode.set(appVersionCode)
        }
        val name = variant.name.replaceFirstChar(Char::uppercase)
        val task = tasks.register<CargoNdkTask>("cargoNdk$name") {
            group = "rust"
            description = "Builds the Rust core for the ${variant.name} variant's ABIs."
            workspace.set(rootProject.layout.projectDirectory)
            sources.from(
                rootProject.file("Cargo.toml"),
                rootProject.file("Cargo.lock"),
                rootProject.file("rust-toolchain.toml"),
                rootProject.file("crates/sheaf-core/Cargo.toml"),
                rootProject.file("crates/sheaf-core/uniffi.toml"),
                rootProject.fileTree("crates/sheaf-core/src"),
            )
            abis.set(androidAbis)
            release.set(variant.buildType == "release")
            minSdk.set(libs.versions.android.minSdk.get().toInt())
            ndkVersion.set(android.ndkVersion)
            outputDir.set(layout.buildDirectory.dir("generated/rust/jniLibs/${variant.name}"))
        }
        variant.sources.jniLibs?.addGeneratedSourceDirectory(task, CargoNdkTask::outputDir)
    }
}

dependencies {
    implementation(projects.app.shared)
    implementation(libs.androidx.activity.compose)
}
