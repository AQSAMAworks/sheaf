// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.sync

import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.SettingsRepository
import app.sheaf.core.model.SyncProvider
import app.sheaf.core.model.SyncSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Dispatcher
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.security.SecureRandom
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Decides when to sync, and tells the screens how it goes. One sync runs at a time.
 *
 * By itself (when the person left that on) it syncs as the app comes to the front, some seconds after edits settle,
 * now and then while the app stays open, and as it goes to the background. After a failure it waits, longer each
 * time; a failure only the person can mend (a wrong password) is not tried again until they do something, since
 * servers lock out whoever keeps trying.
 *
 * @param scope outlives the screens.
 */
class SyncManager internal constructor(
    private val notes: NoteRepository,
    private val settings: SettingsRepository,
    private val scope: CoroutineScope,
    private val platform: SyncPlatform,
    private val now: () -> Long,
    private val timing: Timing,
    private val driveHosts: DriveHosts,
) : SyncControls {
    constructor(notes: NoteRepository, settings: SettingsRepository, scope: CoroutineScope, platform: SyncPlatform) :
        this(notes, settings, scope, platform, System::currentTimeMillis, Timing(), DriveHosts())

    internal class Timing(
        /** How long after the last edit a sync starts. */
        val settle: Duration = 20.seconds,
        /** Coming back to the app sooner than this after a sync doesn't start another. */
        val fresh: Duration = 1.minutes,
        /** How often to look for other devices' changes while the app stays in front. */
        val look: Duration = 15.minutes,
        val firstRetry: Duration = 1.minutes,
        val longestRetry: Duration = 1.hours,
    )

    // By itself OkHttp asks one host for five things at once, which would hold Drive back.
    private val http by lazy { syncHttpClient().newBuilder().dispatcher(Dispatcher().apply { maxRequestsPerHost = 16 }).build() }
    private val place get() = settings.settings.value.sync

    private val _state = MutableStateFlow<SyncState>(if (place.provider.on) SyncState.Idle(place.lastSync) else SyncState.Off)
    override val state: StateFlow<SyncState> = _state.asStateFlow()

    override val driveAvailable: Boolean get() = platform.driveClient != null
    override val knowsMetered: Boolean get() = platform.knowsMetered

    /** Held by a running sync, and by a change of place, which must not happen under one. */
    private val turn = Mutex()

    @Volatile private var running: Job? = null
    private var retry: Job? = null
    private var failures = 0

    /** A failure only the person can mend is outstanding. */
    @Volatile private var stuck = false
    private var inFront: Job? = null

    /** Whether the app is in front now, whatever is still being done about its having left. */
    @Volatile private var front = false

    /** Whether a sync has brought the news since the app started, and the trash was cleared of what is due. */
    @Volatile private var purged = false

    init {
        scope.launch {
            // The value now is no change; what was unsent before is picked up as the app comes to the front.
            notes.changes.drop(1).collectLatest {
                delay(timing.settle)
                // On its own: the next edit restarts this wait, and must not end a sync that has begun.
                if (mayRunAlone()) scope.launch { if (pending()) runAlone() }
            }
        }
    }

    /** The app came to the front. */
    fun onForeground() {
        front = true
        inFront?.cancel()
        inFront = scope.launch {
            if (place.lastSync.let { it == null || now() - it !in 0..timing.fresh.inWholeMilliseconds } || pending()) runAlone(evenTooSoon = true)
            while (true) {
                delay(timing.look)
                runAlone()
            }
        }
    }

    /** The app is leaving the front: said at once, before [onBackground], which may take its time. */
    fun onLeavingForeground() {
        front = false
        inFront?.cancel()
    }

    /**
     * After [onLeavingForeground]. Returns whether something is left to send; the caller decides how, since a phone may
     * stop the app at any moment. False when the app is in front again by now.
     */
    suspend fun onBackground(): Boolean {
        if (front || !place.automatic || !place.provider.on || stuck) return false
        notes.flushAll().join()
        return pending() && !front
    }

    /** One sync nobody asked for, for a background job or an app about to quit. False when it is worth trying again later. */
    suspend fun runInBackground(): Boolean {
        if (mayRunAlone() && pending()) runAlone(evenTooSoon = true)
        return (state.value as? SyncState.Failed)?.problem?.passes != true
    }

    override fun syncNow() {
        if (running?.isActive == true) return
        retry?.cancel()
        stuck = false
        scope.launch { run(asked = true) }
    }

    override fun stop() {
        running?.cancel()
    }

    /** The system ended the background job. A sync the person can see in the app goes on. */
    fun stopInBackground() {
        if (!front) stop()
    }

    private fun mayRunAlone(): Boolean = place.provider.on && place.automatic && !stuck &&
        (place.provider == SyncProvider.Folder || platform.mayUseNetwork(place.unmeteredOnly))

    private suspend fun runAlone(evenTooSoon: Boolean = false) {
        if (!mayRunAlone() || (retry?.isActive == true && !evenTooSoon)) return
        run(asked = false)
    }

    /** Whether this device has changes the place doesn't. */
    private suspend fun pending(): Boolean {
        if (!place.provider.on) return false
        return try {
            engine(NoStorage).pending()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Can't tell: a sync will say what is wrong.
            true
        }
    }

    /** Syncs, or waits for the sync already going on. It lives in [scope]: whoever asked may go away meanwhile. */
    private suspend fun run(asked: Boolean) {
        val sync = synchronized(turn) {
            running?.takeIf { it.isActive } ?: scope.launch(start = CoroutineStart.LAZY) { turn.withLock { sync(asked) } }.also {
                // Known before it starts, or a stop just as it does would end the one before it.
                running = it
                it.start()
            }
        }
        sync.join()
    }

    /**
     * [sync] has nothing left to do but say so with [state]. A sync asked for on hearing that must be a new one, which
     * waits for its [turn], so [sync] stops being the one that is running first.
     */
    private fun end(sync: Job, state: SyncState) {
        synchronized(turn) { if (running === sync) running = null }
        _state.value = state
    }

    private suspend fun sync(asked: Boolean) {
        val here = place
        if (!here.provider.on) return
        val sync = currentCoroutineContext().job
        _state.value = SyncState.Running(SyncProgress(SyncStage.Looking))
        val outcome = try {
            val raw = open(here)
            val storage = if (here.encrypted) sealed(raw) else OpenStorage(raw)
            val engine = engine(storage)
            var report = engine.run(retry = asked)
            if (storage is SealedStorage && storage.open.isNotEmpty()) report = sealTheRest(raw, storage, engine, report)
            if (report.heardAll) clearTrash()
            // What was written while it ran, once: a note the place won't take must not keep it going for ever.
            if (engine.pending()) report = engine.run().let { it.copy(received = report.received + it.received, sent = report.sent + it.sent) }
            Result.success(report)
        } catch (e: CancellationException) {
            end(sync, SyncState.Idle(here.lastSync))
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } catch (e: OutOfMemoryError) {
            // A picture too big for this phone's memory, not a reason to end the app.
            Result.failure(e)
        }
        withContext(NonCancellable) { end(sync, finish(outcome, here)) }
    }

    private fun sealed(raw: RemoteStorage): SealedStorage {
        val key = platform.secrets.get(SYNC_KEY)?.let(SyncKey::of)
        val lock = platform.secrets.get(SYNC_LOCK)
        if (key == null || lock == null) throw SyncException(SyncProblem.KeyNeeded)
        return SealedStorage(raw, key, lock) { platform.secrets.set(SYNC_LOCK, it) }
    }

    /**
     * Takes in what still lies there for anyone to read, from before the place was encrypted or from a device that hadn't
     * heard, sends it on sealed, and only then deletes it. If any of it can't be read, all of it stays.
     */
    private suspend fun sealTheRest(raw: RemoteStorage, storage: SealedStorage, engine: SyncEngine, first: SyncReport): SyncReport {
        val open = storage.open
        val read = engine(raw, BEFORE_SEALING, receiveOnly = true).run()
        val sent = engine.run()
        if (read.skipped == SkippedFiles() && sent.skipped.refused == 0) {
            val now = raw.list().associateBy { it.path }
            open.filter { now[it.path] == it }.forEach { raw.delete(it) }
            withContext(Dispatchers.IO) { notes.syncing { it.forgetRemote(BEFORE_SEALING) } }
        }
        return sent.copy(received = first.received + read.received + sent.received, sent = first.sent + sent.sent)
    }

    /**
     * The trash past its retention goes only now, with every device's news read: a note taken out of the trash elsewhere
     * must not be deleted by a device that hasn't heard.
     */
    private suspend fun clearTrash() {
        if (purged || !settings.loaded) return
        purged = true
        notes.purgeTrash(settings.settings.value.trashDays)
    }

    /** Takes note of how a sync went, and returns what there is to say of it. */
    private suspend fun finish(outcome: Result<SyncReport>, here: SyncSettings): SyncState = outcome.fold(
        onSuccess = { report ->
            failures = 0
            retry?.cancel()
            val at = now()
            settings.update { it.copy(sync = it.sync.copy(lastSync = at)) }
            SyncState.Idle(at, report.skipped)
        },
        onFailure = { e ->
            val problem = (e as? SyncException)?.problem ?: SyncProblem.ThisDevice
            stuck = !problem.passes
            if (problem.passes) retryLater()
            SyncState.Failed(problem, here.lastSync)
        },
    )

    private fun retryLater() {
        val wait = (timing.firstRetry * (1 shl failures.coerceAtMost(10))).coerceAtMost(timing.longestRetry)
        failures++
        val before = retry
        retry = scope.launch {
            delay(wait)
            retry = null
            runAlone()
        }
        before?.cancel()
    }

    private suspend fun engine(storage: RemoteStorage, remote: String = REMOTE, receiveOnly: Boolean = false) = withContext(Dispatchers.IO) {
        SyncEngine(
            notes, storage, platform.deviceId(), remote, platform::newDeviceId, receiveOnly = receiveOnly,
            onProgress = { progress -> _state.value.let { if (it is SyncState.Running) _state.value = SyncState.Running(progress) } },
        )
    }

    private suspend fun open(place: SyncSettings): RemoteStorage = withContext(Dispatchers.IO) {
        fun secret(name: String) = platform.secrets.get(name) ?: throw SyncException(SyncProblem.SignInNeeded)
        when (place.provider) {
            SyncProvider.None -> NoStorage
            SyncProvider.WebDav ->
                WebDavStorage(http, place.webDavUrl.toHttpUrlOrNull()?.asFolder() ?: throw SyncException(SyncProblem.BadAddress), place.webDavUser, secret(WEBDAV_PASSWORD))
            SyncProvider.GoogleDrive -> DriveStorage(http, driveAuth ?: throw SyncException(SyncProblem.SignInNeeded), secret(DRIVE_TOKEN), driveHosts)
            SyncProvider.Folder -> platform.openFolder(place.folder ?: throw SyncException(SyncProblem.FolderMissing))
        }
    }

    // One for the app's life, so its short-lived token serves every sync until it runs out.
    private val driveAuth by lazy { platform.driveClient?.let { DriveAuth(http, it, driveHosts) } }

    // --- Setting up a place -------------------------------------------------------------------------------------

    override suspend fun connectWebDav(address: String, user: String, password: String): ConnectResult = connecting {
        val name = user.trim()
        val url = findWebDav(http, address, name, password, withContext(Dispatchers.IO) { platform.deviceId() })
        adopt(SyncProvider.WebDav, { it.copy(webDavUrl = url.toString(), webDavUser = name) }, WEBDAV_PASSWORD to password)
    }

    override suspend fun connectFolder(): ConnectResult = connecting {
        val folder = platform.pickFolder() ?: return@connecting ConnectResult.Cancelled
        try {
            val storage = platform.openFolder(folder)
            storage.list()
            val probe = "check_${withContext(Dispatchers.IO) { platform.deviceId() }}.part"
            storage.put(probe, "Sheaf".encodeToByteArray(), null, "$probe.part")
            storage.list().firstOrNull { it.path == probe }?.let { storage.delete(it) }
        } catch (e: SyncException) {
            if (folder != place.folder) release(folder)
            throw e
        }
        adopt(SyncProvider.Folder, { it.copy(folder = folder) })
    }

    override suspend fun connectDrive(): ConnectResult = connecting {
        val auth = driveAuth ?: throw SyncException(SyncProblem.SignInNeeded)
        val token = auth.signIn(platform.browser) ?: return@connecting ConnectResult.Cancelled
        // Which account it is only helps the person; sync does without.
        val account = try {
            DriveStorage(http, auth, token, driveHosts).account()
        } catch (e: SyncException) {
            null
        }
        adopt(SyncProvider.GoogleDrive, { it.copy(driveAccount = account) }, DRIVE_TOKEN to token)
    }

    override fun suggestPassword(): String {
        val chance = SecureRandom()
        return List(4) { String(CharArray(5) { CLEAR[chance.nextInt(CLEAR.length)] }) }.joinToString("-")
    }

    override suspend fun protect(password: String): ConnectResult = connecting {
        val here = place
        if (!here.provider.on) throw SyncException(SyncProblem.SignInNeeded)
        val held = withContext(Dispatchers.IO) { platform.secrets.get(SYNC_KEY) }?.let(SyncKey::of)?.takeIf { here.encrypted }
        val raw = open(here)
        val file = raw.list().firstOrNull { it.path == LOCK_FILE }
        val there = file?.let { Lock.read(raw, it) }
        // A lock that can't be read may be the only way to somebody's notes.
        if (file != null && there == null && held == null) throw SyncException(SyncProblem.ServerTrouble)
        val (key, lock) = withContext(Dispatchers.Default) {
            if (there != null && there.id != held?.id) {
                (SyncKey.of(there, password) ?: throw SyncException(SyncProblem.WrongKey)) to there
            } else {
                (held ?: SyncKey.new()).let { it to it.lock(password) }
            }
        }
        if (lock !== there) raw.put(LOCK_FILE, lock.text.encodeToByteArray(), file, "$LOCK_FILE.part")
        withContext(NonCancellable) {
            changingPlace {
                // Meanwhile it was disconnected.
                if (place.copy(lastSync = null) != here.copy(lastSync = null)) return@changingPlace
                withContext(Dispatchers.IO) {
                    platform.secrets.set(SYNC_KEY, key.secret)
                    platform.secrets.set(SYNC_LOCK, lock.text)
                    if (key.id != held?.id) {
                        notes.syncing { it.forgetRemote(REMOTE) }
                        platform.newDeviceId()
                    }
                }
                settings.update { it.copy(sync = it.sync.copy(encrypted = true)) }
                _state.value = SyncState.Idle(place.lastSync)
            }
        }
        syncNow()
        ConnectResult.Connected
    }

    @Volatile private var connecting: Deferred<ConnectResult>? = null

    override fun cancelConnecting() {
        connecting?.cancel()
    }

    /**
     * Sets up a place in [scope] rather than the caller's: a screen turned while the browser or the folder picker is
     * open is made again, and the answer must still count. One at a time; a new try ends the one before.
     */
    private suspend fun connecting(work: suspend () -> ConnectResult): ConnectResult {
        cancelConnecting()
        val attempt = scope.async {
            try {
                work()
            } catch (e: CancellationException) {
                throw e
            } catch (e: SyncException) {
                ConnectResult.Failed(e.problem, e.host)
            } catch (e: Exception) {
                ConnectResult.Failed(SyncProblem.ThisDevice)
            }
        }
        connecting = attempt
        return try {
            attempt.await()
        } catch (e: CancellationException) {
            currentCoroutineContext().ensureActive()
            ConnectResult.Cancelled
        }
    }

    /** Takes [change]'s place as the one to sync with, and starts. The same place again only takes the new password. */
    private suspend fun adopt(provider: SyncProvider, change: (SyncSettings) -> SyncSettings, secret: Pair<String, String>? = null): ConnectResult {
        withContext(NonCancellable) {
            changingPlace {
                val before = place
                val next = change(SyncSettings(provider = provider, automatic = before.automatic, unmeteredOnly = before.unmeteredOnly))
                // A Drive that won't say whose it is may be another one.
                val same = next == before.copy(lastSync = null, encrypted = false) && (provider != SyncProvider.GoogleDrive || next.driveAccount != null)
                if (!same) leave(before, keepFolder = next.folder)
                withContext(Dispatchers.IO) {
                    if (secret != null) platform.secrets.set(secret.first, secret.second)
                    if (!same) platform.newDeviceId()
                }
                settings.update { it.copy(sync = if (same) next.copy(lastSync = before.lastSync, encrypted = before.encrypted) else next) }
                _state.value = SyncState.Idle(place.lastSync)
            }
        }
        syncNow()
        return ConnectResult.Connected
    }

    override suspend fun disconnect() = withContext(NonCancellable) {
        // A Google token is only forgotten: taking it back at Google would sign out the person's other devices as well.
        changingPlace {
            val before = place
            settings.update { it.copy(sync = SyncSettings(automatic = before.automatic, unmeteredOnly = before.unmeteredOnly)) }
            leave(before, keepFolder = null)
            _state.value = SyncState.Off
        }
    }

    /** Runs [change] with no sync going on and none about to start. */
    private suspend fun changingPlace(change: suspend () -> Unit) {
        retry?.cancel()
        while (!turn.tryLock()) {
            running?.cancel()
            delay(20)
        }
        try {
            failures = 0
            stuck = false
            change()
        } finally {
            turn.unlock()
        }
    }

    private suspend fun leave(before: SyncSettings, keepFolder: String?) = withContext(Dispatchers.IO) {
        notes.syncing { it.forgetRemote(REMOTE) }
        platform.secrets.set(WEBDAV_PASSWORD, null)
        platform.secrets.set(DRIVE_TOKEN, null)
        platform.secrets.set(SYNC_KEY, null)
        platform.secrets.set(SYNC_LOCK, null)
        before.folder?.takeIf { it != keepFolder }?.let(::release)
        Unit
    }

    /** Lets go of [folder], unless exported files are saved there too: Android gives a folder once, for both. */
    private fun release(folder: String) {
        if (settings.settings.value.saveFolder?.substringBefore('#') != folder.substringBefore('#')) platform.releaseFolder(folder)
    }

    override fun folderName(folder: String): String = platform.folderName(folder)

    private companion object {
        /** The store's name for the one place this device syncs with. */
        const val REMOTE = "main"
        const val WEBDAV_PASSWORD = "webdav.password"
        const val DRIVE_TOKEN = "drive.token"
        const val SYNC_KEY = "sync.key"
        const val SYNC_LOCK = "sync.lock"

        /** The store's name for the same place as it was before it was encrypted. */
        const val BEFORE_SEALING = "before-sealing"

        /** Letters and digits nobody takes for each other when copying them from paper. */
        const val CLEAR = "abcdefghjkmnpqrstuvwxyz23456789"
    }
}

/** Stands in where nothing is to be sent anywhere. */
private object NoStorage : RemoteStorage {
    override suspend fun list(): List<RemoteFile> = emptyList()

    override suspend fun get(file: RemoteFile, limit: Int): ByteArray? = null

    override suspend fun put(path: String, bytes: ByteArray, existing: RemoteFile?, part: String): String = throw SyncException(SyncProblem.FolderMissing)

    override suspend fun delete(file: RemoteFile) = Unit
}
