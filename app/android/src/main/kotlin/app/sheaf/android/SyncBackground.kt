// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.android

import android.app.Activity
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import app.sheaf.core.model.SyncProvider
import app.sheaf.core.model.SyncSettings
import app.sheaf.core.sync.RedirectBrowser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Sends what was written just before the app left the screen. Android runs it once there is a connection it may use. */
class SyncJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        work = scope.launch {
            // A store that won't open says so when the app itself opens; there is nothing to do about it here.
            val done = runCatching { Notes.open(applicationContext).sync.runInBackground() }.getOrDefault(true)
            jobFinished(params, !done)
        }
        return true
    }

    /** The connection went, or time is up: Android asks again later, and the sync goes on from where it was. */
    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        Notes.ready()?.sync?.stopInBackground()
        return true
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val ID = 1
        private const val FIRST_RETRY_MS = 60_000L

        fun schedule(context: Context, sync: SyncSettings) {
            val network = when {
                sync.provider == SyncProvider.Folder -> JobInfo.NETWORK_TYPE_NONE
                sync.unmeteredOnly -> JobInfo.NETWORK_TYPE_UNMETERED
                else -> JobInfo.NETWORK_TYPE_ANY
            }
            val job = JobInfo.Builder(ID, ComponentName(context, SyncJob::class.java))
                .setRequiredNetworkType(network)
                // As soon as that is so. A job has to have some condition, and a folder has no other.
                .setMinimumLatency(0)
                .setBackoffCriteria(FIRST_RETRY_MS, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .build()
            context.getSystemService(JobScheduler::class.java)?.schedule(job)
        }

        fun cancel(context: Context) {
            context.getSystemService(JobScheduler::class.java)?.cancel(ID)
        }
    }
}

/**
 * Where the browser comes back to after signing in to Google. Any app can open it, so it does nothing but hand the
 * address on (which counts only if it answers the question just asked) and bring Sheaf to the front.
 */
class SignInActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent?.dataString?.let(RedirectBrowser::arrived)
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
    }
}
