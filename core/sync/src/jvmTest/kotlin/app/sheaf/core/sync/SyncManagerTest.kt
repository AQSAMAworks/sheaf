// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.sync

import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.SettingsRepository
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.SyncProvider
import app.sheaf.core.model.SyncSettings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class SyncManagerTest {
    private class Phone(val storage: MemoryStorage = MemoryStorage()) {
        val directory: File = Files.createTempDirectory("sheaf-manager").toFile()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val store = noteEngine().openStore(directory.resolve("notes").path)
        val notes = NoteRepository(store, scope, Dispatchers.IO)
        val settings = SettingsRepository(store, scope, Dispatchers.IO)
        var picked: String? = "/first"
        var network = true
        val released = ArrayList<String>()
        val platform = object : SyncPlatform() {
            override fun releaseFolder(folder: String) {
                released += folder
            }
            override val directory = this@Phone.directory.resolve("sync")
            override val secrets = FileSecrets(directory.resolve("secrets.json"))
            override val driveClient: DriveClient? = null
            override val browser get() = error("no browser here")
            override suspend fun pickFolder() = picked
            override fun openFolder(folder: String): RemoteStorage = storage
            override fun folderName(folder: String) = folder
            override fun mayUseNetwork(unmeteredOnly: Boolean) = network && !unmeteredOnly
        }
        val manager = SyncManager(notes, settings, scope, platform, System::currentTimeMillis, SyncManager.Timing(settle = 100.milliseconds, firstRetry = 200.milliseconds, look = 1.hours), DriveHosts())

        suspend fun until(what: (SyncState) -> Boolean) = withTimeout(20.seconds) { manager.state.first(what) }

        fun puts() = storage.log.count { it.startsWith("put notes/") }
    }

    private fun test(phone: Phone = Phone(), body: suspend Phone.() -> Unit) = runBlocking {
        try {
            phone.body()
        } finally {
            phone.scope.cancel()
        }
    }

    @Test
    fun connectingSyncsAndEditsFollowByThemselves() = test {
        assertEquals(SyncState.Off, manager.state.value)
        notes.importMarkdown("# Before")
        assertEquals(ConnectResult.Connected, manager.connectFolder())
        until { it is SyncState.Idle && it.last != null }
        assertEquals(1, puts())
        assertEquals(SyncProvider.Folder, settings.settings.value.sync.provider)
        assertTrue(settings.settings.value.sync.lastSync != null)

        notes.importMarkdown("# After")
        withTimeout(20.seconds) { while (puts() < 2) delay(20) }
        until { it is SyncState.Idle }
        // The sync's own writes to the store don't start another.
        val before = storage.log.size
        delay(500)
        assertEquals(before, storage.log.size)
    }

    @Test
    fun automaticOffAndAForbiddenNetworkAreRespected() = test {
        manager.connectFolder()
        until { it is SyncState.Idle && it.last != null }
        settings.update { it.copy(sync = it.sync.copy(automatic = false)) }
        notes.importMarkdown("# Quiet")
        manager.onForeground()
        delay(500)
        assertEquals(0, puts())
        manager.onLeavingForeground()
        assertFalse(manager.onBackground())
        manager.syncNow()
        withTimeout(20.seconds) { while (puts() < 1) delay(20) }
    }

    @Test
    fun aPassingFailureIsTriedAgainAndAStuckOneIsNot() = test {
        manager.connectFolder()
        until { it is SyncState.Idle && it.last != null }
        storage.left = 0
        notes.importMarkdown("# Later")
        assertEquals(SyncProblem.Offline, assertIs<SyncState.Failed>(until { it is SyncState.Failed }).problem)
        storage.left = null
        until { it is SyncState.Idle }
        assertEquals(1, puts())

        // The new phone case: the settings came along and the password didn't.
        settings.update { it.copy(sync = SyncSettings(SyncProvider.WebDav, webDavUrl = "https://example.invalid/")) }
        manager.syncNow()
        assertEquals(SyncProblem.SignInNeeded, assertIs<SyncState.Failed>(until { it is SyncState.Failed }).problem)
        notes.importMarkdown("# Waits")
        delay(500)
        assertIs<SyncState.Failed>(manager.state.value)
        assertFalse(manager.onBackground())
    }

    @Test
    fun anotherPlaceStartsFromNothingAndDisconnectingForgets() = test {
        notes.importMarkdown("# One")
        manager.connectFolder()
        until { it is SyncState.Idle && it.last != null }
        val first = platform.deviceId()
        assertEquals(ConnectResult.Connected, manager.connectFolder())
        assertEquals(first, platform.deviceId(), "the same place again keeps what is known")
        picked = null
        assertEquals(ConnectResult.Cancelled, manager.connectFolder())
        picked = "/second"
        storage.files.clear()
        manager.connectFolder()
        withTimeout(20.seconds) { while (storage.files.keys.none { it.startsWith("notes/") }) delay(20) }
        until { it is SyncState.Idle }
        assertNotEquals(first, platform.deviceId())

        platform.secrets.set("webdav.password", "x")
        manager.disconnect()
        assertEquals(SyncState.Off, manager.state.value)
        assertEquals(SyncProvider.None, settings.settings.value.sync.provider)
        assertNull(platform.secrets.get("webdav.password"))
        assertEquals(emptyMap(), store.seenFiles("main"))
        assertEquals(1, store.listNotes().size)
        assertTrue(storage.files.isNotEmpty(), "what is there stays there")
    }

    @Test
    fun webDavFromTheAddressToTheFirstSync() = test {
        WebDavServer("/cloud/remote.php/dav/files/sara/").use { server ->
            notes.importMarkdown("# One")
            assertEquals(ConnectResult.Failed(SyncProblem.WrongPassword), manager.connectWebDav("${server.address}/cloud", "sara", "wrong"))
            assertEquals(SyncState.Off, manager.state.value)
            assertEquals(ConnectResult.Connected, manager.connectWebDav("${server.address}/cloud", " sara ", "pass word é"))
            until { it is SyncState.Idle && it.last != null }
            assertEquals(1, server.files.keys.count { it.endsWith(".sheaf") })
            assertTrue(store.allSettings().values.none { "pass word" in it }, "the password is not in settings")
            // Leaving with something unsent says so, and a background run sends it.
            settings.update { it.copy(sync = it.sync.copy(automatic = false)) }
            notes.importMarkdown("# Two")
            delay(300)
            settings.update { it.copy(sync = it.sync.copy(automatic = true)) }
            assertTrue(manager.onBackground())
            assertTrue(manager.runInBackground())
            assertEquals(2, server.files.keys.count { it.endsWith(".sheaf") })
            assertFalse(manager.onBackground())
        }
    }

    @Test
    fun aBackgroundJobEndingDoesNotStopTheSyncInFront() = test {
        manager.connectFolder()
        until { it is SyncState.Idle && it.last != null }
        settings.update { it.copy(sync = it.sync.copy(lastSync = null)) }
        storage.gate = CompletableDeferred()
        manager.onForeground()
        until { it is SyncState.Running }
        // The job for the last time the app was left ends now, and so does the work of leaving.
        manager.stopInBackground()
        assertFalse(manager.onBackground())
        delay(100)
        assertIs<SyncState.Running>(manager.state.value)
        storage.gate!!.complete(Unit)
        assertTrue(assertIs<SyncState.Idle>(until { it is SyncState.Idle }).last != null)

        settings.update { it.copy(sync = it.sync.copy(lastSync = null)) }
        storage.gate = CompletableDeferred()
        manager.onLeavingForeground()
        manager.syncNow()
        until { it is SyncState.Running }
        manager.stopInBackground()
        until { it is SyncState.Idle }
        storage.gate = null
    }

    @Test
    fun aSyncAskedForAsAnotherEndsIsNotLost() = test {
        manager.connectFolder()
        until { it is SyncState.Idle && it.last != null }
        settings.update { it.copy(sync = it.sync.copy(automatic = false)) }
        // Unconfined: it asks in the very moment the end is told, inside the sync that tells it.
        val again = scope.launch(Dispatchers.Unconfined) {
            manager.state.first { it is SyncState.Running }
            manager.state.first { it is SyncState.Idle }
            manager.syncNow()
            manager.state.first { it is SyncState.Running }
        }
        manager.syncNow()
        withTimeout(5.seconds) { again.join() }
        until { it is SyncState.Idle }
    }

    @Test
    fun whatIsWrittenDuringASyncGoesWithIt() = test {
        manager.connectFolder()
        until { it is SyncState.Idle && it.last != null }
        settings.update { it.copy(sync = it.sync.copy(automatic = false)) }
        // After the notes to send were counted, as the library or a note goes up.
        notes.importMarkdown("# One")
        storage.onPut = { storage.onPut = null; runBlocking { notes.importMarkdown("# Two") } }
        manager.syncNow()
        withTimeout(20.seconds) { while (puts() < 2) delay(20) }
    }

    @Test
    fun theTrashIsClearedOnlyOnceTheOthersWereHeard() = test {
        val other = Device("laptop", storage)
        val id = notes.importMarkdown("# Taken back")
        manager.connectFolder()
        until { it is SyncState.Idle && it.last != null }
        other.sync()
        var now = System.currentTimeMillis()
        store.trashNote(id)
        manager.syncNow()
        // The state is still the last sync's until this one starts, so wait for what it sends first.
        withTimeout(20.seconds) { while (storage.log.none { it.startsWith("put library_") }) delay(20) }
        until { it is SyncState.Idle }
        other.sync()
        other.notes.restore(id)
        other.sync()

        // Months later the app starts: only the sync, not the start itself, may clear the trash.
        now += 90L * 24 * 60 * 60 * 1000
        val later = NoteRepository(store, scope, Dispatchers.IO, now = { now })
        assertNull(settings.trashDaysAtStart)
        later.startupMaintenance(settings.trashDaysAtStart)
        assertTrue(store.note(id)!!.trashed)
        val again = SyncManager(later, settings, scope, platform)
        again.syncNow()
        withTimeout(20.seconds) { while (store.note(id)?.trashed != false) delay(20) }
        withTimeout(20.seconds) { again.state.first { it is SyncState.Idle } }

        // One nobody took back goes with that sync's successor, and the others are told.
        store.trashNote(id)
        val last = SyncManager(later, settings, scope, platform)
        last.syncNow()
        withTimeout(20.seconds) { while (store.note(id) != null) delay(20) }
        last.state.first { it is SyncState.Idle }
        delay(200)
        other.sync()
        assertNull(other.store.note(id))
    }

    @Test
    fun aFolderFilesAreSavedInTooIsNotLetGo() = test {
        settings.update { it.copy(saveFolder = "/first#Notes") }
        manager.connectFolder()
        until { it is SyncState.Idle && it.last != null }
        manager.disconnect()
        assertEquals(emptyList(), released)
        settings.update { it.copy(saveFolder = null) }
        manager.connectFolder()
        until { it is SyncState.Idle && it.last != null }
        manager.disconnect()
        assertEquals(listOf("/first"), released)
    }
}
