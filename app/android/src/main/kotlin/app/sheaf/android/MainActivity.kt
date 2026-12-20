// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.android

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import app.sheaf.app.AppCommand
import app.sheaf.app.SheafApp
import app.sheaf.app.appStrings
import app.sheaf.app.exportFileNames
import app.sheaf.app.isDark
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.SettingsRepository
import app.sheaf.core.engine.noteEngine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class MainActivity : ComponentActivity() {
    /** Text another app shared in, waiting to become a note. */
    private var sharedText by mutableStateOf<String?>(null)

    /** Launcher shortcuts, waiting for the app to take them; buffered so a cold start doesn't lose one. */
    private val commands = Channel<AppCommand>(Channel.BUFFERED)

    private var pendingImage: CompletableDeferred<Uri?>? = null
    private var pendingDocuments: CompletableDeferred<List<Uri>>? = null
    private var pendingExport: CompletableDeferred<Uri?>? = null

    private val pickVisualMedia = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { pendingImage?.complete(it) }
    private val openDocuments = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { pendingDocuments?.complete(it) }
    private val createZip = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { pendingExport?.complete(it) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // After rotation or process death the intent is the old one; it was already handled.
        if (savedInstanceState == null) take(intent)
        val version = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull().orEmpty()
        setContent {
            // The store opens (and migrates its schema, on the first start of a new version) off the main thread;
            // until then the window's own background shows, which matches the app's surface.
            val open by produceState(Notes.ready()) { value = Notes.open(applicationContext) }
            val ready = open ?: return@setContent
            val notes = ready.notes
            val settings = ready.settings
            // The system bars follow the app's own theme setting, not only the system's.
            val current by settings.settings.collectAsState()
            val dark = current.isDark(isSystemInDarkTheme())
            LaunchedEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                )
            }
            SheafApp(
                notes = notes,
                settings = settings,
                sharedText = sharedText,
                onSharedTextHandled = { sharedText = null },
                onShare = ::share,
                pickImage = ::pickImage,
                pickMarkdownFiles = ::pickMarkdownFiles,
                saveExport = { exportZip(it, settings) },
                commands = commands.receiveAsFlow(),
                version = version,
            )
        }
    }

    override fun onStop() {
        super.onStop()
        // Going to the background saves what is open at once, in case the system ends the process.
        Notes.ready()?.notes?.flushAll()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        take(intent)
    }

    private fun take(intent: Intent?) {
        when (intent?.action) {
            ACTION_NEW_NOTE -> commands.trySend(AppCommand.NewNote)
            ACTION_NEW_CHECKLIST -> commands.trySend(AppCommand.NewChecklist)
            ACTION_SEARCH -> commands.trySend(AppCommand.Search)
            Intent.ACTION_SEND -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() } ?: return
                val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim().orEmpty()
                // A subject with no heading of its own becomes the title, the way a shared web page arrives.
                sharedText = if (subject.isNotEmpty() && !text.trimStart().startsWith("# ")) "# $subject\n\n$text" else text
            }
        }
    }

    private fun share(title: String, text: String) {
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, text)
            .putExtra(Intent.EXTRA_SUBJECT, title)
        startActivity(Intent.createChooser(send, title.ifBlank { null }))
    }

    /** A picture from the system photo picker, as bytes and MIME type; null when the person backs out. */
    private suspend fun pickImage(): Pair<ByteArray, String>? {
        val result = CompletableDeferred<Uri?>().also { pendingImage = it }
        pickVisualMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        val uri = result.await() ?: return null
        return withContext(Dispatchers.IO) {
            val type = contentResolver.getType(uri) ?: "image/*"
            contentResolver.openInputStream(uri)?.use { it.readBytes() }?.let { it to type }
        }
    }

    /** The text of the Markdown files the person picks. */
    private suspend fun pickMarkdownFiles(): List<String>? {
        val result = CompletableDeferred<List<Uri>>().also { pendingDocuments = it }
        openDocuments.launch(arrayOf("text/markdown", "text/x-markdown", "text/plain"))
        val uris = result.await().takeIf { it.isNotEmpty() } ?: return null
        return withContext(Dispatchers.IO) {
            uris.mapNotNull { uri -> contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }
        }
    }

    /** Writes every note as a Markdown file into one zip wherever the person chooses. */
    private suspend fun exportZip(notes: List<Pair<String, String>>, settings: SettingsRepository): Boolean {
        val strings = appStrings(settings.settings.value.language, Locale.getDefault().toLanguageTag())
        val result = CompletableDeferred<Uri?>().also { pendingExport = it }
        createZip.launch("${strings.appName}.zip")
        val uri = result.await() ?: return false
        return withContext(Dispatchers.IO) {
            runCatching {
                val names = exportFileNames(notes.map { it.first }, strings.untitled)
                contentResolver.openOutputStream(uri)?.use { stream ->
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

    private companion object {
        // The launcher shortcuts in res/xml/shortcuts.xml send these.
        const val ACTION_NEW_NOTE = "app.sheaf.action.NEW_NOTE"
        const val ACTION_NEW_CHECKLIST = "app.sheaf.action.NEW_CHECKLIST"
        const val ACTION_SEARCH = "app.sheaf.action.SEARCH"
    }
}

/** One note store for the whole process, so pending saves outlive any one screen, and its settings beside it. */
private object Notes {
    class Open(val notes: NoteRepository, val settings: SettingsRepository)

    @Volatile private var instance: Open? = null

    /** The store when it is open already (a second activity, or after rotation), else null. */
    fun ready(): Open? = instance

    /** Opens the store on [Dispatchers.IO] the first time; at once after that. */
    suspend fun open(context: Context): Open = instance ?: withContext(Dispatchers.IO) {
        synchronized(this@Notes) {
            instance ?: run {
                val store = noteEngine().openStore(File(context.filesDir, "notes").path)
                // A failure in background work (a save, a query) is logged, without any note text, and the app goes on.
                val failures = CoroutineExceptionHandler { _, e -> Log.e("Sheaf", "Background work failed: ${e.describe()}") }
                val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + failures)
                val settings = SettingsRepository(store, scope, Dispatchers.IO)
                Open(NoteRepository(store, scope, Dispatchers.IO), settings).also { open ->
                    // Once per process: the trash past its retention, then pictures no note uses.
                    scope.launch { open.notes.startupMaintenance(settings.settings.value.trashDays) }
                }
            }.also { instance = it }
        }
    }

    /** The failure's kind and where it happened, leaving out messages, which can quote what a note says. */
    private fun Throwable.describe(): String = buildString {
        var e: Throwable? = this@describe
        while (e != null) {
            if (isNotEmpty()) append(" caused by ")
            append(e::class.java.name)
            e.stackTrace.take(6).forEach { append("\n  at ").append(it) }
            e = e.cause?.takeIf { it !== e }
        }
    }
}
