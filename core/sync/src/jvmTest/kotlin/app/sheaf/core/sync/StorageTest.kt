// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.sync

import app.sheaf.core.model.BlockKind
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.File
import java.net.URI
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The three real storages, each against the real thing or a server on this machine that speaks its language. */
class StorageTest {
    private val http = syncHttpClient()
    private val password = "pass word é"

    private fun dav(server: WebDavServer, path: String = "/dav/") = WebDavStorage(http, (server.address + path).toHttpUrl(), "sara", password)

    /** Two devices make, edit, trash and delete notes with a picture and a folder, and end up the same. */
    private suspend fun exercise(storage: () -> RemoteStorage) {
        val phone = Device("phone", storage())
        val laptop = Device("laptop", storage())
        val folder = phone.notes.createFolder("Work")
        val note = phone.notes.importMarkdown("# Shared")
        val gone = phone.notes.importMarkdown("# Gone")
        val hash = phone.notes.putAttachment(picture, "image/png")
        phone.notes.open(note).run {
            edit { insertBlock(null, 0, BlockKind.Image(hash)) }
            close()
        }
        assertSame(phone, laptop)
        phone.write(note, "from the phone")
        laptop.write(note, "from the laptop")
        laptop.notes.moveNote(note, folder)
        laptop.notes.deleteForever(gone)
        assertSame(phone, laptop)
        assertContains(phone.store.exportMarkdown(note), "from the laptop")
        assertContains(laptop.store.exportMarkdown(note), "from the phone")
        assertNull(phone.store.note(gone))
        assertEquals(SyncReport(0, 0, SkippedFiles(), heardAll = true), phone.sync())
        assertEquals(SyncReport(0, 0, SkippedFiles(), heardAll = true), laptop.sync())
    }

    @Test
    fun aNoteFileFromBeforeItsLengthWasWrittenIsRead() {
        val note = NoteFile(1, 2, byteArrayOf(7, 8, 9))
        val header = """{"created":1,"updated":2}""".encodeToByteArray()
        val old = ByteBuffer.allocate(12 + header.size + 3)
            .put("SHEAF\u0000".encodeToByteArray()).putShort(1).putInt(header.size).put(header).put(note.snapshot).array()
        assertContentEquals(note.snapshot, NoteFile.decode(old).snapshot)
        assertContentEquals(note.snapshot, NoteFile.decode(note.encode()).snapshot)
        assertFailsWith<Damaged> { NoteFile.decode(note.encode().dropLast(1).toByteArray()) }
    }

    @Test
    fun aFolderKeepsTwoDevicesTheSame() = runBlocking {
        val root = Files.createTempDirectory("sheaf folder é").toFile()
        exercise { FolderStorage(root) }
        assertTrue(root.walk().none { it.name.endsWith(".part") })
        // Choosing the "Sheaf" folder itself meets the same notes.
        val tablet = Device("tablet", FolderStorage(root.resolve("Sheaf")))
        tablet.sync()
        assertEquals(1, tablet.store.listNotes().size)
        assertFalse(root.resolve("Sheaf/Sheaf").exists())
    }

    @Test
    fun aFolderThatIsNotThereIsNotMadeAnew() = runBlocking {
        val root = File(Files.createTempDirectory("sheaf").toFile(), "unplugged")
        assertEquals(SyncProblem.FolderMissing, assertFailsWith<SyncException> { FolderStorage(root).list() }.problem)
        assertFalse(root.exists())
    }

    @Test
    fun webDavKeepsTwoDevicesTheSame() = runBlocking {
        for (canMove in listOf(true, false)) {
            WebDavServer(canMove = canMove).use { server ->
                exercise { dav(server) }
                assertTrue(server.files.keys.none { it.endsWith(".part") }, "nothing half-written stays")
            }
        }
    }

    @Test
    fun webDavMovesNothingWhenNothingChanged() = runBlocking {
        WebDavServer().use { server ->
            val phone = Device("phone", dav(server))
            val laptop = Device("laptop", dav(server))
            phone.notes.importMarkdown("# One")
            assertSame(phone, laptop)
            server.seen.clear()
            phone.sync()
            assertEquals(emptyList(), server.transfers())
            assertEquals(3, server.seen.size, "one look at each folder")
        }
    }

