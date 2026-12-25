// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.android

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.DocumentsContract
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import app.sheaf.core.designsystem.motion.fadeIn
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.lifecycleScope
import app.sheaf.app.AppCommand
import app.sheaf.app.AppLock
import app.sheaf.app.ReminderBell
import app.sheaf.app.Reminding
import app.sheaf.app.SettingsSlots
import app.sheaf.app.SheafApp
import app.sheaf.app.appStrings
import app.sheaf.app.isDark
import app.sheaf.core.data.AutoBackups
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.SettingsRepository
import app.sheaf.core.data.exportFileNames
import app.sheaf.core.designsystem.LocalDeviceLock
import app.sheaf.core.designsystem.LocalReminders
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.designsystem.SheafTheme
import app.sheaf.core.engine.EngineException
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.AppLanguage
import app.sheaf.core.model.NoteId
import app.sheaf.core.sync.AndroidSyncPlatform
import app.sheaf.core.sync.OpenStreetMap
import app.sheaf.core.sync.SyncManager
import app.sheaf.feature.editor.ExportDelivery
import app.sheaf.feature.editor.ExportFormat
import app.sheaf.feature.editor.ExportedFile
import app.sheaf.feature.editor.Kept
import app.sheaf.feature.editor.LocalExportDelivery
import app.sheaf.feature.editor.NoteMedia
import app.sheaf.feature.editor.TakePicture
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import app.sheaf.core.designsystem.frames.LocalFrameSource
import app.sheaf.core.designsystem.frames.StartupMetrics
import app.sheaf.core.designsystem.frames.StorageSnapshot

class MainActivity : ComponentActivity() {
    /** What other apps and shortcuts sent, waiting for the app to take it. */
    private val arrivals: Arrivals by viewModels()

    private val pendingUnlock: PendingUnlock by viewModels()
    private val pendingPermission: PendingPermission by viewModels()
    private val deviceUnlock = DeviceUnlock(this) { pendingUnlock }
    private val reminders = ReminderPermission(this) { pendingPermission }
    private val frames = DeviceFrames(this)
    private val mediaPermissions = MediaPermissions(this) { pendingPermission }
    private val allowMedia: suspend (List<String>) -> Boolean = mediaPermissions::allow

    /** Picker requests in flight; they outlive this activity when it is made again while a picker is open. */
    private val picks: PendingPicks by viewModels()

    /** The note the picker or the camera was last opened for, and the camera's file. Saved, unlike [picks], for when Android ends the app behind them. */
    private var picturesFor: NoteId? = null
    private var photo: File? = null

