// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindow
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberDialogState
import app.sheaf.app.AppCommand
import app.sheaf.app.SheafApp
import app.sheaf.app.appStrings
import app.sheaf.app.exportFileNames
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.SettingsRepository
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.LibraryLayout
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.completeWith
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.withContext
import java.awt.Dimension
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.file.StandardOpenOption
import java.util.Properties
import javax.swing.JFileChooser

/** The open store's two ways in. */
private class Opened(val notes: NoteRepository, val settings: SettingsRepository)

@OptIn(ExperimentalCoroutinesApi::class)
fun main() {
    val data = dataDirectory()
    // One copy of the app at a time: a second one would hold its own copy of an open note, and its housekeeping
    // (empty notes, unused pictures) could remove what the first one has open. It says so and goes.
    val alone = holdInstanceLock(data)
    if (alone == false) return alreadyOpen()
    // A failure in background work (a save, a query) is reported, without any note text, and the app goes on.
    val failures = CoroutineExceptionHandler { _, e -> System.err.println("Sheaf: background work failed: ${e.describe()}") }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + failures)
    // The store opens (and migrates its schema, on the first start of a new version) off the main thread, while the
    // window already shows; a failure to open still ends the app, as before, when the window asks for it.
    val opening = CompletableDeferred<Opened>()
    Thread({
        opening.completeWith(
            runCatching {
                val store = noteEngine().openStore(data.resolve("notes").path)
                val settings = SettingsRepository(store = store, scope = scope, io = Dispatchers.IO)
                Opened(NoteRepository(store = store, scope = scope, io = Dispatchers.IO), settings).also { open ->
                    // Once per start: the trash past its retention (only when the settings could be read), empty
                    // notes left behind, then pictures no note uses. The desktop app never reopens a note as it
                    // starts, so nothing is open yet. Skipped when the file system can't say whether another copy
                    // of the app is running: housekeeping can wait for a start that knows.
                    val trashDays = settings.settings.value.trashDays.takeIf { settings.loaded }
                    if (alone == true) scope.launch { open.notes.startupMaintenance(trashDays) }
                }
            },
        )
    }, "sheaf-open").start()
    // Whatever ends the app (Cmd+Q on a Mac, a signal), open notes are saved first; quitting from the window
    // does it before exiting, and doing it twice is harmless.
    Runtime.getRuntime().addShutdownHook(
        Thread {
            val open = runCatching { opening.getCompleted() }.getOrNull() ?: return@Thread
            runBlocking { withTimeoutOrNull(3_000) { open.notes.closeAll() } }
        },
    )
    val commands = Channel<AppCommand>(Channel.BUFFERED)
    val windowFile = data.resolve("window.properties")

    val state = restoredWindow(windowFile)
    application {
        val open by produceState<Opened?>(null) { value = opening.await() }
        fun quit() {
            save(state, windowFile)
            open?.let { runBlocking { it.notes.closeAll() } }
            exitApplication()
        }
        Window(onCloseRequest = ::quit, title = "Sheaf", state = state) {
            window.minimumSize = Dimension(360, 480)
            val ready = open
            if (ready == null) {
                // A quiet ground in the system's light or dark while the notes open; no spinner for a moment's wait.
                SheafTheme { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {} }
                return@Window
            }
            val notes = ready.notes
            val settings = ready.settings
            val current by settings.settings.collectAsState()
            val strings = appStrings(current.language, Locale.current.toLanguageTag())
            Menus(strings, current.defaultView, onCommand = { commands.trySend(it) }, onLayout = { layout ->
                scope.launch { settings.update { it.copy(defaultView = layout) } }
            }, onQuit = ::quit)
            SheafApp(
                notes = notes,
                settings = settings,
                pickImage = { pickImage(window) },
                pickMarkdownFiles = { pickMarkdown(window, strings.importMarkdownEllipsis) },
                saveExport = { files -> exportTo(window, files, strings) },
                commands = commands.receiveAsFlow(),
                version = VERSION,
                // The menu bar below carries the shortcuts, so the app doesn't answer them a second time.
                keyShortcuts = false,
            )
        }
    }
}

private const val VERSION = "0.1.0"