    @Test
    fun webDavBrokenOffAnywhereConverges() = runBlocking {
        var at = 0
        while (true) {
            var left = Int.MAX_VALUE
            WebDavServer().use { server ->
                val here = Device("phone", dav(server))
                val there = Device("laptop", dav(server))
                val note = here.notes.importMarkdown("# Shared")
                val gone = here.notes.importMarkdown("# Gone")
                assertSame(here, there)
                there.write(note, "from there")
                there.sync()
                here.write(note, "from here")
                here.notes.deleteForever(gone)
                left = at
                // The connection closes without an answer, for this request and every later one.
                server.before = { exchange -> synchronized(server) { if (left > 0) false.also { left-- } else true.also { exchange.close() } } }
                val whole = runCatching { here.sync() }
                server.before = { false }
                assertSame(here, there)
                assertContains(here.store.exportMarkdown(note), "from there")
                assertContains(there.store.exportMarkdown(note), "from here")
                if (whole.isFailure) left = -1
            }
            if (left > 0) break
            at++
        }
        assertTrue(at >= 8, "broken off at $at places")
    }

    @Test
    fun aWrongPasswordIsSaidAndAskedOnce() = runBlocking {
        WebDavServer("/remote.php/dav/files/sara/").use { server ->
            val wrong = assertFailsWith<SyncException> { findWebDav(http, server.address, "sara", "wrong", "00000000000000aa") }
            assertEquals(SyncProblem.WrongPassword, wrong.problem)
            assertEquals(1, server.seen.count { it.path.startsWith("/remote.php") })
            assertFalse("wrong" in wrong.stackTraceToString().lowercase().replace("wrongpassword", ""))
        }
    }

    @Test
    fun aRedirectElsewhereNeverCarriesThePassword() = runBlocking {
        // The same server by another name and another port: both are elsewhere.
        WebDavServer().use { other ->
            for (target in listOf("http://localhost:${other.port}", other.address)) {
                WebDavServer().use { server ->
                    server.before = { it.reply(302, headers = arrayOf("Location" to target + it.requestURI)); true }
                    val moved = assertFailsWith<SyncException> { findWebDav(http, "${server.address}/dav", "sara", password, "00000000000000aa") }
                    assertEquals(SyncProblem.MovedElsewhere, moved.problem)
                    assertEquals(target.substringAfter("//").substringBefore(':'), moved.host)
                    assertFailsWith<SyncException> { dav(server).list() }
                }
            }
            assertEquals(0, other.seen.size, "nothing at all reached the other server")
        }
    }

    @Test
    fun aRedirectWithinTheServerIsFollowed() = runBlocking {
        WebDavServer().use { server ->
            server.before = { exchange ->
                val old = exchange.requestURI.path.startsWith("/old/")
                if (old) exchange.reply(301, headers = arrayOf("Location" to exchange.requestURI.toString().replaceFirst("/old/", "/dav/")))
                old
            }
            assertEquals("${server.address}/dav/", findWebDav(http, "${server.address}/old", "sara", password, "00000000000000aa").toString())
        }
    }

    @Test
    fun aPastedAddressFindsTheFolder() = runBlocking {
        fun String.path() = split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
        val nextcloud = "/cloud/remote.php/dav/files/sara/"
        for ((root, pasted) in listOf(
            "/dav/" to listOf("/dav", "/dav/", "  /dav/ "),
            "/ملاحظات سارة/" to listOf("/ملاحظات سارة", "/ملاحظات%20سارة/"),
            nextcloud to listOf("/cloud", "/cloud/", "/cloud/index.php/apps/files/?dir=/&fileid=2", "/cloud/apps/files/files", "/cloud/remote.php/dav", nextcloud),
        )) {
            WebDavServer(root).use { server ->
                for (path in pasted) {
                    val typed = path.replace(path.trim(), server.address + path.trim())
                    assertEquals(server.address + root.path(), URI(findWebDav(http, typed, "sara", password, "00000000000000aa").toString()).toASCIIString(), typed)
                }
                // Without http://, https is tried first and then plain, since this is a home address.
                assertEquals(root, findWebDav(http, server.address.removePrefix("http://") + pasted.first().trim(), "sara", password, "00000000000000aa").toUri().path)
                assertTrue(server.files.keys.none { "check" in it })
            }
        }
    }

