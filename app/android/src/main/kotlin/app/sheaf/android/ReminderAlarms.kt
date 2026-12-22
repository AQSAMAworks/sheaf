// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.android

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import app.sheaf.app.ReminderBell
import app.sheaf.core.designsystem.Reminders
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSummary
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Rings reminders with alarms and notifications. One wake is set at a time, for the next reminder; when it comes, all
 * the notes are looked at again and the next one is set, so there is never an alarm to forget to cancel.
 */
internal class ReminderAlarms(private val context: Context, private val strings: () -> SheafStrings) : ReminderBell {
    private val notifications = NotificationManagerCompat.from(context)
    private val kept = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)

    override val canShow: Boolean get() = remindersAllowed(context)

    @SuppressLint("MissingPermission") // [canShow] is asked first; a permission taken away since then only hides it.
    override fun show(note: NoteSummary) {
        val s = strings()
        makeChannel()
        // A locked note's words stay in the note, its title too.
        val title = if (note.details.locked) s.reminderLockedNote else note.headline.ifBlank { s.untitled }
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java)
                .setAction(MainActivity.ACTION_OPEN_NOTE)
                // The data tells one note's intent from another's; extras alone would not.
                .setData(Uri.fromParts("sheaf-note", note.id.value, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        fun base() = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_reminder)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
        val notification = base()
            .setContentTitle(title)
            .setContentText(s.reminderBody)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setWhen(note.details.remindAt ?: System.currentTimeMillis())
            .setShowWhen(true)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(open)
            // On a lock screen set to hide private things, only that there is a reminder.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(base().setContentTitle(s.reminderBody).build())
            .build()
        runCatching { notifications.notify(note.id.value, NOTIFICATION, notification) }
    }

    override fun withdraw(id: NoteId) = notifications.cancel(id.value, NOTIFICATION)

    /**
     * Two inexact alarms for the one moment, so no permission is needed: one with a ten minute window, which is kept
     * while the phone is awake, and one that also rings in Doze, where the window isn't kept (but which alone may come
     * up to an hour late). Whichever is first does the work and the other finds nothing left. An exact alarm would
     * need a special permission that is off by default, for minutes that a note's reminder can spare.
     */
    override fun wakeAt(at: Long?) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val awake = wake(1)
        val dozing = wake(2)
        if (at == null) {
            alarms.cancel(awake)
            alarms.cancel(dozing)
        } else {
            alarms.setWindow(AlarmManager.RTC_WAKEUP, at, WINDOW_MS, awake)
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, dozing)
        }
    }

    private fun wake(request: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        request,
        Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_DUE),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    override fun load(): String = kept.getString(KEY, null).orEmpty()

    // Written at once: this may run in a receiver, after which the process can end.
    override fun save(records: String) = kept.edit(commit = true) { putString(KEY, records) }

    /** Made again each time, which only renames it when the app's language has changed. */
    private fun makeChannel() {
        val s = strings()
        notifications.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_HIGH)
                .setName(s.reminderChannel)
                .setDescription(s.reminderChannelHint)
                .build(),
        )
    }

    companion object {
        const val CHANNEL = "reminders"
        private const val NOTIFICATION = 1
        private const val KEY = "records"
        private const val WINDOW_MS = 10 * 60 * 1000L
    }
}

private fun remindersAllowed(context: Context): Boolean {
    val manager = NotificationManagerCompat.from(context)
    // The channel exists from the first reminder on; until then only the app's own switch counts.
    return manager.areNotificationsEnabled() &&
        manager.getNotificationChannelCompat(ReminderAlarms.CHANNEL)?.importance != NotificationManagerCompat.IMPORTANCE_NONE
}

/**
 * Wakes for a due reminder, and after what loses or shifts alarms: a restart, a new version of the app, a change of the
 * clock or the time zone.
 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in Actions) return
        val app = context.applicationContext
        val result = goAsync()
        ReceiverScope.launch {
            try {
                withTimeoutOrNull(LIMIT_MS) { Notes.open(app).reminding.check() }
            } catch (e: Exception) {
                Log.e("Sheaf", "Reminders weren't checked: ${e::class.java.name}")
            } finally {
                result.finish()
            }
        }
    }

    internal companion object {
        const val ACTION_DUE = "app.sheaf.action.REMINDER_DUE"

        /** Short of the ten seconds the system allows. */
        private const val LIMIT_MS = 8_000L

        private val Actions = setOf(
            ACTION_DUE,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
        )
    }
}

/** The question for the notification permission, which outlives the activity being made again under it. */
internal class PendingPermission : ViewModel() {
    private var request: CompletableDeferred<Unit>? = null

    fun start(): CompletableDeferred<Unit> = request ?: CompletableDeferred<Unit>().also { request = it }

    fun finish() {
        request?.complete(Unit)
        request = null
    }

    override fun onCleared() = finish()
}

/** Asks for notifications when a reminder first needs them. Made with its activity, as [DeviceUnlock] is. */
internal class ReminderPermission(private val activity: ComponentActivity, private val pending: () -> PendingPermission) : Reminders {
    private val ask = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { pending().finish() }

    override val available = true

    override val allowed: Boolean get() = remindersAllowed(activity)

    override suspend fun allow(): Boolean {
        if (allowed) return true
        // Before Android 13 there is no question to ask, only the system's switch.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        if (ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            val answer = pending().start()
            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            answer.await()
        }
        // One that waited for this can ring now.
        if (allowed) Notes.ready()?.checkReminders()
        return allowed
    }

    override fun openSettings() {
        val page = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName)
        runCatching { activity.startActivity(page) }
    }
}
