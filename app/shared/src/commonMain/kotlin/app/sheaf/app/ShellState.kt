// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteView
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Which list the notes pane shows, in a form that survives process death. */
@Serializable
sealed interface ViewKey {
    @Serializable @SerialName("all")
    data object All : ViewKey

    @Serializable @SerialName("pinned")
    data object Pinned : ViewKey

    @Serializable @SerialName("todos")
    data object Todos : ViewKey

    @Serializable @SerialName("unfiled")
    data object Unfiled : ViewKey

    @Serializable @SerialName("pictures")
    data object Pictures : ViewKey

    @Serializable @SerialName("calendar")
    data object Calendar : ViewKey

    @Serializable @SerialName("trash")
    data object Trash : ViewKey

    @Serializable @SerialName("folder")
    data class Folder(val id: String) : ViewKey

    @Serializable @SerialName("tag")
    data class Tag(val tag: String) : ViewKey

    fun toView(): NoteView = when (this) {
        All -> NoteView.All
        Pinned -> NoteView.Pinned
        Todos -> NoteView.Todos
        Unfiled -> NoteView.Unfiled
        Pictures -> NoteView.Pictures
        Calendar -> NoteView.Calendar
        Trash -> NoteView.Trash
        is Folder -> NoteView.InFolder(FolderId(id))
        is Tag -> NoteView.Tagged(tag)
    }

    companion object {
        fun of(view: NoteView): ViewKey = when (view) {
            NoteView.All -> All
            NoteView.Pinned -> Pinned
            NoteView.Todos -> Todos
            NoteView.Unfiled -> Unfiled
            NoteView.Pictures -> Pictures
            NoteView.Calendar -> Calendar
            NoteView.Trash -> Trash
            is NoteView.InFolder -> Folder(view.id.value)
            is NoteView.Tagged -> Tag(view.tag)
        }
    }
}

/** What the detail pane (or, on a phone, the pushed screen) shows. */
@Serializable
sealed interface DetailKey {
    /** Names the entry for its ViewModel scope; one per open note. */
    val key: String

    /** [trail] holds the notes whose links led to this one, the first one first; Back returns through them. */
    @Serializable @SerialName("note")
    data class Note(val id: String, val trail: List<String> = emptyList()) : DetailKey {
        override val key: String get() = "note:$id"
    }

    @Serializable @SerialName("settings")
    data object Settings : DetailKey {
        override val key: String get() = "settings"
    }

    /** Manage folders: every folder, to order, nest, colour, rename or delete. */
    @Serializable @SerialName("folders")
    data object Folders : DetailKey {
        override val key: String get() = "folders"
    }

    /** A message to the makers: [thread], or with null the one being written. [from] is the note it was begun over, to go back to. */
    @Serializable @SerialName("feedback")
    data class Feedback(val thread: String? = null, val from: String? = null) : DetailKey {
        override val key: String get() = "feedback:${thread.orEmpty()}"
    }
}

/**
 * Where the app is: one list, and at most one thing beside it or on top of it. A note is never open twice,
 * because there is only one detail.
 */