    // Registered again by each new activity; the system hands a result to whichever is current.
    private val pickPictures = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (!picks.finishPictures(uris)) bringLate { take -> readPictures(uris, take) }
    }
    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { took ->
        if (!picks.finishPhoto(took) && took) bringLate(::readPhoto)
    }
    private val openDocuments = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { picks.finishDocuments(it) }
    private val createZip = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { picks.finishExport(it) }
    private val openZip = registerForActivityResult(ActivityResultContracts.OpenDocument()) { picks.finishBackup(it) }
    private val createPdf = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { picks.finishFile(it) }

    // A picture or a recording, saved as it came: its name says what it is.
    private val createFile = registerForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { picks.finishFile(it) }
    private val pickFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { picks.finishFolder(it) }

    private val backups by lazy {
        DeviceBackups(
            applicationContext,
            askForPlace = { name -> picks.startExport().also { createZip.launch(name) }.await() },
            // Many file apps don't know a zip when they see one, and offer it as a file of no kind.
            askForFile = { picks.startBackup().also { openZip.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }.await() },
        )
    }

    /** Where an exported note goes: the share sheet, or a file the person picks. */
    private val exportDelivery = object : ExportDelivery {
        override val canShare = true

        override suspend fun share(file: ExportedFile) = shareFile(file)

        override suspend fun save(file: ExportedFile): Boolean = saveFile(file)

        override suspend fun keep(file: ExportedFile): Kept {
            val settings = Notes.ready()?.settings?.settings?.value ?: return super.keep(file)
            val resolver = applicationContext.contentResolver
            return withContext(Dispatchers.IO) { resolver.keep(file, file.fileName(), settings) } ?: super.keep(file)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        if (StartupMetrics.processStartNanos == 0L) StartupMetrics.processStartNanos = SystemClock.elapsedRealtimeNanos()
        // First of all: the notes open on another thread (if SheafApplication hasn't started them already).
        if (Notes.ready() == null) ReceiverScope.launch { runCatching { Notes.open(applicationContext) } }
        enableEdgeToEdge()
        // Lock max refresh rate early before the first frame renders.
        askForFullRate(Notes.ready()?.settings?.settings?.value?.fullRate ?: true)
        super.onCreate(savedInstanceState)
        // After rotation or process death the intent is the old one, and it was already handled, unless the process
        // ended while it still waited behind the app lock.
        if (savedInstanceState == null || (savedInstanceState.getBoolean(STATE_WAITING) && !arrivals.kept)) take(intent)
        arrivals.kept = true
        savedInstanceState?.let {
            picturesFor = it.getString(STATE_PICTURES_FOR)?.let(::NoteId)
            photo = it.getString(STATE_PHOTO)?.let(::File)
        }
        setContent {
            // The store opens off the main thread; avoid composing a full SheafTheme while waiting so cold start
            // never builds MaterialExpressiveTheme twice. Only show the indicator if opening takes >300ms.
            val open by produceState(Notes.ready()) { value = Notes.open(applicationContext) }
            val ready = open
            if (ready == null) {
                WaitingForStore()
                return@setContent
            }
            val notes = ready.notes
            val settings = ready.settings
            val version = remember { cachedVersion(applicationContext) }
            val hasCamera = remember { cachedHasCamera(applicationContext) }
            DisposableEffect(ready) {
                ready.allow = allowMedia
                onDispose { if (ready.allow === allowMedia) ready.allow = null }
            }
            DisposableEffect(ready) {
                val picker: suspend () -> Uri? = { withContext(Dispatchers.Main) { picks.startFolder().also { pickFolder.launch(null) }.await() } }
                ready.syncFolderPicker = picker
                onDispose { if (ready.syncFolderPicker === picker) ready.syncFolderPicker = null }
            }
            // The system bars follow the app's own theme setting, not only the system's.
            val current by settings.settings.collectAsState()
            val dark = current.isDark(isSystemInDarkTheme())
            LaunchedEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                )
            }
            LaunchedEffect(current.fullRate) { askForFullRate(current.fullRate) }
            val guarded = current.appLock || deviceUnlock.lockedShown > 0
            LaunchedEffect(guarded) { hideInRecents(guarded) }
            // Once the lock's own page has taken the place of the notes, the window that [onStart] hid can show it.
            val passed = Lock.passed
            SideEffect { if (contentHidden && !passed) showContent() }
            CompositionLocalProvider(
                LocalExportDelivery provides exportDelivery,
                LocalDeviceLock provides deviceUnlock,
                LocalReminders provides reminders,
                LocalFrameSource provides frames,
            ) {
            SheafApp(
                notes = notes,
                settings = settings,
                sharedText = arrivals.sharedText,
                onSharedTextHandled = arrivals::sharedTextTaken,
                onShare = ::share,
                media = remember(ready, hasCamera) {
                    NoteMedia(
                        choosePictures = ::choosePictures,
                        photograph = if (hasCamera) ::photograph else null,
                        recorder = ready.recorder,
                        player = ready.player,
                        maps = ready.maps,
                        whereAmI = ready.whereabouts,
                    )
                },
                pickMarkdownFiles = ::pickMarkdownFiles,
                saveExport = { exportZip(it, settings) },
                commands = arrivals.taken,
                version = version,
                sync = ready.sync,
                slots = remember(ready) {
                    SettingsSlots(
                        pickSaveFolder = ::pickSaveFolder,
                        folderName = ::saveFolderName,
                        backups = backups,
                        autoBackups = autoBackupPlace,
                        backUpNow = ready::backUpNow,
                        storageInfo = ::readStorageSnapshot,
                        clearCache = ::clearAppCache,
                    )
                },
                lock = Lock,
                playLaunchAnimation = true,
            )
            }
            // Record first-frame timing and defer all non-visual background work until after the first frame draws,
            // keeping cold-start Main thread completely free.
            LaunchedEffect(ready) {
                withFrameNanos { }
                if (StartupMetrics.firstFrameMs < 0L && StartupMetrics.processStartNanos > 0L) {
                    StartupMetrics.firstFrameMs = ((SystemClock.elapsedRealtimeNanos() - StartupMetrics.processStartNanos) / 1_000_000L).coerceAtLeast(0L)
                }
                withFrameNanos { }
                ready.startBackgroundServices()
                ready.maintainOnce()
                clearOldExports()
            }
            // Each time the app comes to the front (deferred slightly off main thread on cold start).
            LifecycleStartEffect(ready) {
                lifecycleScope.launch(Dispatchers.IO) {
                    SyncJob.cancel(applicationContext)
                    ready.sync.onForeground()
                }
                onStopOrDispose { }
            }
            // Launcher icon follows the setting after first frame; LauncherIcon caches the applied value so normal starts do 0 IPCs.
            LaunchedEffect(settings) {
                withFrameNanos { }
                if (settings.loaded) settings.settings.map { it.appIcon }.distinctUntilChanged().collect { LauncherIcon.show(applicationContext, it) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        Notes.ready()?.settings?.settings?.value?.fullRate?.let { askForFullRate(it) }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) Notes.ready()?.settings?.settings?.value?.fullRate?.let { askForFullRate(it) }
    }

    override fun onStart() {
        super.onStart()
        val on = Notes.ready()?.settings?.settings?.value?.appLock == true && deviceUnlock.available
        // The window still holds what it last drew. Compose would only cover it a frame later, so it is hidden here.
        if (Lock.appeared(on, asking = deviceUnlock.asking)) hideContent() else if (deviceUnlock.lockedShown > 0) hideForAMoment()
    }

    /** Until an opened locked note has had the time to close again, if the app was away for long enough. */
    private fun hideForAMoment() {
        val content = findViewById<View>(android.R.id.content)
        // Not by its visibility, which would take the caret and the keyboard from a note left for a second.
        content.alpha = 0f
        content.postOnAnimation { content.postOnAnimation { content.alpha = 1f } }
    }

    private var contentHidden = false

    private fun hideContent() {
        contentHidden = true
        findViewById<View>(android.R.id.content).visibility = View.INVISIBLE
    }

    private fun showContent() {
        contentHidden = false
        findViewById<View>(android.R.id.content).visibility = View.VISIBLE
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_WAITING, arrivals.waiting)
        outState.putString(STATE_PICTURES_FOR, picturesFor?.value)
        outState.putString(STATE_PHOTO, photo?.path)
    }

    override fun onStop() {
        super.onStop()
        Lock.disappeared()
        // Going to the background saves what is open at once, in case the system ends the process.
        val open = Notes.ready() ?: return
        val context = applicationContext
        val leaving = !isChangingConfigurations
        // At once: by the time the saving is done, the app may be in front again.
        if (leaving) open.sync.onLeavingForeground()
        val saving = open.notes.flushAll()
        open.scope.launch {
            saving.join()
            // A reminder set just before leaving is scheduled now, not a moment later.
            open.reminding.check()
            if (leaving && open.sync.onBackground()) SyncJob.schedule(context, open.settings.settings.value.sync)
            // What was just written may be the change a backup was waiting for.
            BackupJob.schedule(context, open.autoBackups)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        take(intent)
    }

    private fun take(intent: Intent?) {
        when (intent?.action) {
            ACTION_NEW_NOTE -> arrivals.send(AppCommand.NewNote)
            ACTION_NEW_CHECKLIST -> arrivals.send(AppCommand.NewChecklist)
            ACTION_SEARCH -> arrivals.send(AppCommand.Search)
            ACTION_OPEN_NOTE -> intent.data?.schemeSpecificPart?.takeIf { it.isNotBlank() }?.let { arrivals.send(AppCommand.OpenNote(NoteId(it))) }
            Intent.ACTION_SEND -> {
                val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim().orEmpty()
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }
                if (text != null) {
                    arrivals.share(titled(text, subject))
                    return
                }
                // A Markdown or text file arrives as a stream rather than as text.
                @Suppress("DEPRECATION")
                val stream = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM) ?: return
                val resolver = applicationContext.contentResolver
                lifecycleScope.launch {
                    val bytes = withContext(Dispatchers.IO) { runCatching { resolver.readAtMost(stream, MAX_TEXT_BYTES) }.getOrNull() }
                    when {
                        bytes == null -> tooLarge()
                        bytes.isNotEmpty() -> bytes.decodeToString().takeIf { it.isNotBlank() }?.let { arrivals.share(titled(it, subject)) }
                    }
                }
            }
        }
    }

    /** A subject with no heading of its own becomes the title, the way a shared web page arrives. */
    private fun titled(text: String, subject: String): String =
        if (subject.isNotEmpty() && !text.trimStart().startsWith("# ")) "# $subject\n\n$text" else text

    /** Says a picked or shared file was too big to take in. */
    private fun tooLarge() {
        val settings = Notes.ready()?.settings?.settings?.value ?: return
        Toast.makeText(applicationContext, appStrings(settings.language, Locale.getDefault().toLanguageTag()).fileTooLarge, Toast.LENGTH_LONG).show()
    }

    private fun share(title: String, text: String) {
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, text)
            .putExtra(Intent.EXTRA_SUBJECT, title)
        startActivity(Intent.createChooser(send, title.ifBlank { null }))
    }

    /**
     * Pictures from the system photo picker, handed to [take] in the order they were chosen. The application's resolver
     * reads them, so what arrives after this activity was made again still loads (the editor waits in a scope that
     * outlives the activity).
     */
    private suspend fun choosePictures(note: NoteId, take: TakePicture) {
        picturesFor = note
        val request = picks.startPictures()
        pickPictures.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly, isOrderedSelection = true))
        readPictures(request.await(), take)
    }

    private suspend fun readPictures(uris: List<Uri>, take: TakePicture) {
        val resolver = applicationContext.contentResolver
        // One at a time: many large pictures at once would fill the memory.
        for (uri in uris) {
            val picture = withContext(Dispatchers.IO) {
                runCatching { resolver.readAtMost(uri, MAX_IMAGE_BYTES)?.let { it to (resolver.getType(uri) ?: "image/*") } }.getOrNull()
            }
            if (picture == null) tooLarge() else take(picture.first, picture.second)
        }
    }

    /** A photo from the phone's own camera app, which needs no permission of ours: it writes into a file lent to it. */
    private suspend fun photograph(note: NoteId, take: TakePicture) {
        val folder = File(cacheDir, "camera")
        val file = File(folder, "photo ${System.currentTimeMillis()}.jpg")
        withContext(Dispatchers.IO) { folder.mkdirs() }
        picturesFor = note
        photo = file
        val request = picks.startPhoto()
        try {
            takePhoto.launch(FileProvider.getUriForFile(this, "$packageName.exports", file))
        } catch (e: ActivityNotFoundException) {
            picks.finishPhoto(false)
            return
        }
        if (request.await()) readPhoto(take)
    }

    private suspend fun readPhoto(take: TakePicture) {
        val file = photo ?: return
        val bytes = withContext(Dispatchers.IO) {
            val fits = file.length() in 1..MAX_IMAGE_BYTES
            runCatching { if (fits) file.readBytes() else null }.getOrNull().also { file.delete() }
        }
        if (bytes == null) tooLarge() else take(bytes, "image/jpeg")
    }

    /**
     * Pictures for a note whose editor isn't waiting any more: Android ends an app behind the camera when the camera needs
     * the memory, and starts it again with the photo. They go to the end of that note.
     */
    private fun bringLate(ask: suspend (TakePicture) -> Unit) {
        val note = picturesFor ?: return
        lifecycleScope.launch {
            val notes = Notes.open(applicationContext).notes
            withContext(NonCancellable) {
                val hashes = ArrayList<String>()
                try {
                    ask { bytes, mimeType -> hashes += notes.putAttachment(bytes, mimeType) }
                } catch (_: EngineException) {
                    toast { it.notStored }
                }
                if (hashes.isNotEmpty()) notes.addPictures(note, hashes)
            }
        }
    }

    /**
     * The text of the Markdown files the person picks. If the screen that asked goes away while the picker is
     * open (the activity is made again), the files are imported anyway when they arrive.
     */
    private suspend fun pickMarkdownFiles(): List<String>? {
        val request = picks.startDocuments()
        openDocuments.launch(arrayOf("text/markdown", "text/x-markdown", "text/plain"))
        val uris = request.awaitOrElse { late -> importLate(late) }.takeIf { it.isNotEmpty() } ?: return null
        return readTexts(uris)
    }

    private suspend fun readTexts(uris: List<Uri>): List<String> {
        val resolver = applicationContext.contentResolver
        val texts = withContext(Dispatchers.IO) {
            uris.map { uri -> runCatching { resolver.readAtMost(uri, MAX_TEXT_BYTES)?.decodeToString() }.getOrNull() }
        }
        if (texts.any { it == null }) withContext(Dispatchers.Main) { tooLarge() }
        return texts.filterNotNull()
    }

    /** Imports files whose picker answered after the screen that asked had gone, and says how many came in. */
    private suspend fun importLate(uris: List<Uri>) {
        val open = Notes.ready() ?: return
        val ids = readTexts(uris).filter { it.isNotBlank() }.map { open.notes.importMarkdown(it) }
        if (ids.isNotEmpty()) toast { it.importedCount(ids.size) }
    }

    /**
     * Writes every note as a Markdown file into one zip wherever the person chooses. If the screen that asked goes
     * away while the picker is open, the zip is still written when the place is chosen, and a toast says so.
     */
    private suspend fun exportZip(notes: List<Pair<String, String>>, settings: SettingsRepository): Boolean {
        val strings = appStrings(settings.settings.value.language, Locale.getDefault().toLanguageTag())
        val request = picks.startExport()
        createZip.launch("${strings.appName}.zip")
        val uri = request.awaitOrElse { late ->
            if (late != null) {
                val written = writeZip(late, notes, settings)
                toast { if (written) it.exportedCount(notes.size) else it.exportFailed }
            }
        } ?: return false
        return writeZip(uri, notes, settings)
    }

    private suspend fun writeZip(uri: Uri, notes: List<Pair<String, String>>, settings: SettingsRepository): Boolean {
        val strings = appStrings(settings.settings.value.language, Locale.getDefault().toLanguageTag())
        val resolver = applicationContext.contentResolver
        return withContext(Dispatchers.IO) {
            runCatching {
                val names = exportFileNames(notes.map { it.first }, strings.untitled)
                resolver.openOutputStream(uri)?.use { stream ->
                    ZipOutputStream(stream).use { zip ->
                        notes.forEachIndexed { i, (_, markdown) ->
                            zip.putNextEntry(ZipEntry(names[i]))
                            zip.write(markdown.encodeToByteArray())
                            zip.closeEntry()
                        }
                    }
                } != null
            }.getOrDefault(false)
        }
    }

    /** [file]'s name on disk: the note's title made safe for a file name, with the format's extension. */
    private fun ExportedFile.fileName(): String {
        val strings = appStrings(Notes.ready()?.settings?.settings?.value?.language ?: AppLanguage.System, Locale.getDefault().toLanguageTag())
        return exportFileNames(listOf(title), strings.untitled).single().removeSuffix(".md") + "." + extension
    }

    /**
     * Shares an exported note through the share sheet: written to the cache (replacing the last one there) and
     * offered through the file provider, readable only by the app it goes to.
     */
    private suspend fun shareFile(file: ExportedFile) {
        val dir = exportsDir()
        val written = withContext(Dispatchers.IO) {
            dir.deleteRecursively()
            dir.mkdirs()
            File(dir, file.fileName()).apply { writeBytes(file.bytes) }
        }
        val uri = FileProvider.getUriForFile(this, "$packageName.exports", written)
        val send = Intent(Intent.ACTION_SEND)
            .setType(file.mimeType)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, file.title)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(file.title, uri)
        startActivity(Intent.createChooser(send, file.title))
    }

    /** Saves an exported note wherever the person picks. False when they cancel or it can't be written. */
    private suspend fun saveFile(file: ExportedFile): Boolean {
        val request = picks.startFile()
        (if (file.mimeType == ExportFormat.Pdf.mimeType) createPdf else createFile).launch(file.fileName())
        val uri = request.awaitOrElse { late -> if (late != null) writeTo(late, file.bytes) } ?: return false
        return writeTo(uri, file.bytes)
    }

    private suspend fun writeTo(uri: Uri, bytes: ByteArray): Boolean {
        val resolver = applicationContext.contentResolver
        return withContext(Dispatchers.IO) {
            val written = runCatching { resolver.openOutputStream(uri)?.use { it.write(bytes) } != null }.getOrDefault(false)
            // The picker made the file before anything was in it: a failed export takes it away rather than leave it empty.
            if (!written) runCatching { DocumentsContract.deleteDocument(resolver, uri) }
            written
        }
    }

    /** A folder for saved files, as the settings remember it; null when the person backs out. */
    private suspend fun pickSaveFolder(): String? {
        val request = picks.startFolder()
        pickFolder.launch(null)
        val tree = request.await() ?: return null
        return withContext(Dispatchers.IO) { applicationContext.contentResolver.takeSaveFolder(tree) }
    }

    private fun exportsDir() = File(cacheDir, "exports")

    /**
     * Removes notes exported to share earlier, so a copy doesn't linger outside the app's own store. An hour leaves
     * the app it went to time to read it, even if the system ended this one meanwhile.
     */
    private suspend fun clearOldExports() = withContext(Dispatchers.IO) {
        val before = System.currentTimeMillis() - 60 * 60 * 1000
        // This runs each time the screen is made, so what is in use now stays.
        val recording = Notes.ready()?.recorderIfReady?.file
        val leftOver = listOf("camera", DeviceVoiceRecorder.FOLDER).flatMap { File(cacheDir, it).listFiles().orEmpty().toList() } - setOfNotNull(recording)
        (exportsDir().listFiles().orEmpty().toList() + leftOver + DeviceBackups.copies(cacheDir)).filter { it.lastModified() < before }.forEach { it.delete() }
    }

    /** Storage and heap breakdown for Developer diagnostics. */
    private suspend fun readStorageSnapshot(): StorageSnapshot = withContext(Dispatchers.IO) {
        val notesDir = File(filesDir, "notes")
        val dbBytes = listOf("sheaf.db", "sheaf.db-wal", "sheaf.db-shm").sumOf { File(notesDir, it).takeIf(File::exists)?.length() ?: 0L }
        val attachmentsBytes = folderSize(File(notesDir, "attachments"))
        val cacheBytes = folderSize(cacheDir)
        val runtime = Runtime.getRuntime()
        StorageSnapshot(
            dbBytes = dbBytes,
            attachmentsBytes = attachmentsBytes,
            cacheBytes = cacheBytes,
            heapUsedBytes = (runtime.totalMemory() - runtime.freeMemory()).coerceAtLeast(0L),
            heapMaxBytes = runtime.maxMemory().coerceAtLeast(0L),
        )
    }

    /** Clears temporary caches (exports, map tiles, old camera/voice temp files) and returns freed bytes. */
    private suspend fun clearAppCache(): Long = withContext(Dispatchers.IO) {
        val recording = Notes.ready()?.recorderIfReady?.file
        var freed = 0L
        listOf("exports", "map", "camera", DeviceVoiceRecorder.FOLDER, "image_cache").forEach { name ->
            val dir = File(cacheDir, name)
            if (dir.exists()) {
                dir.walkBottomUp().forEach { file ->
                    if (file.isFile && file != recording) {
                        val size = file.length()
                        if (file.delete()) freed += size
                    }
                }
            }
        }
        DeviceBackups.copies(cacheDir).forEach { file ->
            val size = file.length()
            if (file.delete()) freed += size
        }
        freed
    }

    private fun folderSize(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.walkTopDown().forEach { if (it.isFile) total += it.length() }
        return total
    }

    /** A short message in the app's language, for work that finished after its screen went away. */
    private suspend fun toast(text: (SheafStrings) -> String) {
        val language = Notes.ready()?.settings?.settings?.value?.language ?: return
        val context = applicationContext
        withContext(Dispatchers.Main) {
            Toast.makeText(context, text(appStrings(language, Locale.getDefault().toLanguageTag())), Toast.LENGTH_LONG).show()
        }
    }

    internal companion object {
        /** A reminder's notification sends this, with the note's id as its data. */
        const val ACTION_OPEN_NOTE = "app.sheaf.action.OPEN_NOTE"

        private const val STATE_WAITING = "waiting"
        private const val STATE_PICTURES_FOR = "picturesFor"
        private const val STATE_PHOTO = "photo"

        /** The most text a shared or imported file may hold: far more than any note, short of filling memory. */
        private const val MAX_TEXT_BYTES = 5 * 1024 * 1024

        /** The largest picture taken in. */
        private const val MAX_IMAGE_BYTES = 25 * 1024 * 1024

        // The launcher shortcuts in res/xml/shortcuts.xml send these.
        private const val ACTION_NEW_NOTE = "app.sheaf.action.NEW_NOTE"
        private const val ACTION_NEW_CHECKLIST = "app.sheaf.action.NEW_CHECKLIST"
        private const val ACTION_SEARCH = "app.sheaf.action.SEARCH"

        @Volatile private var versionCache: String? = null
        @Volatile private var cameraCache: Boolean? = null

        private fun cachedVersion(context: Context): String = versionCache ?: runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty().also { versionCache = it }

        private fun cachedHasCamera(context: Context): Boolean = cameraCache ?: runCatching {
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
        }.getOrDefault(false).also { cameraCache = it }
    }
}

