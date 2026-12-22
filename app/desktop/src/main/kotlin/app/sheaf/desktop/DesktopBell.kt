// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.desktop

import app.sheaf.app.ReminderBell
import app.sheaf.app.Reminding
import app.sheaf.core.designsystem.Reminders
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.image.BufferedImage
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Reminders on a computer, while the app runs: each system's own notifications through the smallest thing that reaches
 * them. Linux has `notify-send`, a Mac has `osascript`, and Windows shows what a tray icon says. Java's tray is no use
 * for the first two: GNOME has none, and a Mac's shows nothing.
 *
 * @param file where what has been shown is remembered.
 */
internal class DesktopBell(private val file: File, private val strings: () -> SheafStrings, private val scope: CoroutineScope) : ReminderBell, Reminders {
    /** Opens a note whose notification was clicked, where the system tells of a click. */
    @Volatile var onOpen: (NoteId) -> Unit = {}

    @Volatile private var next: Long? = null

    private val os = System.getProperty("os.name").lowercase()

    override val available: Boolean = when {
        "mac" in os -> true
        "win" in os -> SystemTray.isSupported()
        else -> System.getenv("PATH").orEmpty().split(File.pathSeparator).any { File(it, "notify-send").canExecute() }
    }

    // A computer asks nothing first; what the person silenced in the system stays their choice.
    override val allowed get() = available
    override val canShow get() = available

    override suspend fun allow() = available

    override fun openSettings() = Unit

    /** Follows the notes and wakes for each reminder. It looks at the clock, because a delay stands still in sleep. */
    suspend fun ring(reminding: Reminding) = coroutineScope {
        launch(Dispatchers.Default) { reminding.follow() }
        launch(Dispatchers.Default) {
            while (true) {
                delay(LOOK_EVERY_MS)
                if (next?.let { it <= System.currentTimeMillis() } == true) reminding.check()
            }
        }
    }

    override fun wakeAt(at: Long?) {
        next = at
    }

    override fun show(note: NoteSummary) {
        val s = strings()
        // A locked note's words stay in the note, its title too.
        val title = if (note.details.locked) s.reminderLockedNote else note.headline.ifBlank { s.untitled }
        scope.launch(Dispatchers.IO) {
            runCatching {
                when {
                    "mac" in os -> run("osascript", "-e", MAC_SCRIPT, title, s.reminderBody)
                    "win" in os -> tray(title, s.reminderBody) { onOpen(note.id) }
                    else -> notifySend(title, s, note.id)
                }
            }.onFailure { System.err.println("Sheaf: a reminder couldn't be shown: ${it::class.java.name}") }
        }
    }

    /** Waits for the click, which newer versions of `notify-send` report; an older one is asked again without it. */
    private suspend fun notifySend(title: String, s: SheafStrings, id: NoteId) {
        val plain = arrayOf("notify-send", "--app-name=${s.appName}", "--category=reminder")
        // The words come last, after `--`, so a title that starts with a dash is still a title.
        val (code, said) = run(*plain, "--action=default=${s.reminderOpen}", "--", title, s.reminderBody)
        if (code != 0) run(*plain, "--", title, s.reminderBody) else if (said.trim() == "default") onOpen(id)
    }

    /** Runs a command to its end. The words are its arguments, never part of a script, so a title can't run anything. */
    private suspend fun run(vararg command: String): Pair<Int, String> {
        val process = ProcessBuilder(*command).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        return try {
            runInterruptible { process.inputStream.bufferedReader().readText().let { process.waitFor() to it } }
        } finally {
            process.destroy()
        }
    }

    private suspend fun tray(title: String, body: String, onClick: () -> Unit) {
        val icon = TrayIcon(BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), title)
        icon.addActionListener { onClick() }
        SystemTray.getSystemTray().add(icon)
        try {
            icon.displayMessage(title, body, TrayIcon.MessageType.INFO)
            delay(TimeUnit.SECONDS.toMillis(30))
        } finally {
            SystemTray.getSystemTray().remove(icon)
        }
    }

    /** What the system has already shown is the person's to clear. */
    override fun withdraw(id: NoteId) = Unit

    override fun load(): String = runCatching { file.readText() }.getOrDefault("")

    override fun save(records: String) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(records)
        }
    }

    private companion object {
        const val LOOK_EVERY_MS = 15_000L
        const val MAC_SCRIPT = "on run argv\ndisplay notification (item 2 of argv) with title (item 1 of argv)\nend run"
    }
}
