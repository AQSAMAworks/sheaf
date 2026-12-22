// SPDX-License-Identifier: GPL-3.0-or-later
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import javax.inject.Inject

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

/** Builds the Rust core for the host machine and lays it out as a JNA classpath resource. */
@CacheableTask
abstract class CargoHostTask : DefaultTask() {
    @get:Inject
    abstract val exec: ExecOperations

    @get:Inject
    abstract val fs: FileSystemOperations

    @get:Internal
    abstract val workspace: DirectoryProperty

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    @get:IgnoreEmptyDirectories
    abstract val sources: ConfigurableFileCollection

    @get:Input
    abstract val release: Property<Boolean>

    @get:Input
    abstract val jnaPlatform: Property<String>

    @get:Input
    abstract val libraryName: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun build() {
        val isRelease = release.get()
        val root = workspace.get().asFile
        exec.exec {
            workingDir = root
            commandLine(
                buildList {
                    addAll(listOf("cargo", "build", "--locked", "-p", "sheaf-core"))
                    if (isRelease) add("--release")
                },
            )
        }
        val profileDir = if (isRelease) "release" else "debug"
        val builtLib = root.resolve("target/$profileDir/${libraryName.get()}")
        val out = outputDir.get().asFile
        fs.sync {
            from(builtLib) { into(jnaPlatform.get()) }
            into(out)
        }
    }
}

// The Rust core (crates/sheaf-core) is built by Cargo from the repo root. Desktop gets the library for the
// machine it builds on as a JNA classpath resource; Android gets per-ABI libraries in :app:android.
val cargoRelease = providers.gradleProperty("sheaf.rustRelease").map { it.toBoolean() }.orElse(false)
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

val cargoBuildHost = tasks.register<CargoHostTask>("cargoBuildHost") {
    group = "rust"
    description = "Builds the Rust core for this machine."
    workspace.set(rootProject.layout.projectDirectory)
    sources.from(
        rootProject.file("Cargo.toml"),
        rootProject.file("Cargo.lock"),
        rootProject.file("rust-toolchain.toml"),
        rootProject.file("crates/sheaf-core/Cargo.toml"),
        rootProject.file("crates/sheaf-core/uniffi.toml"),
        rootProject.fileTree("crates/sheaf-core/src"),
    )
    release.set(cargoRelease)
    jnaPlatform.set("$jnaOs-$jnaArch")
    libraryName.set(hostLibrary)
    outputDir.set(layout.buildDirectory.dir("generated/rust/jvm"))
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
            resources.srcDir(cargoBuildHost.map { it.outputDir })
            dependencies {
                implementation(libs.jna)
            }
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
