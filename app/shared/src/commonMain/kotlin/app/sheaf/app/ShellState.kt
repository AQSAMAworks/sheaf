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

    @Serializable @SerialName("note")
    data class Note(val id: String) : DetailKey {
        override val key: String get() = "note:$id"
    }

    @Serializable @SerialName("settings")
    data object Settings : DetailKey {
        override val key: String get() = "settings"
    }
}

/**
 * Where the app is: one list, and at most one thing beside it or on top of it. A note is never open twice,
 * because there is only one detail.
 */
@Serializable
data class ShellRoute(val view: ViewKey = ViewKey.All, val detail: DetailKey? = null) {
    val openNote: NoteId? get() = (detail as? DetailKey.Note)?.id?.let(::NoteId)

    fun encode(): String = json.encodeToString(serializer(), this)

    /** Opens [id], replacing whatever detail was showing. */
    fun open(id: NoteId): ShellRoute = copy(detail = DetailKey.Note(id.value))

    /**
     * Shows [view]. With two panes an open note stays open beside the new list; on a phone the list comes back
     * to the front.
     */
    fun show(view: NoteView, twoPane: Boolean): ShellRoute =
        ShellRoute(ViewKey.of(view), detail = detail.takeIf { twoPane && it is DetailKey.Note })

    /** One step back: close the detail, else return to All notes; null when there is nowhere left to go. */
    fun back(): ShellRoute? = when {
        detail != null -> copy(detail = null)
        view != ViewKey.All -> copy(view = ViewKey.All)
        else -> null
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /** Reads [encode]'s output; anything unreadable is the start: All notes, nothing open. */
        fun decode(value: String): ShellRoute = runCatching { json.decodeFromString(serializer(), value) }.getOrDefault(ShellRoute())

        val Saver: Saver<ShellRoute, String> = Saver(save = { it.encode() }, restore = { decode(it) })
    }
}

/** How the window is split, by its width. */
enum class ShellLayout {
    /** A phone: the list, with notes and settings pushed over it, and the drawer as a sheet. */
    Compact,

    /** A small tablet or a narrow window: list and note side by side, the drawer as a sheet. */
    TwoPane,

    /** A tablet or desktop: the drawer always open, then the list, then the note. */
    ThreePane,
    ;

    val twoPane: Boolean get() = this != Compact

    companion object {
        fun of(width: Dp): ShellLayout = when {
            width < 600.dp -> Compact
            width < 1000.dp -> TwoPane
            else -> ThreePane
        }
    }
}

/** What Back does first. Each step happens alone; the next press goes on to the next one. */
enum class BackStep { ClearSelection, CloseSearch, CloseDrawer, Navigate, None }

fun backStep(drawerOpen: Boolean, selecting: Boolean, searching: Boolean, route: ShellRoute): BackStep = when {
    drawerOpen -> BackStep.CloseDrawer
    selecting -> BackStep.ClearSelection
    searching && route.detail == null -> BackStep.CloseSearch
    route.back() != null -> BackStep.Navigate
    searching -> BackStep.CloseSearch
    else -> BackStep.None
}

/** What Esc does first on a keyboard. */
enum class EscapeStep { CloseDrawer, LeaveField, CloseSearch, ClearSelection, CloseDetail, None }

/**
 * Esc closes the nearest thing: an open drawer (dialogs and menus close themselves first), then leaves a text
 * field in the note, then closes search, then drops the picked notes. With one pane it then goes back from the
 * note; with two panes it never closes the note beside the list.
 */
fun escapeStep(drawerOpen: Boolean, editingField: Boolean, searching: Boolean, selecting: Boolean, route: ShellRoute, layout: ShellLayout): EscapeStep = when {
    drawerOpen -> EscapeStep.CloseDrawer
    editingField -> EscapeStep.LeaveField
    searching -> EscapeStep.CloseSearch
    selecting -> EscapeStep.ClearSelection
    route.detail != null && !layout.twoPane -> EscapeStep.CloseDetail
    else -> EscapeStep.None
}
