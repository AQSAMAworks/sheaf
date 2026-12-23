// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.android

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.net.toUri
import app.sheaf.core.data.AutoBackupPlace
import app.sheaf.core.data.AutoBackups
import app.sheaf.core.data.BackupShelf
import app.sheaf.core.data.backupMark
import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Makes the backup that is due. Android starts it when the time has come and the battery isn't low, also after a restart. */
class BackupJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        work = scope.launch {
            // A store that won't open says so when the app itself opens; there is nothing to do about it here.
            val open = runCatching { Notes.open(applicationContext) }.getOrNull() ?: return@launch jobFinished(params, false)
            open.autoBackups.make()
            // One that failed is tried again by Android, later each time.
            val failed = open.settings.settings.value.backups.failed
            jobFinished(params, failed)
            if (!failed) schedule(applicationContext, open.autoBackups)
        }
        return true
    }

    /** The phone needs its battery, or time is up: Android starts it again later, from the beginning. */
    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return true
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val ID = 2
        private const val FIRST_RETRY_MS = 30 * 60_000L

        /** Sets the next backup for when it is due, or none. */
        suspend fun schedule(context: Context, backups: AutoBackups) {
            // Scheduling it anew would stop the one that is running.
            if (backups.busy) return
            val jobs = context.getSystemService(JobScheduler::class.java) ?: return
            val at = backups.nextAt() ?: return jobs.cancel(ID)
            jobs.schedule(
                JobInfo.Builder(ID, ComponentName(context, BackupJob::class.java))
                    .setMinimumLatency((at - System.currentTimeMillis()).coerceAtLeast(0))
                    .setRequiresBatteryNotLow(true)
                    .setPersisted(true)
                    .setBackoffCriteria(FIRST_RETRY_MS, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                    .build(),
            )
        }
    }
}

/** Android 9 and earlier let no app write to Downloads without a storage permission, so a folder is picked there. */
internal val autoBackupPlace: AutoBackupPlace =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) AutoBackupPlace.Downloads else AutoBackupPlace.ChosenOnly

/** The phone's place for automatic backups: Sheaf's own folder in Downloads, or a folder the person picked. */
internal class DeviceShelf(private val resolver: ContentResolver, private val directory: File) : BackupShelf {
    override suspend fun mark(): String = withContext(Dispatchers.IO) { backupMark(directory) }

    override suspend fun put(folder: String?, name: String, write: suspend (OutputStream) -> Unit): Unit = withContext(Dispatchers.IO) {
        if (folder != null) {
            val parent = parentOf(folder)
            // Throws for a folder that was deleted, sits on a card that is out, or whose permission was taken back.
            fill(DocumentsContract.createDocument(resolver, parent, ZIP, name) ?: throw IOException("The folder took no file"), write) { DocumentsContract.deleteDocument(resolver, it) }
        } else {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) throw IOException("No folder was picked")
            putInDownloads(name, write)
        }
    }

    override suspend fun names(folder: String?): List<String> = withContext(Dispatchers.IO) { files(folder).map { it.first } }

    override suspend fun remove(folder: String?, name: String): Unit = withContext(Dispatchers.IO) {
        for ((_, file) in files(folder).filter { it.first == name }) {
            if (folder != null) DocumentsContract.deleteDocument(resolver, file) else resolver.delete(file, null, null)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private suspend fun putInDownloads(name: String, write: suspend (OutputStream) -> Unit) {
        val details = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, ZIP)
            put(MediaStore.MediaColumns.RELATIVE_PATH, OWN_FOLDER)
            // Hidden from other apps until it is whole.
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val file = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, details) ?: throw IOException("Downloads took no file")
        fill(file, write) { resolver.delete(it, null, null) }
        resolver.update(file, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
    }

    private suspend fun fill(file: Uri, write: suspend (OutputStream) -> Unit, delete: (Uri) -> Unit) {
        try {
            (resolver.openOutputStream(file) ?: throw IOException("The new file can't be opened")).use { write(it) }
        } catch (e: Throwable) {
            // Half a backup would look like a whole one.
            withContext(NonCancellable) { runCatching { delete(file) } }
            throw e
        }
    }

    /** The files in the folder by their names. Of what is in Downloads, Android shows an app only what it put there. */
    private fun files(folder: String?): List<Pair<String, Uri>> {
        if (folder != null) {
            val parent = parentOf(folder)
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(parent, DocumentsContract.getDocumentId(parent))
            val columns = arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            return list(children, columns) { DocumentsContract.buildDocumentUriUsingTree(parent, it) }
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return emptyList()
        val downloads = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        return list(downloads, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns._ID), "${MediaStore.MediaColumns.RELATIVE_PATH} = ?", "$OWN_FOLDER/") {
            ContentUris.withAppendedId(downloads, it.toLong())
        }
    }

    private fun list(from: Uri, columns: Array<String>, where: String? = null, vararg values: String, file: (String) -> Uri): List<Pair<String, Uri>> =
        resolver.query(from, columns, where, values.takeIf { it.isNotEmpty() }?.let { arrayOf(*it) }, null)?.use { rows ->
            buildList { while (rows.moveToNext()) add((rows.getString(0) ?: continue) to file(rows.getString(1))) }
        }.orEmpty()

    /** The folder as a document in the tree that was picked. */
    private fun parentOf(folder: String): Uri {
        val tree = folder.toUri().buildUpon().fragment(null).build()
        return DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
    }

    private companion object {
        const val ZIP = "application/zip"
        val OWN_FOLDER = "${Environment.DIRECTORY_DOWNLOADS}/Sheaf/Backups"
    }
}
