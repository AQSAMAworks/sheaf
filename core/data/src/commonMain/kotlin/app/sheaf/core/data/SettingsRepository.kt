// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.data

import app.sheaf.core.model.FileNaming
import app.sheaf.core.model.GripSide
import app.sheaf.core.model.EditorBarLayout
import app.sheaf.core.engine.NoteStore
import app.sheaf.core.model.AccentSeed
import app.sheaf.core.model.AppIcon
import app.sheaf.core.model.AppLanguage
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.BackupPlan
import app.sheaf.core.model.BackupRhythm
import app.sheaf.core.model.Experiment
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.GlassLook
import app.sheaf.core.model.LibraryLayout
import app.sheaf.core.model.NewNoteStyle
import app.sheaf.core.model.NoteFont
import app.sheaf.core.model.NoteSort
import app.sheaf.core.model.PaperStyle
import app.sheaf.core.model.SaveTo
import app.sheaf.core.model.Sharing
import app.sheaf.core.model.SidebarLayout
import app.sheaf.core.model.SyncProvider
import app.sheaf.core.model.SyncSettings
import app.sheaf.core.model.TextSize
import app.sheaf.core.model.ThemeMode
import app.sheaf.core.model.TimeFormat
import app.sheaf.core.model.UpdatePlan
import app.sheaf.core.model.WeekStart
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import app.sheaf.core.model.ArabicFont
import app.sheaf.core.model.DockItem
import app.sheaf.core.model.DockLayout
import app.sheaf.core.model.MotionPace
import app.sheaf.core.model.LatinFont

/**
 * This device's settings, kept in the note store's database (they don't sync).
 *
 * The stored settings are read once, when this is made: one small query, so the first frame can already use
 * the right theme and language. A setting that was never stored, or holds a value this version doesn't know,
 * reads as its default. If the read itself fails, the app runs on the defaults, but [loaded] says so: nothing
 * that deletes (the trash's retention) may act on them, and a change stores only the settings it changed, so
 * the ones that couldn't be read are kept for the next start.
 *
 * @param scope outlives the screens; [change] runs in it.
 * @param io where disk work runs (Dispatchers.IO in the app).
 */
class SettingsRepository(
    private val store: NoteStore,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
) {
    private val read = runCatching { SettingsCodec.decode(store.allSettings()) }
    private val state = MutableStateFlow(read.getOrDefault(AppSettings()))
    private val writing = Mutex()

    val settings: StateFlow<AppSettings> = state.asStateFlow()

    /**
     * Whether the stored settings were read. False means [settings] holds the defaults because the store couldn't
     * be read just then, so they may not be what this person chose (a trash kept forever reads as 30 days).
     */
    val loaded: Boolean = read.isSuccess

    /**
     * How long the trash is kept, for the housekeeping as the app starts ([NoteRepository.startupMaintenance]). Null
     * when that isn't known, and when notes are synced: one may have been taken out of the trash on another device, so
     * the trash waits for a sync to say.
     */
    val trashDaysAtStart: Int? get() = settings.value.takeIf { loaded && it.sync.provider == SyncProvider.None }?.trashDays

    /** Changes the settings. Collectors see the change at once; what changed is stored on [io]. */
    suspend fun update(transform: (AppSettings) -> AppSettings) {
        writing.withLock {
            val before = state.value
            val next = transform(before)
            if (next == before) return
            state.value = next
            val old = SettingsCodec.encode(before)
            val new = SettingsCodec.encode(next)
            // A place in the dock was once one of the experiments ([SettingsCodec.decode]). Storing these anew forgets
            // that, so the dock is stored beside them; not on a guess, though.
            val changed = new.filter { (key, value) -> old[key] != value || (key == "dock" && loaded && next.experiments != before.experiments) }
            withContext(io) { store.setSettings(changed) }
        }
    }

    /** [update] without waiting, for a tap on a switch. */
    fun change(transform: (AppSettings) -> AppSettings): Job = scope.launch { update(transform) }
}