@Serializable
data class ShellRoute(
    val view: ViewKey = ViewKey.All,
    val detail: DetailKey? = null,
    /** The page open in [DetailKey.Settings], by name; null for its hub. */
    val settingsPage: String? = null,
    /** The map of the notes is open over the list, which is found under it as it was. */
    val map: Boolean = false,
) {
    val openNote: NoteId? get() = (detail as? DetailKey.Note)?.id?.let(::NoteId)

    fun encode(): String = json.encodeToString(serializer(), this)

    /** Opens [id], replacing whatever detail was showing. */
    fun open(id: NoteId): ShellRoute = copy(detail = DetailKey.Note(id.value), settingsPage = null)

    /** Opens settings at their hub. */
    fun openSettings(): ShellRoute = copy(detail = DetailKey.Settings, settingsPage = null)

    /** Whether Back goes from a settings page to the hub. */
    val inSettingsPage: Boolean get() = detail == DetailKey.Settings && settingsPage != null

    /** Opens a message to the makers over whatever is there; a settings page or a note is what it goes back to. */
    fun writeFeedback(thread: String? = null): ShellRoute {
        val from = (detail as? DetailKey.Feedback)?.from ?: (detail as? DetailKey.Note)?.id
        val page = settingsPage.takeIf { detail == DetailKey.Settings || detail is DetailKey.Feedback }
        return copy(detail = DetailKey.Feedback(thread, from), settingsPage = page)
    }

    /** Opens [id] from a link in the open note, which Back then returns to. */
    fun follow(id: NoteId): ShellRoute {
        val from = detail as? DetailKey.Note ?: return open(id)
        if (from.id == id.value) return this
        return copy(detail = DetailKey.Note(id.value, (from.trail + from.id).takeLast(TRAIL_MAX)))
    }

    /** Whether Back goes to the note whose link led to this one. */
    val followed: Boolean get() = (detail as? DetailKey.Note)?.trail.orEmpty().isNotEmpty()

    /**
     * Shows [view]. With two panes an open note stays open beside the new list; on a phone the list comes back
     * to the front.
     */
    fun show(view: NoteView, twoPane: Boolean): ShellRoute =
        ShellRoute(ViewKey.of(view), detail = detail.takeIf { twoPane && it is DetailKey.Note })

    /**
     * One step back: the note whose link led to this one, what a message to the makers was begun over, or the settings hub from one of its pages, else close the
     * detail, else close the map, else return to All notes; null when there is nowhere left to go.
     */
    fun back(): ShellRoute? = when {
        detail is DetailKey.Note && followed -> copy(detail = DetailKey.Note(detail.trail.last(), detail.trail.dropLast(1)))
        detail is DetailKey.Feedback && settingsPage != null -> copy(detail = DetailKey.Settings)
        detail is DetailKey.Feedback && detail.from != null -> copy(detail = DetailKey.Note(detail.from))
        inSettingsPage -> copy(settingsPage = null)
        detail != null -> copy(detail = null, settingsPage = null)
        map -> copy(map = false)
        view != ViewKey.All -> copy(view = ViewKey.All)
        else -> null
    }

    companion object {
        /** How many followed notes Back remembers. */
        private const val TRAIL_MAX = 20

        private val json = Json { ignoreUnknownKeys = true }

        /** Reads [encode]'s output; anything unreadable is the start: All notes, nothing open. */
        fun decode(value: String): ShellRoute = runCatching { json.decodeFromString(serializer(), value) }.getOrDefault(ShellRoute())

        val Saver: Saver<ShellRoute, String> = Saver(save = { it.encode() }, restore = { decode(it) })
    }
}

/** How the window is split, by its width. */
enum class ShellLayout {
    /** A phone (under 600dp): the list, with notes and settings pushed over it, and the drawer as a sheet. */
    Compact,

    /**
     * A tablet or a narrow desktop window (600 to 1200dp): a navigation rail, then the list and the note side by
     * side. The rail's Folders opens the drawer as a sheet.
     */
    Medium,

    /** A wide tablet or desktop (1200dp and up): the drawer always open, then the list, then the note. */
    Expanded,
    ;

    /** Whether the list and the note sit side by side. */
    val twoPane: Boolean get() = this != Compact

    companion object {
        /** Where the rail gives way to the always-open drawer. */
        val ExpandedFrom: Dp = 1200.dp

        fun of(width: Dp): ShellLayout = when {
            width < 600.dp -> Compact
            width < ExpandedFrom -> Medium
            else -> Expanded
        }
    }
}

/** The collapsed wide navigation rail's width, for sharing the rest of a medium window. */
internal val RailWidth: Dp = 96.dp

/** The always-open drawer's width in an expanded window. */
internal val PermanentDrawerWidth: Dp = 280.dp

/**
 * The list's width beside the note in a [window] of [width]: under half of what the rail or the drawer leaves,
 * growing with the window between a floor and a ceiling, so a wide window gives the list real room instead of
 * leaving a vast empty note pane. Null on a phone, where the list takes the whole width.
 */
