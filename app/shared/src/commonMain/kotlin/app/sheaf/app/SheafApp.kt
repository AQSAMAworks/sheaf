// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.model.FolderId
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteView
import app.sheaf.feature.editor.NoteEditorScreen
import app.sheaf.feature.notes.FolderPickerDialog
import app.sheaf.feature.notes.FoldersScreen
import app.sheaf.feature.notes.NoteListScreen
import app.sheaf.feature.notes.SearchScreen
import app.sheaf.feature.notes.TrashScreen
import kotlinx.coroutines.launch

/**
 * Root of the app on every platform. [sharedText] is Markdown or plain text another app sent in: it becomes a
 * new note, which opens, and then [onSharedTextHandled] runs. [onShare] hands a note's Markdown to the
 * platform's share sheet; without it the editor offers copying only.
 */
@Composable
fun SheafApp(
    notes: NoteRepository,
    darkTheme: Boolean? = null,
    sharedText: String? = null,
    onSharedTextHandled: () -> Unit = {},
    onShare: ((title: String, text: String) -> Unit)? = null,
) {
    val content: @Composable () -> Unit = { Navigation(notes, sharedText, onSharedTextHandled, onShare) }
    if (darkTheme == null) SheafTheme(content = content) else SheafTheme(darkTheme = darkTheme, content = content)
}

/** Where the app is. Kept as strings so the back stack survives rotation and process death. */
private sealed interface Route {
    data object Home : Route
    data object Search : Route
    data object Library : Route
    data object Trash : Route
    data class Note(val id: NoteId) : Route
    data class Notes(val view: NoteView) : Route

    fun encode(): String = when (this) {
        Home -> "home"
        Search -> "search"
        Library -> "library"
        Trash -> "trash"
        is Note -> "note:${id.value}"
        is Notes -> "list:" + when (view) {
            NoteView.All -> "all"
            NoteView.Pinned -> "pinned"
            NoteView.Todos -> "todos"
            NoteView.Unfiled -> "unfiled"
            NoteView.Trash -> "trash"
            is NoteView.InFolder -> "folder:${view.id.value}"
            is NoteView.Tagged -> "tag:${view.tag}"
        }
    }

    companion object {
        fun decode(value: String): Route = when {
            value == "search" -> Search
            value == "library" -> Library
            value == "trash" -> Trash
            value.startsWith("note:") -> Note(NoteId(value.removePrefix("note:")))
            value.startsWith("list:") -> Notes(decodeView(value.removePrefix("list:")))
            else -> Home
        }

        private fun decodeView(value: String): NoteView = when {
            value == "pinned" -> NoteView.Pinned
            value == "todos" -> NoteView.Todos
            value == "unfiled" -> NoteView.Unfiled
            value == "trash" -> NoteView.Trash
            value.startsWith("folder:") -> NoteView.InFolder(FolderId(value.removePrefix("folder:")))
            value.startsWith("tag:") -> NoteView.Tagged(value.removePrefix("tag:"))
            else -> NoteView.All
        }
    }
}

@Composable
private fun Navigation(
    notes: NoteRepository,
    sharedText: String?,
    onSharedTextHandled: () -> Unit,
    onShare: ((title: String, text: String) -> Unit)?,
) {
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

    /** Swaps the screen on top for [route], as the editor's new-note button does: Back still leads to the list. */
    fun replace(route: Route) {
        stack[stack.lastIndex] = route.encode()
    }

    /**
     * Opening a note returns where it was opened on Back. A new note made inside a folder lands in that folder,
     * and one made in the pinned list starts pinned.
     */
    fun newNote(view: NoteView? = null, instead: Boolean = false) {
        scope.launch {
            val id = notes.createNote()
            when (view) {
                is NoteView.InFolder -> notes.moveNote(id, view.id)
                NoteView.Pinned -> notes.setPinned(id, true)
                else -> Unit
            }
            if (instead) replace(Route.Note(id)) else go(Route.Note(id))
        }
    }

    LaunchedEffect(sharedText) {
        if (sharedText.isNullOrBlank()) return@LaunchedEffect
        val id = notes.importMarkdown(sharedText)
        onSharedTextHandled()
        go(Route.Note(id))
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
        // A push slides the new screen in from the end edge over the old one, which drifts back a little; Back
        // runs it in reverse. Mirrored in right-to-left layouts.
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val edge = if (rtl) -1 else 1
        AnimatedContent(
            targetState = stack.size to stack.last(),
            transitionSpec = {
                val forward = targetState.first > initialState.first
                val motion = tween<IntOffset>(durationMillis = 320, easing = FastOutSlowInEasing)
                if (initialState.first == targetState.first) {
                    fadeIn(tween(160)) togetherWith fadeOut(tween(160))
                } else if (forward) {
                    (slideInHorizontally(motion) { edge * it } + fadeIn(tween(200))) togetherWith
                        slideOutHorizontally(motion) { -edge * it / 4 } + fadeOut(tween(260))
                } else {
                    (slideInHorizontally(motion) { -edge * it / 4 } + fadeIn(tween(200))) togetherWith
                        slideOutHorizontally(motion) { edge * it } + fadeOut(tween(260))
                }
            },
            label = "screens",
        ) { (_, encoded) ->
            when (val route = Route.decode(encoded)) {
                Route.Home, Route.Library -> FoldersScreen(
                    notes = notes,
                    onOpenView = { go(Route.Notes(it)) },
                    onTrash = { go(Route.Trash) },
                    onSearch = { go(Route.Search) },
                    onNew = { newNote() },
                    onImported = { go(Route.Note(it)) },
                )
                Route.Search -> SearchScreen(notes, onOpen = { go(Route.Note(it)) }, onCancel = ::back)
                Route.Trash -> TrashScreen(notes, onBack = ::back)
                is Route.Notes -> NoteListScreen(
                    notes = notes,
                    view = route.view,
                    onOpen = { go(Route.Note(it)) },
                    onBack = ::back,
                    onSearch = { go(Route.Search) },
                    onNew = { newNote(route.view) },
                )
                is Route.Note -> NoteEditorScreen(
                    notes = notes,
                    id = route.id,
                    onBack = ::back,
                    folderPicker = { current, onPick, onDismiss -> FolderPickerDialog(notes, current, onPick, onDismiss) },
                    onShare = onShare,
                    onNew = { newNote(instead = true) },
                )
            }
        }
    }
}
