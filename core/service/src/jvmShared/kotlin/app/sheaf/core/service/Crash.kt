// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.service

import app.sheaf.core.model.AppBuild
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/** How the app broke. */
enum class CrashKind {
    /** Kotlin code threw what nobody caught. */
    Kotlin,

    /** Native code did what the system ends a process for. */
    Native,

    /** It didn't answer for five seconds. */
    Frozen,

    /** Android needed the memory while the app was on the screen. */
    OutOfMemory,

    /** Work behind the screen failed, and the app went on. */
    Handled,
}

/** One step of the way to where it broke. [native] frames come from the Rust core or the system, not from Kotlin. */
@Serializable
data class CrashFrame(val where: String, val function: String, val file: String? = null, val line: Int? = null, val native: Boolean = false)

@Serializable
data class CrashCause(val type: String, val frames: List<CrashFrame>)

/**
 * What is kept of a failure: its kind, where it was, and which steps of the app led to it. What the failure says of
 * itself is left out from the start, since it can quote a note.
 */
@Serializable
data class CrashReport(
    val kind: CrashKind,
    val at: Long,
    val version: String,
    val mark: String,
    val commit: String,
    val thread: String = "",
    /** What broke first is the last. */
    val causes: List<CrashCause>,
    val steps: List<String> = emptyList(),
    /** How long the app had been running, in milliseconds. */
    val after: Long? = null,
    val id: String = UUID.randomUUID().toString(),
) {
    /** For counting the same failure once: what broke, and the first places of the app's own. */
    val sameness: String get() = causes.lastOrNull()?.let { c -> c.type + c.frames.take(4).joinToString { "${it.where}.${it.function}" } } ?: kind.name

    /** As someone reads it before sending it. */
    fun text(): String = buildString {
        append("Sheaf ").append(version).append(" (").append(mark).append(", ").append(commit).append(")\n")
        append(kind.name)
        if (thread.isNotEmpty()) append(" in ").append(thread)
        after?.let { append(" after ").append(it / 1000).append(" s") }
        if (steps.isNotEmpty()) append("\nBefore it: ").append(steps.joinToString(" > "))
        for (cause in causes) {
            append("\n\n").append(cause.type)
            for (f in cause.frames) {
                append("\n  at ").append(f.where).append('.').append(f.function)
                f.file?.let { append(" (").append(it).append(f.line?.let { l -> ":$l" }.orEmpty()).append(')') }
            }
        }
    }
}

private const val MAX_FRAMES = 60
private const val MAX_CAUSES = 6

/** What broke, outermost first, without a word of what it says. [fault] is where the Rust core broke, if it did. */
internal fun causesOf(e: Throwable, fault: (Throwable) -> String?): List<CrashCause> {
    val seen = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Throwable, Boolean>())
    return generateSequence(e) { it.cause }.takeWhile(seen::add).take(MAX_CAUSES).map { cause ->
        val inCore = fault(cause)?.let { CrashFrame("rust", "panic", it.substringBeforeLast(':'), it.substringAfterLast(':').toIntOrNull(), native = true) }
        CrashCause(
            cause.javaClass.name,
            listOfNotNull(inCore) + cause.stackTrace.take(MAX_FRAMES).map { CrashFrame(it.className, it.methodName, it.fileName, it.lineNumber.takeIf { n -> n >= 0 }) },
        )
    }.toList()
}

/** The last steps taken in the app, by name: which screen, which button. Never what was on it. */
class Trail(private val most: Int = 24) {
    private val steps = ArrayDeque<String>()

    @Synchronized
    fun step(name: String) {
        if (steps.lastOrNull() == name) return
        if (steps.size == most) steps.removeFirst()
        steps.addLast(name)
    }

    @Synchronized
    fun steps(): List<String> = steps.toList()
}

/**
 * The failures of this copy, one small file each. Writing one can be the last thing the process does, so it needs nothing
 * but the folder: not the notes, not their settings.
 */
class CrashBox(private val folder: File, private val build: AppBuild, private val now: () -> Long = System::currentTimeMillis) {
    val trail = Trail()
    private val json = Json { ignoreUnknownKeys = true }
    private val handled = HashSet<String>()

    /** Where the Rust core broke, told by an exception that came from it. */
    var fault: (Throwable) -> String? = { null }

    /** Notes a failure, and says what it kept. */
    fun keep(kind: CrashKind, causes: List<CrashCause>, thread: String = "", at: Long = now(), after: Long? = null, steps: List<String> = trail.steps()): CrashReport =
        CrashReport(kind, at, build.version, build.mark, build.commit, thread, causes, steps, after).also(::write)