fun listPaneWidth(window: ShellLayout, width: Dp): Dp? = when (window) {
    ShellLayout.Compact -> null
    ShellLayout.Medium -> ((width - RailWidth) * 0.45f).coerceIn(320.dp, 380.dp)
    ShellLayout.Expanded -> ((width - PermanentDrawerWidth) * 0.42f).coerceIn(360.dp, 480.dp)
}

/** A drawer that slides over the window: at most 360dp, and always 56dp short of the edge, so the scrim shows to tap. */
fun modalDrawerWidth(width: Dp): Dp = minOf(360.dp, width - 56.dp)

/** What Back does first. Each step happens alone; the next press goes on to the next one. */
enum class BackStep { CloseMenu, ClearSelection, CloseSearch, CloseDrawer, CloseOverMap, ForgetOnMap, Navigate, None }

/**
 * [menuOpen] is the new-note button's menu; [overMap] says the map's own search or options are open, and in sight;
 * [chosenOnMap] that the card of a note is, which goes before the map does.
 */
fun backStep(
    drawerOpen: Boolean,
    selecting: Boolean,
    searching: Boolean,
    route: ShellRoute,
    menuOpen: Boolean = false,
    overMap: Boolean = false,
    chosenOnMap: Boolean = false,
): BackStep = when {
    drawerOpen -> BackStep.CloseDrawer
    menuOpen -> BackStep.CloseMenu
    overMap -> BackStep.CloseOverMap
    selecting -> BackStep.ClearSelection
    searching && route.detail == null -> BackStep.CloseSearch
    chosenOnMap && route.map && route.detail == null -> BackStep.ForgetOnMap
    route.back() != null -> BackStep.Navigate
    searching -> BackStep.CloseSearch
    else -> BackStep.None
}

/** What Esc does first on a keyboard. */
enum class EscapeStep { CloseDrawer, CloseMenu, LeaveField, CloseSearch, ClearSelection, CloseOverMap, ForgetOnMap, CloseDetail, None }

/**
 * Esc closes the nearest thing: an open drawer or the new-note menu (dialogs and menus close themselves first),
 * then leaves a text field in the note, then closes search, then drops the picked notes. With one pane it then
 * goes back from the note; with two panes it goes back only to a note whose link was followed or to the settings hub,
 * and never closes the note beside the list. Over the map it closes what is open there ([overMap]), then the note beside
 * it, then lets go of the note [chosenOnMap], and then closes the map.
 */
fun escapeStep(
    drawerOpen: Boolean,
    editingField: Boolean,
    searching: Boolean,
    selecting: Boolean,
    route: ShellRoute,
    layout: ShellLayout,
    menuOpen: Boolean = false,
    overMap: Boolean = false,
    chosenOnMap: Boolean = false,
): EscapeStep = when {
    drawerOpen -> EscapeStep.CloseDrawer
    menuOpen -> EscapeStep.CloseMenu
    editingField -> EscapeStep.LeaveField
    overMap -> EscapeStep.CloseOverMap
    searching -> EscapeStep.CloseSearch
    selecting -> EscapeStep.ClearSelection
    (route.detail != null && (!layout.twoPane || route.map)) || route.followed || route.inSettingsPage || route.detail is DetailKey.Feedback -> EscapeStep.CloseDetail
    route.map && chosenOnMap -> EscapeStep.ForgetOnMap
    route.map -> EscapeStep.CloseDetail
    else -> EscapeStep.None
}

/**
 * Which detail entry holds the keyboard focus, so Esc knows a text field in it is being edited. An entry that
 * loses focus or leaves the screen (closed, replaced, or gone with a change of layout) lets it go; only the entry
 * that is showing counts.
 */
class DetailFocus {
    var holder: String? = null
        private set

    fun changed(key: String, focused: Boolean) {
        if (focused) holder = key else if (holder == key) holder = null
    }

    fun left(key: String) {
        if (holder == key) holder = null
    }

    fun editing(showing: String?): Boolean = holder != null && holder == showing
}
