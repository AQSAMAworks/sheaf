// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.desktop

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import app.sheaf.app.AppCommand
import app.sheaf.app.SheafApp
import app.sheaf.app.appStrings
import app.sheaf.app.exportFileNames
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.SettingsRepository
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.LibraryLayout
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
import java.util.Properties
import javax.swing.JFileChooser

fun main() {
    val data = dataDirectory()
    val store = noteEngine().openStore(data.resolve("notes").path)
    // A failure in background work (a save, a query) is reported, without any note text, and the app goes on.
    val failures = CoroutineExceptionHandler { _, e -> System.err.println("Sheaf: background work failed: ${e.describe()}") }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + failures)
    val notes = NoteRepository(store = store, scope = scope, io = Dispatchers.IO)
    val settings = SettingsRepository(store = store, scope = scope, io = Dispatchers.IO)
    // Once per start: the trash past its retention, then pictures no note uses.
    scope.launch { notes.startupMaintenance(settings.settings.value.trashDays) }
    // Whatever ends the app (Cmd+Q on a Mac, a signal), open notes are saved first; quitting from the window
    // does it before exiting, and doing it twice is harmless.
    Runtime.getRuntime().addShutdownHook(Thread { runBlocking { withTimeoutOrNull(3_000) { notes.closeAll() } } })
    val commands = Channel<AppCommand>(Channel.BUFFERED)
    val windowFile = data.resolve("window.properties")

    val state = restoredWindow(windowFile)
    application {
        Window(
            onCloseRequest = {
                save(state, windowFile)
                runBlocking { notes.closeAll() }
                exitApplication()
            },
            title = "Sheaf",
            state = state,
        ) {
            window.minimumSize = Dimension(360, 480)
            val current by settings.settings.collectAsState()
            val strings = appStrings(current.language, Locale.current.toLanguageTag())
            Menus(strings, current.defaultView, onCommand = { commands.trySend(it) }, onLayout = { layout ->
                scope.launch { settings.update { it.copy(defaultView = layout) } }
            }, onQuit = {
                save(state, windowFile)
                runBlocking { notes.closeAll() }
                exitApplication()
            })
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
    return withContext(Dispatchers.IO) { runCatching { file.readBytes() to type }.getOrNull() }
}

/** The text of each Markdown or plain-text file the person picks. */
private suspend fun pickMarkdown(owner: Frame, title: String): List<String>? {
    val files = chooseFiles(owner, title, multiple = true) { it.extension.lowercase() in setOf("md", "markdown", "txt") }
    if (files.isEmpty()) return null
    return withContext(Dispatchers.IO) { files.mapNotNull { runCatching { it.readText() }.getOrNull() } }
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
private fun dataDirectory(): File {
    val home = File(System.getProperty("user.home"))
    val os = System.getProperty("os.name").lowercase()
    return when {
        "mac" in os -> home.resolve("Library/Application Support/Sheaf")
        "win" in os -> File(System.getenv("APPDATA") ?: home.resolve("AppData/Roaming").path).resolve("Sheaf")
        else -> File(System.getenv("XDG_DATA_HOME") ?: home.resolve(".local/share").path).resolve("sheaf")
    }
}
