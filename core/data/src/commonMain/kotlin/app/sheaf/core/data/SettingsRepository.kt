// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.data

import app.sheaf.core.engine.NoteStore
import app.sheaf.core.model.AccentSeed
import app.sheaf.core.model.AppLanguage
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.LibraryLayout
import app.sheaf.core.model.NewNoteStyle
import app.sheaf.core.model.NoteSort
import app.sheaf.core.model.PaperStyle
import app.sheaf.core.model.TextSize
import app.sheaf.core.model.ThemeMode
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

/**
 * This device's settings, kept in the note store's database (they don't sync).
 *
 * The stored settings are read once, when this is made: one small query, so the first frame can already use
 * the right theme and language. A setting that was never stored, or holds a value this version doesn't know,
 * reads as its default.
 *
 * @param scope outlives the screens; [change] runs in it.
 * @param io where disk work runs (Dispatchers.IO in the app).
 */
class SettingsRepository(
    private val store: NoteStore,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
) {
    private val state = MutableStateFlow(
        runCatching { SettingsCodec.decode(store.allSettings()) }.getOrDefault(AppSettings()),
    )
    private val writing = Mutex()

    val settings: StateFlow<AppSettings> = state.asStateFlow()

    /** Changes the settings. Collectors see the change at once; it is stored on [io]. */
    suspend fun update(transform: (AppSettings) -> AppSettings) {
        writing.withLock {
            val next = transform(state.value)
            if (next == state.value) return
            state.value = next
            withContext(io) { store.setSettings(SettingsCodec.encode(next)) }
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
            "newNoteStartsWith" to newNoteStartsWith.name,
            "textSize" to textSize.name,
            "paper" to paper.name,
            "trashDays" to trashDays.toString(),
            "confirmDelete" to confirmDelete.toString(),
            "defaultView" to defaultView.name,
            "dynamicColor" to dynamicColor.toString(),
            "accent" to accent.name,
            "pureBlack" to pureBlack.toString(),
        )
    }

    fun decode(stored: Map<String, String>): AppSettings {
        val defaults = AppSettings()
        fun flag(key: String, default: Boolean) = stored[key]?.toBooleanStrictOrNull() ?: default
        return AppSettings(
            theme = stored.enum("theme", ThemeMode.entries) ?: defaults.theme,
            language = stored.enum("language", AppLanguage.entries) ?: defaults.language,
            sort = stored.enum("sort", NoteSort.entries) ?: defaults.sort,
            groupByDate = flag("groupByDate", defaults.groupByDate),
            showPreviews = flag("showPreviews", defaults.showPreviews),
            checkedToBottom = flag("checkedToBottom", defaults.checkedToBottom),
            newNoteStartsWith = stored.enum("newNoteStartsWith", NewNoteStyle.entries) ?: defaults.newNoteStartsWith,
            textSize = stored.enum("textSize", TextSize.entries) ?: defaults.textSize,
            paper = stored.enum("paper", PaperStyle.entries) ?: defaults.paper,
            trashDays = stored["trashDays"]?.toIntOrNull()?.takeIf { it >= 0 } ?: defaults.trashDays,
            confirmDelete = flag("confirmDelete", defaults.confirmDelete),
            defaultView = stored.enum("defaultView", LibraryLayout.entries) ?: defaults.defaultView,
            dynamicColor = flag("dynamicColor", defaults.dynamicColor),
            accent = stored.enum("accent", AccentSeed.entries) ?: defaults.accent,
            pureBlack = flag("pureBlack", defaults.pureBlack),
        )
    }

    private fun <E : Enum<E>> Map<String, String>.enum(key: String, entries: List<E>): E? =
        get(key)?.let { value -> entries.firstOrNull { it.name == value } }
}
