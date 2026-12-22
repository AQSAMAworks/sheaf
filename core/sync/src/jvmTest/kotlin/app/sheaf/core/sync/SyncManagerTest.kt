// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.sync

import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.SettingsRepository
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.SyncProvider
import app.sheaf.core.model.SyncSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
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
        val platform = object : SyncPlatform() {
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
}