/**
 * Waits over the native window background with zero MaterialTheme overhead until [LOADING_DELAY_MS] passes,
 * avoiding double theme composition on fast cold starts.
 */
@Composable
private fun WaitingForStore() {
    var waiting by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(LOADING_DELAY_MS)
        waiting = true
    }
    if (!waiting) {
        Box(Modifier.fillMaxSize())
    } else {
        SheafTheme { Opening() }
    }
}

/**
 * A loading indicator in the middle of the window's own background, shown only once the notes have taken longer
 * than a moment to open, so a quick start never flashes one.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Opening() {
    val description = SheafTheme.strings.openingNotes
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AnimatedVisibility(true, enter = fadeIn()) {
            LoadingIndicator(Modifier.semantics { contentDescription = description })
        }
    }
}

/** How long the notes may take to open before the loading indicator shows. */
private const val LOADING_DELAY_MS = 300L

/** The app's lock, for the whole process: an activity made again doesn't ask again. Its clock counts sleep too. */
private val Lock = AppLock(SystemClock::elapsedRealtime)

/** Where a receiver's short work runs. */
internal val ReceiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

/** One note store for the whole process, so pending saves outlive any one screen, with its settings and sync beside it. */
internal object Notes {
    class Open(
        val notes: NoteRepository,
        val settings: SettingsRepository,
        val scope: CoroutineScope,
        private val app: Context,
        private val strings: () -> SheafStrings,
        /** Sets when the next backup is made. */
        private val planBackup: suspend (AutoBackups) -> Unit,
    ) {
        /** Asks the person for what a recording or a place needs, while there is a screen to ask on. */
        var allow: (suspend (List<String>) -> Boolean)? = null
        private val asked: suspend (List<String>) -> Boolean = { allow?.invoke(it) == true }

        @Volatile
        private var _syncFolderPicker: (suspend () -> Uri?)? = null
        var syncFolderPicker: (suspend () -> Uri?)?
            get() = _syncFolderPicker
            set(value) {
                _syncFolderPicker = value
                if (syncPlatformLazy.isInitialized()) syncPlatform.folderPicker = value
            }

        private val recorderLazy = lazy(LazyThreadSafetyMode.SYNCHRONIZED) { DeviceVoiceRecorder(app, asked) }
        val recorder: DeviceVoiceRecorder by recorderLazy
        internal val recorderIfReady: DeviceVoiceRecorder? get() = if (recorderLazy.isInitialized()) recorder else null

        val player: DeviceSoundPlayer by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { DeviceSoundPlayer(app) }
        val maps: OpenStreetMap by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { OpenStreetMap(File(app.cacheDir, "map")) }
        val whereabouts: DeviceWhereabouts by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { DeviceWhereabouts(app, asked) }

        private val syncPlatformLazy = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
            AndroidSyncPlatform(app).also { it.folderPicker = _syncFolderPicker }
        }
        val syncPlatform: AndroidSyncPlatform by syncPlatformLazy