/** The most text an imported file may hold: far more than any note, short of filling memory. */
private const val MAX_TEXT_BYTES = 5L * 1024 * 1024

/** The largest picture taken in. */
private const val MAX_IMAGE_BYTES = 25L * 1024 * 1024

/** A failure's kind and where it happened, leaving out messages, which can quote what a note says. */
private fun Throwable.describe(): String = buildString {
    var e: Throwable? = this@describe
    while (e != null) {
        if (isNotEmpty()) append(" caused by ")
        append(e::class.java.name)
        e.stackTrace.take(6).forEach { append("\n  at ").append(it) }
        e = e.cause?.takeIf { it !== e }
    }
}

private val mac = "mac" in System.getProperty("os.name").lowercase()

/** Ctrl on Windows and Linux, Cmd on a Mac. */
private fun command(key: Key, shift: Boolean = false) =
    if (mac) KeyShortcut(key, meta = true, shift = shift) else KeyShortcut(key, ctrl = true, shift = shift)

@Suppress("FunctionName")
@androidx.compose.runtime.Composable
private fun FrameWindowScope.Menus(
    strings: SheafStrings,
    layout: LibraryLayout,
    onCommand: (AppCommand) -> Unit,
    onLayout: (LibraryLayout) -> Unit,
    onQuit: () -> Unit,
) {
    MenuBar {
        Menu(strings.menuFile) {
            Item(strings.newNote, shortcut = command(Key.N), onClick = { onCommand(AppCommand.NewNote) })
            Item(strings.newChecklist, shortcut = command(Key.N, shift = true), onClick = { onCommand(AppCommand.NewChecklist) })
            Separator()
            Item(strings.importMarkdownEllipsis, onClick = { onCommand(AppCommand.ImportMarkdown) })
            Item(strings.exportAllEllipsis, onClick = { onCommand(AppCommand.ExportAll) })
            Separator()
            Item(strings.settings, shortcut = command(Key.Comma), onClick = { onCommand(AppCommand.Settings) })
            if (!mac) {
                Separator()
                Item(strings.quit, shortcut = command(Key.Q), onClick = onQuit)
            }
        }
        Menu(strings.menuView) {
            Item(strings.search, shortcut = command(Key.K), onClick = { onCommand(AppCommand.Search) })
            Separator()
            RadioButtonItem(strings.layoutList, selected = layout == LibraryLayout.List, onClick = { onLayout(LibraryLayout.List) })
            RadioButtonItem(strings.layoutGallery, selected = layout == LibraryLayout.Gallery, onClick = { onLayout(LibraryLayout.Gallery) })
        }
    }
}

private val imageTypes = mapOf(
    "png" to "image/png",
    "jpg" to "image/jpeg",
    "jpeg" to "image/jpeg",
    "gif" to "image/gif",
    "webp" to "image/webp",
)

/** A picture the person picks, as bytes and its MIME type. */
private suspend fun pickImage(owner: Frame): Pair<ByteArray, String>? {
    val file = chooseFiles(owner, title = null, multiple = false) { it.extension.lowercase() in imageTypes }.firstOrNull() ?: return null
    val type = imageTypes.getValue(file.extension.lowercase())
    return withContext(Dispatchers.IO) {
        runCatching { file.takeIf { it.length() <= MAX_IMAGE_BYTES }?.let { it.readBytes() to type } }.getOrNull()
    }
}

/** The text of each Markdown or plain-text file the person picks. */
private suspend fun pickMarkdown(owner: Frame, title: String): List<String>? {
    val files = chooseFiles(owner, title, multiple = true) { it.extension.lowercase() in setOf("md", "markdown", "txt") }
    if (files.isEmpty()) return null
    return withContext(Dispatchers.IO) {
        files.mapNotNull { file -> runCatching { file.takeIf { it.length() <= MAX_TEXT_BYTES }?.readText() }.getOrNull() }
    }
}

private fun chooseFiles(owner: Frame, title: String?, multiple: Boolean, accept: (File) -> Boolean): List<File> {
    val dialog = FileDialog(owner, title.orEmpty(), FileDialog.LOAD).apply {
        isMultipleMode = multiple
        setFilenameFilter { dir, name -> accept(File(dir, name)) }
    }
    dialog.isVisible = true
    return dialog.files.orEmpty().filter(accept)
}

