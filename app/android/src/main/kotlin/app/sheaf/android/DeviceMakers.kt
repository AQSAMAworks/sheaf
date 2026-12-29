// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.android

import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.SettingsRepository
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.Experiment
import app.sheaf.core.service.FeedbackKeeper
import app.sheaf.core.service.Makers
import app.sheaf.core.service.Updater
import app.sheaf.core.service.UsedWork
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** What this copy has to do with the people who make Sheaf, for as long as the process lives. */
internal class DeviceMakers(
    private val app: Context,
    private val scope: CoroutineScope,
    private val notes: NoteRepository,
    private val settings: SettingsRepository,
    private val reports: DeviceReports,
    /** Fetches and installs new versions; null in a copy that something else updates. */
    val updater: Updater?,
) {
    private val feedback = BuildConfig.FEEDBACK_URL.takeIf { it.isNotEmpty() }?.let { FeedbackKeeper(File(app.noBackupFilesDir, "feedback"), it, ::alongside) }

    val makers = Makers(
        build = ThisBuild,
        updates = updater,
        feedback = feedback,
        reports = reports.sender,
        news = { language -> (if (language == "ar") BuildConfig.NEWS_AR else BuildConfig.NEWS_EN).takeIf { it.isNotEmpty() } },
        works = { readWorks(app) },
        canShake = true,
        breakIt = { throw OnPurpose() },
    )

    private fun alongside(): List<Pair<String, String>> = listOf(
        "Sheaf" to "${ThisBuild.version} (${ThisBuild.mark})",
        "Android" to "${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT})",
        "Phone" to "${Build.MANUFACTURER} ${Build.MODEL}",
        "Language" to app.resources.configuration.locales[0].toLanguageTag(),
        "Experiments" to settings.settings.value.experiments.joinToString { it.name }.ifEmpty { "none" },
    )

    /** From the first screen on, for as long as the process lives. */
    fun follow() {
        scope.launch(Dispatchers.IO) {
            runCatching { reports.readExits() }
            reports.sender.open()
            settings.settings.map { it.sharing }.distinctUntilChanged().collect(reports.sender::allow)
        }
        scope.launch {
            var before = settings.settings.value.experiments
            settings.settings.map { it.experiments }.distinctUntilChanged().collect { now ->
                (now - before).forEach { tried(it, on = true) }
                (before - now).forEach { tried(it, on = false) }
                before = now
            }
        }
    }

    private val since = app.getSharedPreferences("experiments", Context.MODE_PRIVATE)

    /** That an experiment was turned on or off, and after how long: it says whether it was any good. */
    private suspend fun tried(experiment: Experiment, on: Boolean) {
        val now = System.currentTimeMillis()
        val from = since.getLong(experiment.name, 0)
        since.edit().putLong(experiment.name, now).apply()
        reports.sender.count("experiment", mapOf("name" to experiment.name, "on" to on, "after_hours" to if (from == 0L) null else (now - from) / 3_600_000))
    }

    /** Each time the app comes to the front. */
    fun onForeground() {
        reports.usage.begin()
        scope.launch {
            feedback?.open()
            feedback?.look()
        }
        scope.launch { updater?.lookIfDue() }
    }

    /** Each time it goes away: the visit is told, and once a day how the app is set up. */
    fun onBackground() {
        val visit = reports.usage.end()
        scope.launch(Dispatchers.IO) {
            reports.rememberSteps()
            if (settings.settings.value.sharing.usage == true) {
                if (visit != null) reports.sender.count("visit", visit)
                val day = TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis())
                if (since.getLong(DAY, 0) != day) {
                    since.edit().putLong(DAY, day).apply()
                    reports.sender.count("setup", setup(settings.settings.value, notes))
                }
            }
            reports.sender.send()
        }
    }

    private companion object {
        const val DAY = "day"
    }
}

/** What breaks when someone asks the app to, on the Developer page. */
private class OnPurpose : RuntimeException()

/** Whether a download would cost anyone something. */
internal fun Context.freeConnection(): Boolean = getSystemService(ConnectivityManager::class.java)?.let { it.activeNetwork != null && !it.isActiveNetworkMetered } == true

/** 0, 1, 5, 20, 100, 500, 2000: the last one [count] reaches. How many exactly is nobody's business. */
internal fun aboutHowMany(count: Int): Int = listOf(2000, 500, 100, 20, 5, 1).firstOrNull { count >= it } ?: 0

/** How the app is set up, in the settings' own words and in round numbers. */
internal suspend fun setup(settings: AppSettings, notes: NoteRepository): Map<String, Any?> {
    val all = notes.notes.first()
    val folders = notes.folders.first()
    return buildMap {
        put("notes_from", aboutHowMany(all.size))
        put("folders_from", aboutHowMany(folders.size))
        put("tags_from", aboutHowMany(notes.tags.first().size))
        put("pinned_from", aboutHowMany(all.count { it.pinned }))
        put("locked_from", aboutHowMany(all.count { it.details.locked }))
        put("reminders_from", aboutHowMany(all.count { it.details.remindAt != null }))
        put("days_here", settings.since?.let { (System.currentTimeMillis() - it) / 86_400_000 })
        put("theme", settings.theme)
        put("app_language", settings.language)
        put("layout", settings.defaultView)
        put("sort", settings.sort)
        put("text_size", settings.textSize)
        put("app_icon", settings.appIcon)
        put("dynamic_color", settings.dynamicColor)
        put("own_font", settings.latinFont != null || settings.arabicFont != null)
        put("app_lock", settings.appLock)
        put("sync", settings.sync.provider)
        put("auto_backup", settings.backups.on)
        put("full_rate", settings.fullRate)
        put("lighter_effects", settings.lighterEffects)
        put("haptics", settings.haptics)
        Experiment.entries.forEach { put("try_" + it.name.replace(Regex("(?<=[a-z])[A-Z]"), "_$0").lowercase(), it in settings.experiments) }
        Opened.times()?.let { put("opened_ms", it.screen) }
    }
}

/** The fonts and libraries, out of what `scripts/licences.py` wrote. */
private suspend fun readWorks(context: Context): List<UsedWork> = withContext(Dispatchers.IO) {
    val whole = context.assets.open("works.json").use { Json.parseToJsonElement(it.readBytes().decodeToString()).jsonObject }
    val texts = whole.getValue("texts").jsonObject
    whole.getValue("works").jsonArray.map {
        val work = it.jsonObject
        fun say(key: String) = work[key]?.jsonPrimitive?.content.orEmpty()
        UsedWork(say("name"), say("version"), say("licence"), say("url"), texts[say("text")]?.jsonPrimitive?.content.orEmpty())
    }
}