        val autoBackups: AutoBackups by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
            AutoBackups(notes, settings, DeviceShelf(app.contentResolver, app.noBackupFilesDir), untitled = { strings().untitled })
        }

        val sync: SyncManager by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
            SyncManager(notes, settings, scope, syncPlatform)
        }

        val reminding: Reminding by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
            Reminding(notes, ReminderAlarms(app, strings), System::currentTimeMillis) { e -> Log.e("Sheaf", "Reminders weren't checked: ${e.describe()}") }
        }

        private val servicesStarted = AtomicBoolean(false)

        /** Starts reminder & backup observers off the cold-start critical path (after the first frame renders). */
        fun startBackgroundServices() {
            if (!servicesStarted.compareAndSet(false, true)) return
            scope.launch(Dispatchers.IO) { reminding.follow() }
            scope.launch(Dispatchers.IO) {
                settings.settings.map { it.backups.copy(failed = false) }.distinctUntilChanged().collect { planBackup(autoBackups) }
            }
        }

        /** Makes an automatic backup now, and goes on from there. Not cut short by leaving the settings. */
        suspend fun backUpNow() = scope.launch {
            autoBackups.make(asked = true)
            planBackup(autoBackups)
        }.join()

        fun checkReminders() {
            scope.launch { reminding.check() }
        }

        private val maintained = AtomicBoolean(false)

        /**
         * Once per process: the trash past its retention (only when the settings could be read, so a trash kept
         * forever is never purged on a guess), empty notes left behind, unused pictures. Called once the first
         * screen is up, so the note it reopens is already open and kept.
         */
        fun maintainOnce() {
            if (!maintained.compareAndSet(false, true)) return
            scope.launch { notes.startupMaintenance(settings.trashDaysAtStart) }
        }
    }

    @Volatile private var instance: Open? = null

    /** The store when it is open already (a second activity, or after rotation), else null. */
    fun ready(): Open? = instance

    /**
     * Opens the store on [Dispatchers.IO] the first time, with the first screen's notes already read, so that it shows
     * them in its first frame; at once after that. Heavy subsystems (sync, backups, voice, maps, reminders) are
     * initialized lazily so cold-start only touches SQLite and the initial note list.
     */
    suspend fun open(context: Context): Open = instance ?: withContext(Dispatchers.IO) {
        synchronized(this@Notes) {
            instance ?: run {
                val t0 = SystemClock.elapsedRealtimeNanos()
                val store = noteEngine().openStore(File(context.filesDir, "notes").path)
                val t1 = SystemClock.elapsedRealtimeNanos()
                StartupMetrics.storeOpenMs = (t1 - t0) / 1_000_000L
                // A failure in background work (a save, a query) is logged, without any note text, and the app goes on.
                val failures = CoroutineExceptionHandler { _, e -> Log.e("Sheaf", "Background work failed: ${e.describe()}") }
                val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + failures)
                val settings = SettingsRepository(store, scope, Dispatchers.IO)
                val t2 = SystemClock.elapsedRealtimeNanos()
                StartupMetrics.settingsLoadMs = (t2 - t1) / 1_000_000L
                val app = context.applicationContext
                val strings = { appStrings(settings.settings.value.language, Locale.getDefault().toLanguageTag()) }
                val notes = NoteRepository(store, scope, Dispatchers.IO, edits = Dispatchers.Main)
                // Only a head start: the screen reads what it shows itself if this fails.
                runCatching { runBlocking { notes.preload(settings.settings.value.sort) } }
                val t3 = SystemClock.elapsedRealtimeNanos()
                StartupMetrics.preloadMs = (t3 - t2) / 1_000_000L
                StartupMetrics.totalReadyMs = if (StartupMetrics.processStartNanos > 0L) {
                    (t3 - StartupMetrics.processStartNanos) / 1_000_000L
                } else {
                    (t3 - t0) / 1_000_000L
                }
                Open(notes, settings, scope, app, strings) { BackupJob.schedule(app, it) }
            }.also { instance = it }
        }
    }

    /** The failure's kind and where it happened, leaving out messages, which can quote what a note says. */
    fun Throwable.describe(): String = buildString {
        var e: Throwable? = this@describe
        while (e != null) {
            if (isNotEmpty()) append(" caused by ")
            append(e::class.java.name)
            e.stackTrace.take(6).forEach { append("\n  at ").append(it) }
            e = e.cause?.takeIf { it !== e }
        }
    }
}