    @Test
    fun whatIsNotWebDavIsSaidSo() = runBlocking {
        WebDavServer("/dav/").use { server ->
            fun problem(address: String) = runBlocking { assertFailsWith<SyncException> { findWebDav(http, address, "sara", password, "00000000000000aa") }.problem }
            assertEquals(SyncProblem.NotWebDav, problem("${server.address}/elsewhere"))
            assertEquals(SyncProblem.NotWebDav, problem("${server.address}/dav/nowhere"))
            server.before = { it.reply(403); true }
            assertEquals(SyncProblem.NoPermission, problem("${server.address}/dav"))
            server.before = { (it.requestMethod == "PUT").also { put -> if (put) it.reply(507) } }
            assertEquals(SyncProblem.StorageFull, problem("${server.address}/dav"))
            server.before = { it.reply(401, headers = arrayOf("WWW-Authenticate" to "Digest realm=\"x\"")); true }
            assertEquals(SyncProblem.SignInUnsupported, problem("${server.address}/dav"))
            server.before = { it.reply(200, "<html>Hello</html>".encodeToByteArray()); true }
            assertEquals(SyncProblem.NotWebDav, problem("${server.address}/dav"))
        }
        Unit
    }

    @Test
    fun onlyHomeAddressesGoWithoutEncryption() {
        fun of(address: String) = webDavCandidates(address, "sara").map(HttpUrl::toString)
        fun problem(address: String) = assertFailsWith<SyncException> { webDavCandidates(address, "sara") }.problem
        assertEquals("https://cloud.example.com/", of("http://cloud.example.com").first())
        assertTrue(of("cloud.example.com").all { it.startsWith("https://") })
        assertEquals(SyncProblem.NotSecure, problem("http://cloud.example.com:8080/dav"))
        assertEquals("http://nas.local:5005/", of("http://nas.local:5005").first())
        assertEquals("http://192.168.1.7/dav/", of("http://192.168.1.7/dav").first())
        assertEquals("https://example.com/dav/", of("https://sara:secret@example.com/dav?x=1#y").first())
        assertEquals("https://example.com/dav/", of("davs://example.com/dav").first())
        for (bad in listOf("", "   ", "ftp://example.com", "https://", "hello world")) assertEquals(SyncProblem.BadAddress, problem(bad), "'$bad'")
        val home = listOf("localhost", "127.0.0.1", "10.1.2.3", "172.16.0.1", "172.31.255.1", "192.168.0.1", "169.254.1.1", "nas", "nas.local", "box.lan", "::1", "fd00::1", "fe80::1")
        val away = listOf("example.com", "8.8.8.8", "172.32.0.1", "192.169.0.1", "100.64.0.1", "local.example.com", "2001:db8::1", "10.example.com", "")
        assertEquals(emptyList(), home.filterNot(::isHomeHost))
        assertEquals(emptyList(), away.filter(::isHomeHost))
    }

    @Test
    fun anAnswerWithADocumentTypeIsRefused() {
        val bomb = "<?xml version=\"1.0\"?><!DOCTYPE x [<!ENTITY a SYSTEM \"file:///etc/passwd\">]><D:multistatus xmlns:D=\"DAV:\"><D:response><D:href>&a;</D:href></D:response></D:multistatus>"
        assertEquals(SyncProblem.NotWebDav, assertFailsWith<SyncException> { parseMultistatus(bomb) }.problem)
        assertFailsWith<SyncException> { parseMultistatus("<html/>") }
        assertFailsWith<SyncException> { parseMultistatus("<broken") }
        Unit
    }

    @Test
    fun aServerCannotSendMoreThanWasAskedFor() = runBlocking {
        WebDavServer().use { server ->
            server.files["/dav/Sheaf/v1/x"] = ByteArray(200_000) to "\"1\""
            assertFailsWith<TooLarge> { dav(server).get(RemoteFile("x", "1", 10), limit = 100_000) }
            assertNotNull(dav(server).get(RemoteFile("x", "1", 10), limit = 200_000))
        }
        Unit
    }

    // --- Google Drive, against a stand-in for it ---------------------------------------------------------------

