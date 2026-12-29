// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.android

import android.app.ActivityManager
import android.app.ActivityManager.RunningAppProcessInfo
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.telephony.TelephonyManager
import androidx.annotation.RequiresApi
import app.sheaf.core.engine.EngineException
import app.sheaf.core.model.AppBuild
import app.sheaf.core.model.BuildSource
import app.sheaf.core.service.CrashBox
import app.sheaf.core.service.CrashCause
import app.sheaf.core.service.CrashKind
import app.sheaf.core.service.DeviceFacts
import app.sheaf.core.service.ReportPlace
import app.sheaf.core.service.ReportSender
import app.sheaf.core.service.UsageTally
import app.sheaf.core.service.readFreeze
import app.sheaf.core.service.readTombstone
import java.io.File
import java.util.Locale

/** Which build this is, as Gradle wrote it down. */
internal val ThisBuild = AppBuild(
    source = when (BuildConfig.SOURCE) {
        "github" -> BuildSource.GitHub
        "fdroid" -> BuildSource.FDroid
        else -> BuildSource.Preview
    },
    version = BuildConfig.VERSION_NAME,
    code = BuildConfig.VERSION_CODE.toLong(),
    commit = BuildConfig.COMMIT,
    pull = BuildConfig.PULL,
    sourceUrl = BuildConfig.SOURCE_URL,
    privacyUrl = BuildConfig.PRIVACY_URL,
    donateUrl = BuildConfig.DONATE_URL,
)

/**
 * What this process keeps of how it is used and how it breaks. It is there before the notes are, and needs nothing of
 * them: an app that can't open its notes has to be able to say so.
 */
internal class DeviceReports(private val app: Context) {
    private val folder = File(app.noBackupFilesDir, "reports")
    val crashes = CrashBox(File(folder, "crashes"), ThisBuild).apply { fault = { (it as? EngineException)?.fault } }
    val usage = UsageTally(crashes.trail)
    val sender = ReportSender(folder, ReportPlace(BuildConfig.POSTHOG_HOST, BuildConfig.POSTHOG_KEY), ThisBuild, crashes) { app.facts() }
    private val read = File(folder, "exits")

    /**
     * What Android knows of how the last processes ended, which the process itself can't: a crash in native code, a freeze,
     * memory taken away under someone's eyes. A crash in Kotlin was noted as it happened.
     */
    fun readExits() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val manager = app.getSystemService(ActivityManager::class.java) ?: return
        val exits = manager.getHistoricalProcessExitReasons(app.packageName, 0, 8)
        val newest = exits.maxOfOrNull { it.timestamp } ?: return
        val seen = runCatching { read.readText().toLong() }.getOrNull()
        folder.mkdirs()
        read.writeText(newest.toString())
        // The first time there is nothing to go by, and what is there is of versions that said nothing of this.
        if (seen != null) exits.filter { it.timestamp > seen }.sortedBy { it.timestamp }.forEach(::note)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun note(exit: ApplicationExitInfo) {
        val steps = exit.processStateSummary?.decodeToString()?.split(' ')?.filter { it.isNotEmpty() }.orEmpty()
        fun trace(read: (java.io.InputStream) -> CrashCause?) = runCatching { exit.traceInputStream?.use(read) }.getOrNull()
        val (kind, cause) = when (exit.reason) {
            ApplicationExitInfo.REASON_CRASH_NATIVE -> CrashKind.Native to (trace(::readTombstone) ?: CrashCause("Signal ${exit.status}", emptyList()))
            ApplicationExitInfo.REASON_ANR -> CrashKind.Frozen to (trace(::readFreeze) ?: CrashCause("Frozen", emptyList()))
            ApplicationExitInfo.REASON_LOW_MEMORY ->
                if (exit.importance > RunningAppProcessInfo.IMPORTANCE_VISIBLE) return else CrashKind.OutOfMemory to CrashCause("OutOfMemory", emptyList())
            else -> return
        }
        crashes.keep(kind, listOf(cause), at = exit.timestamp, steps = steps)
    }

    /** Leaves the last steps with Android, which hands them back if the process ends without a word. */
    fun rememberSteps() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val steps = crashes.trail.steps().asReversed()
        var said = ""
        for (step in steps) if (said.length + step.length < MOST_SUMMARY) said = if (said.isEmpty()) step else "$step $said" else break
        runCatching { app.getSystemService(ActivityManager::class.java)?.setProcessStateSummary(said.encodeToByteArray()) }
    }

    private companion object {
        /** Android keeps 128 bytes. */
        const val MOST_SUMMARY = 120
    }
}

/** A name of the maker's as a word a report may hold. */
private fun word(text: String) = text.map { if (it.isLetterOrDigit() && it.code < 128 || it in "._+/:,()#-") it else '_' }.joinToString("").take(40)

private fun Context.facts(): DeviceFacts {
    val memory = ActivityManager.MemoryInfo().also { getSystemService(ActivityManager::class.java)?.getMemoryInfo(it) }
    val network = runCatching { getSystemService(TelephonyManager::class.java)?.networkCountryIso }.getOrNull().orEmpty()
    return DeviceFacts(
        system = "Android",
        systemVersion = word(Build.VERSION.RELEASE),
        model = word("${Build.MANUFACTURER}/${Build.MODEL}"),
        memoryGb = ((memory.totalMem + (1L shl 29)) shr 30).toInt(),
        country = word(network.ifEmpty { Locale.getDefault().country }).uppercase(),
        language = word(Locale.getDefault().language),
    )
}
