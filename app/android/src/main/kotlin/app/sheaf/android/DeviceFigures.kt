// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.android

import android.content.Context
import android.os.Process
import android.os.SystemClock
import app.sheaf.core.designsystem.frames.AppFigures
import app.sheaf.core.designsystem.frames.AppSpace
import app.sheaf.core.designsystem.frames.OpeningTimes
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * How long the app took to open, from the start of its process. Told only of a process that was started to show the app:
 * one that a job or a reminder started had been up for a while.
 */
internal object Opened {
    @Volatile private var notes = 0L
    @Volatile private var screen = 0L
    @Volatile private var forTheScreen = false

    private fun sinceStart() = SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()

    fun screenComing() {
        if (screen == 0L && !forTheScreen) forTheScreen = sinceStart() < SCREEN_WITHIN_MS
    }

    fun notesReady() {
        notes = sinceStart()
    }

    fun screenShown() {
        if (screen == 0L) screen = sinceStart()
    }

    fun times(): OpeningTimes? = if (forTheScreen && screen > 0L && notes > 0L) OpeningTimes(notes = notes, screen = screen) else null

    private const val SCREEN_WITHIN_MS = 3_000L
}

/** What the Developer page says of the app on this device. */
internal fun deviceFigures(context: Context) = AppFigures(
    opening = Opened::times,
    space = {
        withContext(Dispatchers.IO) {
            val store = File(context.filesDir, "notes")
            val media = File(store, "attachments").bytes()
            val memory = Runtime.getRuntime()
            AppSpace(
                notes = store.bytes() - media,
                media = media,
                cache = context.cacheDir.bytes(),
                memory = memory.totalMemory() - memory.freeMemory(),
                memoryMost = memory.maxMemory(),
            )
        }
    },
    clearCache = {
        withContext(Dispatchers.IO) {
            val open = Notes.ready()
            val before = context.cacheDir.bytes()
            // The map keeps its own books, so it empties itself. What is being recorded or photographed stays.
            open?.maps?.forget()
            val recording = open?.recorder?.file
            val old = listOf("exports", "camera", DeviceVoiceRecorder.FOLDER).flatMap { File(context.cacheDir, it).listFiles().orEmpty().toList() } + DeviceBackups.copies(context.cacheDir)
            val before10Minutes = System.currentTimeMillis() - 10 * 60 * 1000
            old.filter { it != recording && it.lastModified() < before10Minutes }.forEach { it.delete() }
            (before - context.cacheDir.bytes()).coerceAtLeast(0)
        }
    },
)

private fun File.bytes(): Long = walkTopDown().filter { it.isFile }.sumOf { it.length() }
