// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.desktop

import androidx.compose.animation.AnimatedVisibility
import app.sheaf.core.designsystem.motion.fadeIn
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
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
import app.sheaf.app.Reminding
import app.sheaf.app.SettingsSlots
import app.sheaf.app.SheafApp
import app.sheaf.app.appStrings
import app.sheaf.app.downloadsFolder
import app.sheaf.app.isDark
import app.sheaf.app.keepFile
import app.sheaf.core.data.AutoBackupPlace
import app.sheaf.core.data.AutoBackups
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.SettingsRepository
import app.sheaf.core.data.exportFileNames
import app.sheaf.core.designsystem.LocalReminders
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.designsystem.rememberAppIconPainter
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.AppIcon
import app.sheaf.core.model.AppLanguage
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.LibraryLayout
import app.sheaf.core.model.ThemeMode
import app.sheaf.core.sync.OpenStreetMap
import app.sheaf.core.sync.SyncManager
import app.sheaf.feature.editor.DesktopSoundPlayer
import app.sheaf.feature.editor.DesktopVoiceRecorder
import app.sheaf.feature.editor.ExportDelivery
import app.sheaf.feature.editor.ExportedFile
import app.sheaf.feature.editor.Kept
import app.sheaf.feature.editor.LocalExportDelivery
import app.sheaf.feature.editor.NoteMedia
import app.sheaf.feature.editor.TakePicture
import app.sheaf.feature.editor.keepRecordings
import app.sheaf.core.designsystem.frames.AppFigures
import app.sheaf.core.designsystem.frames.AppSpace
import java.awt.Dimension
import java.awt.FileDialog
import java.awt.Frame
import java.awt.Taskbar
import java.io.File
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.util.Properties
import javax.swing.JFileChooser
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.completeWith
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import app.sheaf.core.designsystem.frames.LocalFrameSource
import app.sheaf.core.designsystem.frames.ClockFrames

/** The open store's ways in, and sync over them. */
private class Opened(val notes: NoteRepository, val settings: SettingsRepository, val sync: SyncManager, val backups: AutoBackups)

