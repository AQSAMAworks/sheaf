// SPDX-License-Identifier: GPL-3.0-or-later
import com.android.build.api.variant.BuildConfigField
import java.util.Properties
import java.util.zip.ZipFile
import javax.inject.Inject

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

fun properties(name: String): Map<String, String> = Properties()
    .apply { load(providers.fileContents(rootProject.layout.projectDirectory.file(name)).asText.get().reader()) }
    .entries.associate { "${it.key}" to "${it.value}".trim() }

/** The version last prepared for release, which F-Droid reads as well. */
val prepared = properties("version.properties")

/** Where the app's own services are; nothing in it is a secret. */
val services = properties("services.properties")

/** What [language] says is new in the prepared version; empty before there is one. */
fun news(language: String): String = rootProject.layout.projectDirectory.file("fastlane/metadata/android/$language/changelogs/${prepared["code"]}.txt")
    .let { providers.fileContents(it).asText.orNull.orEmpty().trim() }

/** [text] as Java writes it, with every letter it couldn't hold in its own file spelled out. */
fun literal(text: String): String = text.map { c ->
    when {
        c == '"' || c == '\\' -> "\\$c"
        c == '\n' -> "\\n"
        c.code in 32..126 -> "$c"
        else -> "\\u%04x".format(c.code)
    }
}.joinToString("", "\"", "\"")