/**
 * The pickers waiting for an answer, kept in the activity's ViewModel so they outlive the activity being made again
 * (rotation, a theme or language change) while a picker is open. The new activity's result callbacks finish them.
 * One of each kind at a time: asking again replaces (and cancels) the one before.
 */
internal class PendingPicks : ViewModel() {
    private var pictures: CompletableDeferred<List<Uri>>? = null
    private var photo: CompletableDeferred<Boolean>? = null
    private var documents: CompletableDeferred<List<Uri>>? = null
    private var export: CompletableDeferred<Uri?>? = null
    private var file: CompletableDeferred<Uri?>? = null

    private var folder: CompletableDeferred<Uri?>? = null

    fun startFolder(): CompletableDeferred<Uri?> = CompletableDeferred<Uri?>().also {
        folder?.cancel()
        folder = it
    }

    private var backup: CompletableDeferred<Uri?>? = null

    fun startBackup(): CompletableDeferred<Uri?> = CompletableDeferred<Uri?>().also {
        backup?.cancel()
        backup = it
    }

    fun finishBackup(uri: Uri?) {
        backup?.complete(uri)
        backup = null
    }

    fun finishFolder(uri: Uri?) {
        folder?.complete(uri)
        folder = null
    }

    fun startFile(): CompletableDeferred<Uri?> = CompletableDeferred<Uri?>().also {
        file?.cancel()
        file = it
    }