    private fun browser(server: DriveServer, answer: (Map<String, String>) -> String) = object : SignInBrowser {
        override suspend fun open(page: (redirect: String) -> String): SignInBrowser.Returned {
            val redirect = "app.sheaf:/oauth2redirect"
            val asked = server.fields(URI(page(redirect)).rawQuery)
            assertEquals("S256", asked["code_challenge_method"])
            assertEquals(DriveAuth.SCOPE, asked["scope"])
            server.challenge = asked.getValue("code_challenge")
            return SignInBrowser.Returned(redirect, "$redirect?${answer(asked)}")
        }
    }

    private fun auth(server: DriveServer) = DriveAuth(http, DriveClient("client", "not-secret"), server.hosts)

    @Test
    fun driveKeepsTwoDevicesTheSame() = runBlocking {
        DriveServer().use { server ->
            val token = auth(server).signIn(browser(server) { "state=${it["state"]}&code=code-1" })
            assertEquals("refresh-1", token)
            assertEquals("sara@example.com", DriveStorage(http, auth(server), token!!, server.hosts).account())
            exercise { DriveStorage(http, auth(server), token, server.hosts) }
        }
    }

    @Test
    fun driveSignInChecksItsAnswer() = runBlocking {
        DriveServer().use { server ->
            assertEquals(SyncProblem.SignInNeeded, assertFailsWith<SyncException> { auth(server).signIn(browser(server) { "state=other&code=code-1" }) }.problem)
            assertEquals(SyncProblem.SignInNeeded, assertFailsWith<SyncException> { auth(server).signIn(browser(server) { "code=code-1" }) }.problem)
            assertEquals(emptyList(), server.seen, "a code nobody asked for is not used")
            assertNull(auth(server).signIn(browser(server) { "state=${it["state"]}&error=access_denied" }))
        }
        Unit
    }

    @Test
    fun theTagAFileIsWrittenWithIsTheOneItIsListedWith() = runBlocking {
        suspend fun check(storage: RemoteStorage, path: String) {
            val first = storage.put(path, byteArrayOf(1), null, "$path.part")
            assertEquals(first, storage.list().single { it.path == path }.tag)
            val second = storage.put(path, byteArrayOf(1, 2), storage.list().single { it.path == path }, "$path.part")
            assertEquals(second, storage.list().single { it.path == path }.tag)
            assertTrue(first.isNotEmpty() && second.isNotEmpty() && first != second)
        }
        check(FolderStorage(Files.createTempDirectory("sheaf-tags").toFile()), "notes/a")
        for (moves in listOf(true, false)) WebDavServer(canMove = moves).use { check(dav(it), "notes/a") }
        DriveServer().use { check(DriveStorage(http, auth(it), "refresh-1", it.hosts), "notes/a") }
    }

    @Test
    fun aServerSaysWhichFileIsTooBig() = runBlocking {
        for (moves in listOf(true, false)) WebDavServer(canMove = moves).use { server ->
            val storage = dav(server)
            server.takes = 10
            assertFailsWith<TooLargeThere> { storage.put("notes/a", ByteArray(11), null, "notes/a.part") }
            storage.put("notes/a", ByteArray(10), null, "notes/a.part")
            assertEquals(listOf("notes/a"), storage.list().map { it.path })
        }
    }

    @Test
    fun driveNeverUsesOneAccountsTokenForAnother() = runBlocking {
        DriveServer().use { server ->
            val auth = auth(server)
            assertEquals("access-1", auth.token("refresh-1"))
            server.refresh = "refresh-2"
            server.access = "access-2"
            assertEquals("access-2", auth.token("refresh-2"))
        }
    }

    @Test
    fun driveRenewsItsTokenAndSaysWhenItCannot() = runBlocking {
        DriveServer().use { server ->
            val storage = DriveStorage(http, auth(server), "refresh-1", server.hosts)
            storage.put("library_x", byteArrayOf(1), null, "")
            server.access = "access-2"
            assertEquals(1, storage.list().size)
            server.refresh = "taken back"
            server.access = "access-3"
            assertEquals(SyncProblem.SignInNeeded, assertFailsWith<SyncException> { storage.list() }.problem)
        }
        Unit
    }