    fun keep(kind: CrashKind, e: Throwable, thread: String = Thread.currentThread().name, after: Long? = null): CrashReport =
        keep(kind, causesOf(e, fault), thread, after = after)

    /** Notes something that went wrong while the app went on; the same thing once in a run of it. */
    fun handled(e: Throwable) {
        val causes = causesOf(e, fault)
        val report = CrashReport(CrashKind.Handled, now(), build.version, build.mark, build.commit, "", causes, trail.steps())
        if (synchronized(handled) { handled.size < 20 && handled.add(report.sameness) }) runCatching { write(report) }
    }

    private fun write(report: CrashReport) {
        folder.mkdirs()
        val file = File(folder, "${report.at}-${report.id}$ENDING")
        val half = File(folder, file.name + ".half")
        half.writeText(json.encodeToString(CrashReport.serializer(), report))
        half.renameTo(file)
        files().dropLast(MOST).forEach(File::delete)
    }

    private fun files(): List<File> = folder.listFiles { f -> f.name.endsWith(ENDING) }.orEmpty().sortedBy { it.name }

    /** What was kept and not sent, the oldest first. */
    fun waiting(): List<CrashReport> = files().mapNotNull { runCatching { json.decodeFromString(CrashReport.serializer(), it.readText()) }.getOrNull() }

    fun forget(reports: Collection<CrashReport>) = reports.forEach { File(folder, "${it.at}-${it.id}$ENDING").delete() }

    /** Notes whatever would end the app, then lets it end as it would have. */
    fun watch(startedAt: Long) {
        val before = Thread.getDefaultUncaughtExceptionHandler()
        val falling = AtomicInteger()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            // A failure in here must not hide the one it is about, nor go round in circles.
            if (falling.incrementAndGet() == 1) runCatching { keep(CrashKind.Kotlin, e, thread.name, after = now() - startedAt) }
            before?.uncaughtException(thread, e)
        }
    }

    private companion object {
        const val ENDING = ".crash"
        const val MOST = 10
    }
}

/** The report in the form PostHog groups and reads: https://posthog.com/docs/error-tracking. */
internal fun CrashReport.asEvent(more: JsonObject): ReportEvent = ReportEvent(
    "\$exception",
    buildJsonObject {
        more.forEach { (key, value) -> put(key, value) }
        put("\$exception_level", if (kind == CrashKind.Handled) "error" else "fatal")
        put("crash_kind", kind.name)
        put("crashed_version", version)
        put("crashed_commit", commit)
        after?.let { put("ran_for_ms", it) }
        putJsonArray("steps") { steps.forEach { add(it) } }
        // PostHog wants what was thrown first, and what caused it after.
        put(
            "\$exception_list",
            buildJsonArray {
                causes.forEachIndexed { i, cause ->
                    addJsonObject {
                        put("type", cause.type.substringAfterLast('.'))
                        put("module", cause.type.substringBeforeLast('.', ""))
                        put("value", cause.frames.firstOrNull { it.native }?.let { "${it.file}:${it.line}" } ?: kind.name)
                        putJsonObject("mechanism") {
                            put("handled", kind == CrashKind.Handled)
                            put("synthetic", false)
                            put("type", if (i == 0) "generic" else "chained")
                        }
                        putJsonObject("stacktrace") {
                            put("type", "raw")
                            // The outermost first, the place it broke last.
                            putJsonArray("frames") { cause.frames.asReversed().forEach { add(it.asPostHog(mark)) } }
                        }
                    }
                }
            },
        )
    },
    at,
    id,
)

private fun CrashFrame.asPostHog(mark: String): JsonObject = buildJsonObject {
    put("function", function)
    put("module", where)
    file?.let { put("filename", it) }
    line?.let { put("lineno", it) }
    if (native) {
        put("platform", "custom")
        put("lang", "rust")
        put("in_app", "sheaf" in where || file?.startsWith("crates/") == true)
        put("resolved", true)
    } else {
        put("platform", "java")
        put("map_id", mark)
        // Names R8 shortened belong to no library that keeps its own.
        put("in_app", OthersNames.none(where::startsWith))
    }
}

private val OthersNames = listOf("android.", "androidx.", "com.android.", "dalvik.", "java.", "javax.", "kotlin.", "kotlinx.", "libcore.", "okhttp3.", "okio.", "com.sun.", "sun.", "jdk.")