@OptIn(ExperimentalCoroutinesApi::class)
fun main() {
    val data = dataDirectory()
    // One copy of the app at a time: a second one would hold its own copy of an open note, and its housekeeping
    // (empty notes, unused pictures) could remove what the first one has open. It says so and goes.
    val alone = holdInstanceLock(data)
    // The language, theme and icon last chosen, read without the store (which the other copy holds open).
    val appearanceFile = data.resolve("appearance.properties")
    val appearance = readAppearance(appearanceFile)
    if (alone == false) return alreadyOpen(appearance)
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
                val notes = NoteRepository(store = store, scope = scope, io = Dispatchers.IO, edits = Dispatchers.Main)
                // Only a head start, so the window's first look has the notes in it: the list reads them itself if this fails.
                runCatching { runBlocking { notes.preload(settings.settings.value.sort) } }
                val backups = AutoBackups(notes, settings, DesktopShelf(data) { downloadsFolder().resolve("Sheaf/Backups") }) {
                    appStrings(settings.settings.value.language, Locale.current.toLanguageTag()).untitled
                }
                Opened(notes, settings, SyncManager(notes, settings, scope, syncPlatform(data, settings)), backups).also { open ->
                    // Once per start: the trash past its retention (only when the settings could be read), empty
                    // notes left behind, then pictures no note uses. The desktop app never reopens a note as it
                    // starts, so nothing is open yet. Skipped when the file system can't say whether another copy
                    // of the app is running: housekeeping can wait for a start that knows.
                    if (alone == true) scope.launch { open.notes.startupMaintenance(settings.trashDaysAtStart) }
                    // Backups are made while the app runs; one that came due while it was closed is made as it opens.
                    scope.launch { backups.follow() }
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

    val recorder = DesktopVoiceRecorder()
    val state = restoredWindow(windowFile)
    application {
        val open by produceState<Opened?>(null) { value = opening.await() }
        val leaving = rememberCoroutineScope()
        fun quit() {
            save(state, windowFile)
            // Out of sight at once; what was just written still goes to the other devices if that takes a moment.
            Frame.getFrames().forEach { it.isVisible = false }
            leaving.launch {
                // What is being recorded goes into its note first.
                withTimeoutOrNull(KEEP_RECORDING_MS) { keepRecordings() }
                open?.let { runBlocking { it.notes.closeAll(); withTimeoutOrNull(QUIT_SYNC_MS) { it.sync.runInBackground() } } }
                exitApplication()
            }
        }
        // The window wears the icon picked in settings, and the last one picked until they are open.
        val icon by produceState(appearance.icon, open) { open?.settings?.settings?.collect { value = it.appIcon } }
        val iconPainter = rememberAppIconPainter(icon, corner = ICON_CORNER)
        LaunchedEffect(iconPainter) { showInDock(iconPainter) }
        Window(onCloseRequest = ::quit, title = "Sheaf", state = state, icon = iconPainter) {
            window.minimumSize = Dimension(360, 480)
            val ready = open
            if (ready == null) {
                // The app's last look while the notes open: a quiet ground, and a loading indicator only if it takes
                // more than a moment.
                SheafTheme(darkTheme = appearance.isDark(isSystemInDarkTheme()), strings = appearance.strings()) { Opening() }
                return@Window
            }
            val notes = ready.notes
            val settings = ready.settings
            val current by settings.settings.collectAsState()
            val strings = appStrings(current.language, Locale.current.toLanguageTag())
            // Kept beside the lock whenever it changes, for the next start and for a second copy of the app.
            LaunchedEffect(current.language, current.theme, current.appIcon) {
                if (settings.loaded) withContext(Dispatchers.IO) { writeAppearance(appearanceFile, Appearance(current.language, current.theme, current.appIcon)) }
            }
            Menus(strings, current.defaultView, onCommand = { commands.trySend(it) }, onLayout = { layout ->
                scope.launch { settings.update { it.copy(defaultView = layout) } }
            }, onQuit = ::quit)
            SyncWithFocus(ready.sync, scope)
            // An exported note (a PDF or a picture) is saved where the person picks; the desktop has no share sheet.
            val delivery = remember(window, strings) {
                object : ExportDelivery {
                    override val canShare = false

                    override suspend fun share(file: ExportedFile) = Unit

                    override suspend fun save(file: ExportedFile): Boolean = saveFile(window, file, strings)

                    override suspend fun keep(file: ExportedFile): Kept {
                        val chosen = settings.settings.value
                        return withContext(Dispatchers.IO) { keepFile(file, fileName(file, strings), chosen, downloadsFolder()) } ?: super.keep(file)
                    }
                }
            }
            // Reminders ring while the app runs; one that came while it was closed shows as it opens.
            val bell = remember { DesktopBell(data.resolve("reminders"), { appStrings(settings.settings.value.language, Locale.current.toLanguageTag()) }, scope) }
            bell.onOpen = { id ->
                state.isMinimized = false
                window.toFront()
                commands.trySend(AppCommand.OpenNote(id))
            }
            LaunchedEffect(ready) {
                bell.ring(Reminding(notes, bell, System::currentTimeMillis) { e -> System.err.println("Sheaf: reminders weren't checked: ${e.describe()}") })
            }
            val media = remember(window) {
                NoteMedia(
                    choosePictures = { _, take -> choosePictures(window, take) },
                    recorder = recorder,
                    player = DesktopSoundPlayer(),
                    maps = OpenStreetMap(data.resolve("map")),
                )
            }
            val clock = rememberCoroutineScope()
            val frames = remember(window) {
                ClockFrames(
                    clock,
                    // 0 where the system doesn't say.
                    refreshRate = { window.graphicsConfiguration?.device?.displayMode?.refreshRate?.takeIf { it > 0 }?.toFloat() ?: 60f },
                    device = listOf("device" to "${System.getProperty("os.name")} ${System.getProperty("os.version")}, ${System.getProperty("os.arch")}"),
                )
            }
            CompositionLocalProvider(LocalExportDelivery provides delivery, LocalReminders provides bell, LocalFrameSource provides frames) {
            SheafApp(
                notes = notes,
                settings = settings,
                media = media,
                pickMarkdownFiles = { pickMarkdown(window, strings.importMarkdownEllipsis) },
                saveExport = { files -> exportTo(window, files, strings) },
                commands = commands.receiveAsFlow(),
                version = VERSION,
                // The menu bar below carries the shortcuts, so the app doesn't answer them a second time.
                keyShortcuts = false,
                sync = ready.sync,
                slots = remember(window, strings) { SettingsSlots(pickSaveFolder = { pickSaveFolder(window, strings.chooseFolder) }, backups = DesktopBackups(window, strings), autoBackups = AutoBackupPlace.Downloads, backUpNow = { ready.backups.make(asked = true) }, figures = desktopFigures(data)) },
                playLaunchAnimation = true,
            )
            }
        }
    }
}

/** What the Developer page says of the app on this computer. Nothing here is a cache but the map, which looks after itself. */
private fun desktopFigures(data: File) = AppFigures(
    space = {
        withContext(Dispatchers.IO) {
            fun size(of: File) = of.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            val map = size(data.resolve("map"))
            val media = data.walkTopDown().filter { it.isDirectory && it.name == "attachments" }.sumOf(::size)
            val memory = Runtime.getRuntime()
            AppSpace(notes = size(data) - media - map, media = media, cache = map, memory = memory.totalMemory() - memory.freeMemory(), memoryMost = memory.maxMemory())
        }
    },
)

private const val VERSION = "0.1.0"

/** How round the app's icon is on the desktop, as a share of its side. */
private const val ICON_CORNER = 0.24f

/** Puts [icon] in the Dock on a Mac, which shows no window icons; other systems take the window's. */
private fun showInDock(icon: Painter) {
    runCatching {
        if (!Taskbar.isTaskbarSupported()) return
        val taskbar = Taskbar.getTaskbar()
        if (taskbar.isSupported(Taskbar.Feature.ICON_IMAGE)) {
            taskbar.iconImage = icon.toAwtImage(Density(1f), LayoutDirection.Ltr, Size(512f, 512f))
        }
    }.onFailure { System.err.println("Sheaf: the Dock icon could not be changed: ${it.describe()}") }
}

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
            Item(strings.backUpEllipsis, onClick = { onCommand(AppCommand.BackUp) })
            Item(strings.restoreBackupEllipsis, onClick = { onCommand(AppCommand.RestoreBackup) })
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

/** The pictures the person picks, handed to [take] one after another. */
private suspend fun choosePictures(owner: Frame, take: TakePicture) {
    for (file in chooseFiles(owner, title = null, multiple = true) { it.extension.lowercase() in imageTypes }) {
        val bytes = withContext(Dispatchers.IO) { runCatching { file.takeIf { it.length() <= MAX_IMAGE_BYTES }?.readBytes() }.getOrNull() }
        if (bytes != null) take(bytes, imageTypes.getValue(file.extension.lowercase()))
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

internal fun chooseFiles(owner: Frame, title: String?, multiple: Boolean, accept: (File) -> Boolean): List<File> {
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

/** [file]'s name on disk: its title made safe, with the format's extension. */
private fun fileName(file: ExportedFile, strings: SheafStrings) =
    exportFileNames(listOf(file.title), strings.untitled).single().removeSuffix(".md") + "." + file.extension

/** A folder for saved files; null when the person backs out. */
private fun pickSaveFolder(owner: Frame, title: String): String? {
    val chooser = JFileChooser().apply {
        fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
        dialogTitle = title
    }
    return if (chooser.showOpenDialog(owner) == JFileChooser.APPROVE_OPTION) chooser.selectedFile?.path else null
}

/** Saves one exported note where the person picks, named after its title. False when they cancel or it fails. */
private suspend fun saveFile(owner: Frame, file: ExportedFile, strings: SheafStrings): Boolean {
    val extension = "." + file.extension
    val dialog = FileDialog(owner, strings.exportNote, FileDialog.SAVE).apply {
        this.file = fileName(file, strings)
    }
    dialog.isVisible = true
    val name = dialog.file ?: return false
    val target = File(dialog.directory, if (name.lowercase().endsWith(extension)) name else name + extension)
    return withContext(Dispatchers.IO) { runCatching { target.writeBytes(file.bytes) }.isSuccess }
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

/** Says another copy of the app is open, in the language and theme chosen in the app, and ends when closed. */
private fun alreadyOpen(appearance: Appearance) = application {
    DialogWindow(
        onCloseRequest = ::exitApplication,
        title = "Sheaf",
        icon = rememberAppIconPainter(appearance.icon, corner = ICON_CORNER),
        state = rememberDialogState(size = DpSize(440.dp, 240.dp)),
        resizable = false,
    ) {
        SheafTheme(darkTheme = appearance.isDark(isSystemInDarkTheme()), strings = appearance.strings()) {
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

/**
 * The language, theme and icon chosen in the app, kept in a small file beside the lock: a second copy of the app can't
 * open the store the first one holds, and the first start's window shows before the store opens.
 */
private class Appearance(
    val language: AppLanguage = AppLanguage.System,
    val theme: ThemeMode = ThemeMode.System,
    val icon: AppIcon = AppIcon.Sheaf,
) {
    @androidx.compose.runtime.Composable
    fun strings(): SheafStrings = appStrings(language, Locale.current.toLanguageTag())

    fun isDark(systemDark: Boolean): Boolean = AppSettings(theme = theme).isDark(systemDark)
}

/** The saved [Appearance], or the system's own when there is none yet or it can't be read. */
private fun readAppearance(file: File): Appearance {
    val saved = runCatching { Properties().apply { file.inputStream().use(::load) } }.getOrNull() ?: return Appearance()
    val language = AppLanguage.entries.firstOrNull { it.name == saved.getProperty("language") } ?: AppLanguage.System
    val theme = ThemeMode.entries.firstOrNull { it.name == saved.getProperty("theme") } ?: ThemeMode.System
    val icon = AppIcon.entries.firstOrNull { it.name == saved.getProperty("icon") } ?: AppIcon.Sheaf
    return Appearance(language, theme, icon)
}

/** Saves [appearance], whole or not at all: written beside the file, then moved over it. */
private fun writeAppearance(file: File, appearance: Appearance) {
    val properties = Properties()
    properties["language"] = appearance.language.name
    properties["theme"] = appearance.theme.name
    properties["icon"] = appearance.icon.name
    runCatching {
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, "${file.name}.tmp")
        temp.outputStream().use { properties.store(it, null) }
        try {
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (e: AtomicMoveNotSupportedException) {
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}

/** The window's ground while the notes open; a loading indicator shows only once the wait is long enough to notice. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@androidx.compose.runtime.Composable
private fun Opening() {
    var waiting by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(LOADING_DELAY_MS)
        waiting = true
    }
    val description = SheafTheme.strings.openingNotes
    Surface(Modifier.fillMaxSize(), color = SheafTheme.extras.ground) {
        Box(contentAlignment = Alignment.Center) {
            AnimatedVisibility(waiting, enter = fadeIn()) {
                LoadingIndicator(Modifier.semantics { contentDescription = description })
            }
        }
    }
}

/** How long the notes may take to open before a loading indicator shows, so a quick start never flashes one. */
private const val LOADING_DELAY_MS = 300L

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
