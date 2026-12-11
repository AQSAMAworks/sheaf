// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.NoteId
import app.sheaf.feature.editor.NoteEditorScreen
import app.sheaf.feature.notes.HomeScreen
import app.sheaf.feature.notes.LibraryScreen
import app.sheaf.feature.notes.SearchScreen
import app.sheaf.feature.notes.TrashScreen
import kotlinx.coroutines.launch

/** Root of the app on every platform. */
@Composable
fun SheafApp(notes: NoteRepository, darkTheme: Boolean? = null) {
    if (darkTheme == null) SheafTheme { Navigation(notes) } else SheafTheme(darkTheme = darkTheme) { Navigation(notes) }
}

/** Where the app is. Kept as strings so the back stack survives rotation and process death. */
private sealed interface Route {
    data object Home : Route
    data object Search : Route
    data object Library : Route
    data object Trash : Route
    data class Note(val id: NoteId) : Route

    fun encode(): String = when (this) {
        Home -> "home"
        Search -> "search"
        Library -> "library"
        Trash -> "trash"
        is Note -> "note:${id.value}"
    }

    companion object {
        fun decode(value: String): Route = when {
            value == "search" -> Search
            value == "library" -> Library
            value == "trash" -> Trash
            value.startsWith("note:") -> Note(NoteId(value.removePrefix("note:")))
            else -> Home
        }
    }
}

@Composable
private fun Navigation(notes: NoteRepository) {
    val stack: SnapshotStateList<String> = rememberSaveable(
        saver = listSaver(save = { it.toList() }, restore = { it.toMutableStateList() }),
    ) { listOf(Route.Home.encode()).toMutableStateList() }
    val scope = rememberCoroutineScope()

    fun go(route: Route) {
        stack.add(route.encode())
    }

    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    /** Opening a note from search or the library returns there on Back; a new note goes back home. */
    fun newNote() {
        scope.launch {
            val id = notes.createNote()
            go(Route.Note(id))
        }
    }

    BackHandler(enabled = stack.size > 1, onBack = ::back)

    Box(
        Modifier
            .fillMaxSize()
            .background(SheafTheme.colors.background)
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyUp && event.key == Key.Escape && stack.size > 1) {
                    back()
                    true
                } else {
                    false
                }
            },
    ) {
        when (val route = Route.decode(stack.last())) {
            Route.Home -> HomeScreen(
                notes = notes,
                onOpen = { go(Route.Note(it)) },
                onNew = ::newNote,
                onSearch = { go(Route.Search) },
                onLibrary = { go(Route.Library) },
            )
            Route.Search -> SearchScreen(notes, onOpen = { go(Route.Note(it)) }, onCancel = ::back)
            Route.Library -> LibraryScreen(
                notes = notes,
                onAllNotes = {
                    stack.clear()
                    stack.add(Route.Home.encode())
                },
                onTrash = { go(Route.Trash) },
                onBack = ::back,
            )
            Route.Trash -> TrashScreen(notes, onBack = ::back)
            is Route.Note -> NoteEditorScreen(notes, route.id, onBack = ::back)
        }
    }
}