/** How [AppSettings] are stored: one key per field, enums by name. */
internal object SettingsCodec {
    fun encode(settings: AppSettings): Map<String, String> = with(settings) {
        mapOf(
            "theme" to theme.name,
            "language" to language.name,
            "sort" to sort.name,
            "groupByDate" to groupByDate.toString(),
            "showPreviews" to showPreviews.toString(),
            "checkedToBottom" to checkedToBottom.toString(),
            "todosInLists" to todosInLists.toString(),
            "doneDates" to doneDates.toString(),
            "workOutSums" to workOutSums.toString(),
            "newNoteStartsWith" to newNoteStartsWith.name,
            "textSize" to textSize.name,
            "paper" to paper.name,
            "trashDays" to trashDays.toString(),
            "confirmDelete" to confirmDelete.toString(),
            "defaultView" to defaultView.name,
            "dynamicColor" to dynamicColor.toString(),
            "accent" to accent.name,
            "pureBlack" to pureBlack.toString(),
            "glass" to glass.name,
            // One key; the searches are joined by the unit separator, which no one types into a search.
            "recentSearches" to recentSearches.joinToString(SEARCH_SEPARATOR),
            "foldedFolders" to foldedFolders.joinToString(" ") { it.value },
            "sidebar" to sidebar.toString(),
            "dock" to dock.toString(),
            "editorBar" to editorBar.toString(),
            "gripSide" to gripSide.name,
            "haptics" to haptics.toString(),
            "fullRate" to fullRate.toString(),
            "motionPace" to motionPace.name,
            "lighterEffects" to lighterEffects.toString(),
            "frameMeter" to frameMeter.toString(),
            "weekStart" to weekStart.name,
            "timeFormat" to timeFormat.name,
            "font" to font.name,
            "arabicFont" to arabicFont?.name.orEmpty(),
            "latinFont" to latinFont?.name.orEmpty(),
            "fontEverywhere" to fontEverywhere.toString(),
            "showNoteDate" to showNoteDate.toString(),
            "hideBars" to hideBars.toString(),
            "saveTo" to saveTo.name,
            "fileNaming" to fileNaming.name,
            "askFileName" to askFileName.toString(),
            "saveFolder" to saveFolder.orEmpty(),
            "appLock" to appLock.toString(),
            "experiments" to experiments.sortedBy { it.ordinal }.joinToString(" ") { it.name },
            "syncProvider" to sync.provider.name,
            "syncAutomatic" to sync.automatic.toString(),
            "syncUnmeteredOnly" to sync.unmeteredOnly.toString(),
            "webDavUrl" to sync.webDavUrl,
            "webDavUser" to sync.webDavUser,
            "syncFolder" to sync.folder.orEmpty(),
            "driveAccount" to sync.driveAccount.orEmpty(),
            "syncEncrypted" to sync.encrypted.toString(),
            "lastSync" to (sync.lastSync?.toString() ?: ""),
            "appIcon" to appIcon.name,
            "launchAnimation" to launchAnimation.toString(),
            "knowsMap" to knowsMap.toString(),
            "lastBackup" to (lastBackup?.toString() ?: ""),
            "backupEvery" to backups.every.name,
            "backupAt" to backups.at.toString(),
            "backupAfter" to backups.afterChanges.toString(),
            "backupKeep" to backups.keep.toString(),
            "backupFolder" to backups.folder.orEmpty(),
            "backupFailed" to backups.failed.toString(),
            "shareUsage" to sharing.usage?.toString().orEmpty(),
            "shareCrashes" to sharing.crashes?.toString().orEmpty(),
            "updateCheck" to updates.check.toString(),
            "updateBetas" to updates.betas?.toString().orEmpty(),
            "updateByItself" to updates.byItself.toString(),
            "shake" to shake?.toString().orEmpty(),
            "developer" to developer.toString(),
            "welcomed" to welcomed.toString(),
            "hints" to hints.joinToString(" "),
            "lastHint" to (lastHint?.toString() ?: ""),
            "since" to (since?.toString() ?: ""),
            "supportAsked" to supportAsked.toString(),
            "newsSeen" to newsSeen.toString(),
        )
    }

