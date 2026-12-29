// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.android

import android.app.ActivityManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.core.content.IntentCompat
import app.sheaf.core.data.AutoBackups
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.SettingsRepository
import app.sheaf.core.service.UpdateInstaller
import app.sheaf.core.service.UpdateState
import app.sheaf.core.service.Updater
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A copy from the releases page keeps itself up to date: Sheaf, and the nightly Sheaf Preview. */
internal object SelfUpdate {
    fun updater(app: Context, notes: NoteRepository, settings: SettingsRepository, backups: AutoBackups): Updater? = Updater(
        File(app.noBackupFilesDir, "updates"),
        ThisBuild,
        BuildConfig.UPDATES_URL,
        Build.SUPPORTED_ABIS.toList(),
        PackageUpdates(app) {
            // Android ends the app to put the new one in its place.
            notes.flushAll().join()
            if (settings.settings.value.backups.on) backups.make()
        },
        plan = { settings.settings.value.updates },
        mayFetch = app::freeConnection,
    )

    /** Someone is here again: whatever waits to be installed goes on waiting. */
    fun coming(app: Context) {
        app.getSystemService(JobScheduler::class.java)?.cancel(UpdateJob.ID)
    }

    /** The app went out of sight. If it stays there for a while, what is ready is installed. */
    fun leaving(app: Context) {
        if (Notes.ready()?.makers?.updater?.state?.value !is UpdateState.Ready) return
        app.getSystemService(JobScheduler::class.java)?.schedule(
            JobInfo.Builder(UpdateJob.ID, ComponentName(app, UpdateJob::class.java))
                .setMinimumLatency(TimeUnit.MINUTES.toMillis(5))
                .setRequiresBatteryNotLow(true)
                .build(),
        )
    }
}

/** Hands an APK to Android's installer, which refuses one that isn't signed as this app is. */
private class PackageUpdates(private val app: Context, private val before: suspend () -> Unit) : UpdateInstaller {
    override val silent: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    override suspend fun install(file: File): Boolean = withContext(Dispatchers.IO) {
        val installer = app.packageManager.packageInstaller
        try {
            before()
            // One that was left half-way holds on to its copy of the file.
            installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
            val wanted = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(app.packageName)
                setSize(file.length())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            installer.openSession(installer.createSession(wanted)).use { session ->
                session.openWrite("sheaf", 0, file.length()).use { out ->
                    file.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                // Android writes into it how that went, so it can't be immutable. Only this app's own receiver gets it.
                val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val told = Intent(app, UpdateReceiver::class.java).setPackage(app.packageName)
                session.commit(PendingIntent.getBroadcast(app, 0, told, PendingIntent.FLAG_UPDATE_CURRENT or mutable).intentSender)
            }
            true
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}

/** Hears from Android how an installation goes. When it works, the app has ended by then. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val updater = Notes.ready()?.makers?.updater ?: return
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_SUCCESS -> Unit
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val ask = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                // Nobody is asked anything while they aren't looking at the app.
                if (ask != null && inSight()) context.startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                updater.refused(byThePerson = true)
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> updater.refused(byThePerson = true)
            else -> updater.refused(byThePerson = false)
        }
    }
}

private fun inSight(): Boolean =
    ActivityManager.RunningAppProcessInfo().also(ActivityManager::getMyMemoryState).importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND

/** Installs what is ready, once nobody has looked at the app for a while and it isn't recording. */
class UpdateJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        work = scope.launch {
            val open = runCatching { Notes.open(applicationContext) }.getOrNull()
            if (open != null && !MainActivity.inFront && open.recorder.file == null) {
                open.makers.updater?.run {
                    lookIfDue()
                    installQuietly()
                }
            }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return false
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ID = 3
    }
}