/** Writes each note as a Markdown file into a folder the person picks. */
private suspend fun exportTo(owner: Frame, files: List<Pair<String, String>>, strings: SheafStrings): Boolean {
    val chooser = JFileChooser().apply {
        fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
        dialogTitle = strings.exportAllEllipsis
    }
    if (chooser.showSaveDialog(owner) != JFileChooser.APPROVE_OPTION) return false
    val folder = chooser.selectedFile ?: return false
    val names = exportFileNames(files.map { it.first }, strings.untitled)
    return withContext(Dispatchers.IO) {
        runCatching {
            folder.mkdirs()
            files.forEachIndexed { i, (_, markdown) -> folder.resolve(names[i]).writeText(markdown) }
        }.isSuccess
    }
}

/** The window where it was last time, if that was saved; otherwise a comfortable size in the middle. */
private fun restoredWindow(file: File): WindowState {
    val saved = runCatching { Properties().apply { file.inputStream().use(::load) } }.getOrNull()
    fun number(key: String) = saved?.getProperty(key)?.toFloatOrNull()
    val width = number("width")
    val height = number("height")
    val x = number("x")
    val y = number("y")
    return WindowState(
        placement = if (saved?.getProperty("placement") == WindowPlacement.Maximized.name) WindowPlacement.Maximized else WindowPlacement.Floating,
        position = if (x != null && y != null) WindowPosition(x.dp, y.dp) else WindowPosition.PlatformDefault,
        size = if (width != null && height != null) DpSize(width.coerceAtLeast(360f).dp, height.coerceAtLeast(480f).dp) else DpSize(1100.dp, 760.dp),
    )
}

private fun save(state: WindowState, file: File) {
    val properties = Properties()
    properties["width"] = state.size.width.value.toString()
    properties["height"] = state.size.height.value.toString()
    val position = state.position
    if (position is WindowPosition.Absolute) {
        properties["x"] = position.x.value.toString()
        properties["y"] = position.y.value.toString()
    }
    properties["placement"] = state.placement.name
    runCatching {
        file.parentFile?.mkdirs()
        file.outputStream().use { properties.store(it, null) }
    }
}

/** Where each desktop keeps an app's own data. */
/** The lock this copy of the app holds on its data directory for as long as it runs; kept so it is never let go. */
@Volatile private var instanceLock: FileLock? = null

/**
 * Takes the lock that says this copy of the app is the one using [data]: true when it got it, false when another
 * copy holds it, null when the file system can't lock files (then nobody can tell). The system lets go of it when
 * the process ends, however it ends.
 */
private fun holdInstanceLock(data: File): Boolean? = try {
    data.mkdirs()
    val channel = FileChannel.open(data.resolve("sheaf.lock").toPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE)
    val lock = channel.tryLock()
    if (lock == null) {
        channel.close()
        false
    } else {
        instanceLock = lock
        true
    }
} catch (e: IOException) {
    null
}

/** Says another copy of the app is open, in the system's language, and ends when closed. */
private fun alreadyOpen() = application {
    DialogWindow(
        onCloseRequest = ::exitApplication,
        title = "Sheaf",
        state = rememberDialogState(size = DpSize(440.dp, 240.dp)),
        resizable = false,
    ) {
        SheafTheme {
            val strings = SheafTheme.strings
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(strings.alreadyOpenTitle, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        strings.alreadyOpenBody,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = ::exitApplication) { Text(strings.close) }
                    }
                }
            }
        }
    }
}

private fun dataDirectory(): File {
    val home = File(System.getProperty("user.home"))
    val os = System.getProperty("os.name").lowercase()
    return when {
        "mac" in os -> home.resolve("Library/Application Support/Sheaf")
        "win" in os -> File(System.getenv("APPDATA") ?: home.resolve("AppData/Roaming").path).resolve("Sheaf")
        else -> File(System.getenv("XDG_DATA_HOME") ?: home.resolve(".local/share").path).resolve("sheaf")
    }
}