    private const val SEARCH_SEPARATOR = "\u001F"

    fun decode(stored: Map<String, String>): AppSettings {
        val defaults = AppSettings()
        fun flag(key: String, default: Boolean) = stored[key]?.toBooleanStrictOrNull() ?: default
        val trials = stored["experiments"]?.split(' ')
        // A trial that has ended is no longer a name this version knows.
        val experiments = trials?.mapNotNullTo(LinkedHashSet()) { name -> Experiment.entries.firstOrNull { it.name == name } } ?: defaults.experiments
        return AppSettings(
            theme = stored.enum("theme", ThemeMode.entries) ?: defaults.theme,
            language = stored.enum("language", AppLanguage.entries) ?: defaults.language,
            sort = stored.enum("sort", NoteSort.entries) ?: defaults.sort,
            groupByDate = flag("groupByDate", defaults.groupByDate),
            showPreviews = flag("showPreviews", defaults.showPreviews),
            checkedToBottom = flag("checkedToBottom", defaults.checkedToBottom),
            todosInLists = flag("todosInLists", defaults.todosInLists),
            doneDates = flag("doneDates", defaults.doneDates),
            workOutSums = flag("workOutSums", defaults.workOutSums),
            newNoteStartsWith = stored.enum("newNoteStartsWith", NewNoteStyle.entries) ?: defaults.newNoteStartsWith,
            textSize = stored.enum("textSize", TextSize.entries) ?: defaults.textSize,
            paper = stored.enum("paper", PaperStyle.entries) ?: defaults.paper,
            trashDays = stored["trashDays"]?.toIntOrNull()?.takeIf { it >= 0 } ?: defaults.trashDays,
            confirmDelete = flag("confirmDelete", defaults.confirmDelete),
            defaultView = stored.enum("defaultView", LibraryLayout.entries) ?: defaults.defaultView,
            dynamicColor = flag("dynamicColor", defaults.dynamicColor),
            accent = stored.enum("accent", AccentSeed.entries) ?: defaults.accent,
            pureBlack = flag("pureBlack", defaults.pureBlack),
            glass = stored.enum("glass", GlassLook.entries) ?: defaults.glass,
            recentSearches = stored["recentSearches"]
                ?.split(SEARCH_SEPARATOR)
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.distinct()
                ?.take(AppSettings.MAX_RECENT_SEARCHES)
                ?: defaults.recentSearches,
            foldedFolders = stored["foldedFolders"]?.split(' ')?.filter { it.isNotEmpty() }?.mapTo(LinkedHashSet(), ::FolderId) ?: defaults.foldedFolders,
            sidebar = stored["sidebar"]?.let(SidebarLayout::parse) ?: defaults.sidebar,
            // The calendar was on trial in the dock before the dock could be changed; whoever had it there keeps it.
            dock = stored["dock"]?.let(DockLayout::parse) ?: defaults.dock.let { if ("CalendarInDock" in trials.orEmpty()) it.show(DockItem.Calendar, true) else it }
                // Whoever chose their trials before the map was on for everyone goes without it, and without its place.
                .let { if (Experiment.NoteMap in experiments) it else it.show(DockItem.Map, false) },
            haptics = flag("haptics", defaults.haptics),
            fullRate = flag("fullRate", defaults.fullRate),
            motionPace = stored.enum("motionPace", MotionPace.entries) ?: defaults.motionPace,
            lighterEffects = flag("lighterEffects", defaults.lighterEffects),
            frameMeter = flag("frameMeter", defaults.frameMeter),
            weekStart = stored.enum("weekStart", WeekStart.entries) ?: defaults.weekStart,
            timeFormat = stored.enum("timeFormat", TimeFormat.entries) ?: defaults.timeFormat,
            font = stored.enum("font", NoteFont.entries) ?: defaults.font,
            arabicFont = stored.enum("arabicFont", ArabicFont.entries),
            latinFont = stored.enum("latinFont", LatinFont.entries),
            fontEverywhere = flag("fontEverywhere", defaults.fontEverywhere),
            showNoteDate = flag("showNoteDate", defaults.showNoteDate),
            editorBar = stored["editorBar"]?.let(EditorBarLayout::parse) ?: defaults.editorBar,
            gripSide = stored.enum("gripSide", GripSide.entries) ?: defaults.gripSide,
            hideBars = flag("hideBars", defaults.hideBars),
            saveTo = stored.enum("saveTo", SaveTo.entries) ?: defaults.saveTo,
            fileNaming = stored.enum("fileNaming", FileNaming.entries) ?: defaults.fileNaming,
            askFileName = flag("askFileName", defaults.askFileName),
            saveFolder = stored["saveFolder"]?.ifEmpty { null },
            appLock = flag("appLock", defaults.appLock),
            experiments = experiments,
            sync = SyncSettings(
                provider = stored.enum("syncProvider", SyncProvider.entries) ?: defaults.sync.provider,
                automatic = flag("syncAutomatic", defaults.sync.automatic),
                unmeteredOnly = flag("syncUnmeteredOnly", defaults.sync.unmeteredOnly),
                webDavUrl = stored["webDavUrl"].orEmpty(),
                webDavUser = stored["webDavUser"].orEmpty(),
                folder = stored["syncFolder"]?.ifEmpty { null },
                driveAccount = stored["driveAccount"]?.ifEmpty { null },
                encrypted = flag("syncEncrypted", defaults.sync.encrypted),
                lastSync = stored["lastSync"]?.toLongOrNull(),
            ),
            appIcon = stored.enum("appIcon", AppIcon.entries) ?: defaults.appIcon,
            launchAnimation = flag("launchAnimation", defaults.launchAnimation),
            knowsMap = flag("knowsMap", defaults.knowsMap),
            lastBackup = stored["lastBackup"]?.toLongOrNull(),
            backups = BackupPlan(
                every = stored.enum("backupEvery", BackupRhythm.entries) ?: defaults.backups.every,
                at = stored["backupAt"]?.toIntOrNull()?.takeIf { it in 0 until 24 * 60 } ?: defaults.backups.at,
                afterChanges = stored["backupAfter"]?.toIntOrNull()?.takeIf { it >= 0 } ?: defaults.backups.afterChanges,
                keep = stored["backupKeep"]?.toIntOrNull()?.takeIf { it >= 0 } ?: defaults.backups.keep,
                folder = stored["backupFolder"]?.ifEmpty { null },
                failed = flag("backupFailed", defaults.backups.failed),
            ),
            sharing = Sharing(stored["shareUsage"]?.toBooleanStrictOrNull(), stored["shareCrashes"]?.toBooleanStrictOrNull()),
            updates = UpdatePlan(
                check = flag("updateCheck", defaults.updates.check),
                betas = stored["updateBetas"]?.toBooleanStrictOrNull(),
                byItself = flag("updateByItself", defaults.updates.byItself),
            ),
            shake = stored["shake"]?.toBooleanStrictOrNull(),
            developer = flag("developer", defaults.developer),
            welcomed = flag("welcomed", defaults.welcomed),
            hints = stored["hints"]?.split(' ')?.filterTo(LinkedHashSet()) { it.isNotEmpty() } ?: defaults.hints,
            lastHint = stored["lastHint"]?.toLongOrNull(),
            since = stored["since"]?.toLongOrNull(),
            supportAsked = flag("supportAsked", defaults.supportAsked),
            newsSeen = stored["newsSeen"]?.toLongOrNull() ?: defaults.newsSeen,
        )
    }

    private fun <E : Enum<E>> Map<String, String>.enum(key: String, entries: List<E>): E? =
        get(key)?.let { value -> entries.firstOrNull { it.name == value } }
}