    @Test
    fun driveTellsAFullDriveFromAForbiddenOneAndDropsOldCopies() = runBlocking {
        DriveServer().use { server ->
            val storage = DriveStorage(http, auth(server), "refresh-1", server.hosts, patience = 1)
            // The same path twice, as an upload leaves it when its answer was lost.
            storage.put("notes/a", byteArrayOf(1), null, "")
            storage.put("notes/a", byteArrayOf(2), null, "")
            val listed = storage.list().single()
            assertEquals(2, storage.get(listed, 10)!!.single())
            storage.delete(listed)
            assertEquals(0, server.files.size)
            fun refuse(reason: String) {
                server.before = { exchange ->
                    exchange.requestURI.path.startsWith("/upload").also { if (it) exchange.reply(403, """{"error":{"errors":[{"reason":"$reason"}]}}""".encodeToByteArray()) }
                }
            }
            for ((reason, problem) in listOf("storageQuotaExceeded" to SyncProblem.StorageFull, "userRateLimitExceeded" to SyncProblem.ServerTrouble, "insufficientPermissions" to SyncProblem.NoPermission)) {
                refuse(reason)
                assertEquals(problem, assertFailsWith<SyncException> { storage.put("notes/b", byteArrayOf(1), null, "") }.problem)
            }
        }
        Unit
    }

    @Test
    fun driveTakesASmallFileInOneRequestAndABigOneInASession() = runBlocking {
        DriveServer().use { server ->
            val storage = DriveStorage(http, auth(server), "refresh-1", server.hosts)
            storage.list()
            for ((size, requests) in listOf(0 to 1, 3_000 to 1, 5 * 1024 * 1024 + 1 to 2)) {
                val bytes = ByteArray(size) { (it * 31).toByte() }
                val before = server.seen.size
                storage.put("notes/$size", bytes, null, "")
                assertEquals(requests, server.seen.size - before, "$size bytes")
                val listed = storage.list().single { it.path == "notes/$size" }
                assertContentEquals(bytes, storage.get(listed, size + 1))
                // Written over, and not beside.
                storage.put("notes/$size", bytes + 1, listed, "")
                assertContentEquals(bytes + 1, storage.get(storage.list().single { it.path == "notes/$size" }, size + 1))
            }
            assertEquals(3, server.files.size)
        }
    }

    @Test
    fun driveIsAskedAgainWhenItWasAskedTooMuch() = runBlocking {
        DriveServer().use { server ->
            val storage = DriveStorage(http, auth(server), "refresh-1", server.hosts, patience = 1)
            val refusals = java.util.concurrent.atomic.AtomicInteger(2)
            server.before = { exchange ->
                (exchange.requestURI.path.startsWith("/upload") && refusals.getAndDecrement() > 0).also {
                    if (it) exchange.reply(403, """{"error":{"errors":[{"reason":"userRateLimitExceeded"}]}}""".encodeToByteArray())
                }
            }
            storage.put("notes/a", byteArrayOf(1), null, "")
            assertEquals(1, server.files.size)
        }
    }

    @Test
    fun theBrowserComesBackToThisComputer() = runBlocking {
        val returned = LoopbackBrowser({ "Done <b>" }) { page ->
            val redirect = page.substringAfter("to=")
            Thread {
                assertEquals(404, (URI("$redirect/favicon.ico").toURL().openConnection() as java.net.HttpURLConnection).responseCode)
                assertContains(URI("$redirect/?state=s&code=c").toURL().readText(), "Done &lt;b>")
            }.start()
        }.open { "http://page/?to=$it" }
        assertTrue(returned!!.address.startsWith("http://127.0.0.1:"))
        assertTrue(returned.address.endsWith("/?state=s&code=c"))
    }

    @Test
    fun secretsAreInAFileOfThisUserAlone() {
        val file = Files.createTempDirectory("sheaf").resolve("sync/secrets.json").toFile()
        val secrets = FileSecrets(file)
        assertNull(secrets.get("a"))
        secrets.set("a", "one")
        secrets.set("b", "two")
        assertEquals("one", FileSecrets(file).get("a"))
        assertEquals("rw-------", java.nio.file.attribute.PosixFilePermissions.toString(Files.getPosixFilePermissions(file.toPath())))
        secrets.set("a", null)
        secrets.set("b", null)
        assertFalse(file.exists())
    }
}

private fun HttpUrl.toUri() = URI(toString())