android {
    namespace = "app.sheaf.android"
    compileSdk {
        version = release(libs.versions.android.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "io.github.aqsamaworks.sheaf"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        listOf("posthog.key", "posthog.host", "feedback.url", "updates.url", "source.url", "privacy.url", "donate.url").forEach {
            buildConfigField("String", it.replace('.', '_').uppercase(), "\"${services[it].orEmpty()}\"")
        }
        buildConfigField("String", "GOOGLE_CLIENT", "\"${services["google.client"].orEmpty()}\"")
        // What is new in the version that was prepared, in the words that stand on F-Droid's page of it.
        mapOf("NEWS_EN" to "en-US", "NEWS_AR" to "ar").forEach { (field, language) ->
            buildConfigField("String", field, literal(news(language)))
        }
    }

    // A shared, public key for builds anyone can make, so a newer preview installs over an older one and keeps
    // the notes. It proves nothing about who built the APK. Official builds leave Gradle unsigned: the release key is
    // only ever in the job that signs them (scripts/ship.py), or with F-Droid.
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
            // BuildConfig says the commit; Gradle's own copy of it differs between a clone and a worktree.
            vcsInfo.include = false
        }
    }

    // One app from three places. Only what a place asks for differs, in src/<name>.
    flavorDimensions += "from"
    productFlavors {
        // What is built every night from main, from pull requests and on a developer's machine. It is an app of its own,
        // beside the official one, so that trying something out never touches anyone's notes. It had this id before there
        // was another. It updates itself to the newest nightly.
        create("preview") {
            applicationId = "io.github.aqsama.sheaf"
            signingConfig = signingConfigs.getByName("preview")
            buildConfigField("String", "GOOGLE_CLIENT", "\"${services["google.client.preview"].orEmpty()}\"")
            // It is of no version yet.
            buildConfigField("String", "NEWS_EN", "\"\"")
            buildConfigField("String", "NEWS_AR", "\"\"")
            isDefault = true
        }
        // The releases page. It can update itself.
        create("github")
        // F-Droid updates it, and sends nothing before the person says yes.
        create("fdroid")
        all { buildConfigField("String", "SOURCE", "\"$name\"") }
    }

    splits {
        abi {
            isEnable = providers.gradleProperty("sheaf.splitAbis").map { it.toBoolean() }.getOrElse(false)
            reset()
            include("arm64-v8a", "x86_64")
            isUniversalApk = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // The copies that update themselves, and the right they ask for. What F-Droid's has in its place is in src/fdroid.
    listOf("preview", "github").forEach {
        sourceSets.named(it) {
            kotlin.directories.add("src/updates/kotlin")
            manifest.srcFile("src/updates/AndroidManifest.xml")
        }
    }

    // The app icons are drawn once, where settings and the desktop window read them too.
    sourceSets.named("main") {
        res.directories.add("../../core/designsystem/src/commonMain/composeResources")
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        // JNA brings its library for processors the Rust core isn't built for.
        jniLibs.excludes += listOf("lib/armeabi*/**", "lib/mips*/**", "lib/x86/**", "lib/riscv64/**")
    }

    // F-Droid takes no APK with a block in it that only Google can read.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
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

/**
 * Puts the list of what to compile ahead of time where Android 15 and later look for it as an APK is installed. A store
 * hands it over beside the APK; from anywhere else Android would only learn it after days of use, while the phone charges.
 */
@CacheableTask
abstract class InstallProfileTask : DefaultTask() {
    /** What a store would be given: a folder for each kind of Android, 0 for the newest. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val profiles: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun place() {
        val newest = profiles.asFileTree.files.single { it.extension == "dm" && it.parentFile.name == "0" }
        val out = outputDir.get().asFile
        out.deleteRecursively()
        ZipFile(newest).use { zip ->
            File(out, "art-profile").apply { mkdirs() }.resolve("baseline.prof").outputStream().use { zip.getInputStream(zip.getEntry("primary.prof")).copyTo(it) }
        }
    }
}

val androidAbis = providers.gradleProperty("sheaf.androidAbis")
    .map { it.split(",").map(String::trim).filter(String::isNotEmpty) }
    .orElse(listOf("arm64-v8a", "x86_64"))

// Official builds are the version in version.properties. Everything else is named after what it leads up to, its day and
// what it was made of, and numbered by the moment of its commit, so that a later one installs over an earlier one
// (scripts/ship.py has the same rules). They are read when the manifest is written, so a new commit does not configure
// the build anew, and there is nothing to read where there is no git.
fun git(vararg arguments: String) = providers.exec {
    commandLine("git", *arguments)
    isIgnoreExitValue = true
    environment("TZ", "UTC")
}.standardOutput.asText.map { it.trim() }
val commit = git("rev-parse", "HEAD").map { it.take(7) }
val committed = git("log", "-1", "--format=%cd", "--date=format-local:%Y%m%d %H %M").map { it.split(' ') }
val previewName = run {
    // Taken out of the script here, since the configuration cache can't keep a lambda that reads the script.
    val next = prepared.getValue("name").substringBefore('-').let { if (it == "0.0.0") "0.1.0" else it }
    providers.gradleProperty("sheaf.versionName")
        .orElse(committed.zip(commit) { at, sha -> if (at.size < 3) next else "$next-dev.${at[0]}.g$sha" })
}
val previewCode = providers.gradleProperty("sheaf.versionCode").map { it.toInt() }.orElse(
    committed.map { at -> if (at.size < 3) 1 else (at[0].drop(2) + "%03d".format((at[1].toInt() * 60 + at[2].toInt()) / 2)).toInt() },
)
val pull = providers.gradleProperty("sheaf.pull").orElse("")

androidComponents {
    // Official builds are never debug builds.
    beforeVariants(selector().withBuildType("debug")) { it.enable = it.productFlavors.none { (_, name) -> name != "preview" } }

    onVariants { variant ->
        val preview = variant.flavorName == "preview"
        variant.outputs.forEach {
            if (preview) it.versionName.set(previewName) else it.versionName.set(prepared.getValue("name"))
            if (preview) it.versionCode.set(previewCode) else it.versionCode.set(prepared.getValue("code").toInt().coerceAtLeast(1))
        }
        variant.buildConfigFields?.put("COMMIT", commit.map { BuildConfigField("String", "\"$it\"", null) })
        // F-Droid's build has to come out the same wherever it is made, and there nobody knows the pull request.
        val from = if (variant.flavorName == "fdroid") commit.map { "" } else pull
        variant.buildConfigFields?.put("PULL", from.map { BuildConfigField("String", "\"$it\"", null) })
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
        if (variant.buildType == "release") {
            val profile = tasks.register<InstallProfileTask>("place${name}InstallProfile") {
                profiles.from(tasks.named("compile${name}ArtProfile").map { it.outputs.files })
                outputDir.set(layout.buildDirectory.dir("generated/install-profile/${variant.name}"))
            }
            variant.sources.assets?.addGeneratedSourceDirectory(profile, InstallProfileTask::outputDir)
        }
    }
}

dependencies {
    implementation(projects.app.shared)
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.serialization.json)
}
