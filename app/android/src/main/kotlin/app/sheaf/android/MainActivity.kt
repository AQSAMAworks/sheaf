// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.android

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.sheaf.app.SheafApp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.engine.noteEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

class MainActivity : ComponentActivity() {
    /** Text another app shared in, waiting to become a note. */
    private var sharedText by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // After rotation or process death the intent is the old one; its text was already imported.
        if (savedInstanceState == null) take(intent)
        val notes = Notes.repository(applicationContext)
        setContent {
            SheafApp(
                notes = notes,
                sharedText = sharedText,
                onSharedTextHandled = { sharedText = null },
                onShare = ::share,
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        take(intent)
    }

    private fun take(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() } ?: return
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim().orEmpty()
        // A subject with no heading of its own becomes the title, the way a shared web page arrives.
        sharedText = if (subject.isNotEmpty() && !text.trimStart().startsWith("# ")) "# $subject\n\n$text" else text
    }

    private fun share(title: String, text: String) {
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, text)
            .putExtra(Intent.EXTRA_SUBJECT, title)
        startActivity(Intent.createChooser(send, title.ifBlank { null }))
    }
}

/** One note store for the whole process, so pending saves outlive any one screen. */
private object Notes {
    @Volatile private var instance: NoteRepository? = null

    fun repository(context: Context): NoteRepository = instance ?: synchronized(this) {
        instance ?: NoteRepository(
            store = noteEngine().openStore(File(context.filesDir, "notes").path),
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            io = Dispatchers.IO,
        ).also { instance = it }
    }
}