    fun finishFile(uri: Uri?) {
        file?.complete(uri)
        file = null
    }

    fun startPictures(): CompletableDeferred<List<Uri>> = CompletableDeferred<List<Uri>>().also {
        pictures?.cancel()
        pictures = it
    }

    fun startPhoto(): CompletableDeferred<Boolean> = CompletableDeferred<Boolean>().also {
        photo?.cancel()
        photo = it
    }

    fun startDocuments(): CompletableDeferred<List<Uri>> = CompletableDeferred<List<Uri>>().also {
        documents?.cancel()
        documents = it
    }

    fun startExport(): CompletableDeferred<Uri?> = CompletableDeferred<Uri?>().also {
        export?.cancel()
        export = it
    }

    /** False when nobody waits for them any more. */
    fun finishPictures(uris: List<Uri>): Boolean = (pictures?.complete(uris) == true).also { pictures = null }

    /** Whether the camera [took] one. False when nobody waits for it any more. */
    fun finishPhoto(took: Boolean): Boolean = (photo?.complete(took) == true).also { photo = null }

    fun finishDocuments(uris: List<Uri>) {
        documents?.complete(uris)
        documents = null
    }

    fun finishExport(uri: Uri?) {
        export?.complete(uri)
        export = null
    }
}

/**
 * The picker's answer. If the coroutine waiting for it is cancelled first (its screen went away), [late] gets the
 * answer instead when it comes, in the process's own scope, so what the person chose still happens.
 */
private suspend fun <T> CompletableDeferred<T>.awaitOrElse(late: suspend (T) -> Unit): T = try {
    await()
} catch (e: CancellationException) {
    val request = this
    request.invokeOnCompletion { cause ->
        if (cause == null) Notes.ready()?.scope?.launch { late(request.await()) }
    }
    throw e
}

/** The bytes behind [uri], or null when there are more than [limit], so one huge file can't use up memory. */
private fun ContentResolver.readAtMost(uri: Uri, limit: Int): ByteArray? {
    val stream = openInputStream(uri) ?: return ByteArray(0)
    return stream.use { input ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (out.size() + read > limit) return null
            out.write(buffer, 0, read)
        }
        out.toByteArray()
    }
}
