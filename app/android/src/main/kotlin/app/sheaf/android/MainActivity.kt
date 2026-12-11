// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.android

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.sheaf.app.SheafApp
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.engine.noteEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val notes = Notes.repository(applicationContext)
        setContent { SheafApp(notes) }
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
