// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.service

import app.sheaf.core.sync.syncHttpClient
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FeedbackKeeperTest {
    private val folder: File = Files.createTempDirectory("sheaf-feedback").toFile()
    private var said = """{"threads":[]}"""
    private val server = LocalServer { path, _, _ ->
        when (path) {
            "/v1/picture" -> LocalServer.Answer(200, """{"picture":"p1"}""")
            "/v1/look" -> LocalServer.Answer(200, said)
            else -> LocalServer.Answer(200, "{}")
        }
    }

    @AfterTest
    fun close() = server.close()

    private fun keeper() = FeedbackKeeper(folder, server.address, { listOf("version" to "0.2.0") }, { 5_000 }, ::syncHttpClient)

    private fun LocalServer.Asked.field(name: String) = Json.parseToJsonElement(text).jsonObject[name]?.jsonPrimitive?.content

    @Test
    fun aDraftIsKeptUntilItIsSentAndTheNextIsNew() = runTest {
        keeper().apply {
            begin(picture = byteArrayOf(1, 2, 3))
            write { it.copy(text = "It is slow", kind = FeedbackKind.Opinion) }
        }
        val keeper = keeper().apply { open() }
        // Shaken again before it was sent, it goes on with the same one, and keeps its picture.
        keeper.begin(picture = byteArrayOf(9))
        val draft = assertNotNull(keeper.draft.value)
        assertEquals("It is slow", draft.text)
        assertEquals(listOf<Byte>(1, 2, 3), File(draft.picture!!).readBytes().toList())
        assertTrue(keeper.send())
        assertNull(keeper.draft.value)
        assertEquals(FeedbackStatus.Sent, keeper.threads.value.single().status)
        assertEquals(listOf("/v1/picture", "/v1/send"), server.asked.map { it.path })
        assertEquals("p1", server.asked.last().field("picture"))
        assertEquals("Opinion", server.asked.last().field("kind"))
        keeper.begin()
        assertEquals("", keeper.draft.value!!.text)
        assertNull(keeper.draft.value!!.picture)
    }

    @Test
    fun withoutAConnectionItWaitsAndGoesOnce() = runTest {
        val keeper = keeper()
        keeper.begin()
        keeper.write { it.copy(text = "Hello") }
        server.up = false
        assertFalse(keeper.send())
        assertEquals(FeedbackStatus.Waiting, keeper.threads.value.single().status)
        server.up = true
        val later = keeper().apply { open(); look() }
        assertEquals(FeedbackStatus.Sent, later.threads.value.single().status)
        later.look()
        assertEquals(1, server.asked.count { it.path == "/v1/send" })
    }

    @Test
    fun answersComeBackAndAreNewUntilSeen() = runTest {
        val keeper = keeper()
        keeper.begin()
        keeper.write { it.copy(text = "Hello") }
        keeper.send()
        val id = keeper.threads.value.single().id
        said = """{"threads":[{"id":"$id","status":"Planned","replies":[{"id":"r1","text":"Thank you","at":9000}]},{"id":"other","status":"Done"}]}"""
        keeper.look()
        val thread = keeper.threads.value.single()
        assertEquals(FeedbackStatus.Planned, thread.status)
        assertEquals(listOf("Thank you"), thread.replies.map { it.text })
        assertTrue(thread.unread)
        keeper.seen(id)
        keeper.look()
        assertFalse(keeper.threads.value.single().unread)
        assertTrue(keeper.answer(id, " One more thing "))
        assertEquals("One more thing", server.asked.last().field("text"))
        assertEquals(2, keeper.threads.value.single().replies.size)
    }

    @Test
    fun deletingTakesItAwayOnBothSides() = runTest {
        val keeper = keeper()
        keeper.begin(picture = byteArrayOf(1))
        keeper.send()
        val id = keeper.threads.value.single().id
        server.up = false
        assertFalse(keeper.delete(id))
        server.up = true
        assertTrue(keeper.delete(id))
        assertEquals("/v1/delete", server.asked.last().path)
        assertEquals(emptyList(), keeper.threads.value)
        assertEquals(emptyList(), folder.listFiles { f -> f.name.endsWith(".jpg") }!!.toList())
    }

    @Test
    fun aDraftThatIsThrownAwayLeavesNothing() = runTest {
        val keeper = keeper()
        keeper.begin(picture = byteArrayOf(1))
        keeper.throwAway()
        assertNull(keeper.draft.value)
        assertEquals(emptyList(), folder.listFiles { f -> f.name.endsWith(".jpg") }!!.toList())
        assertEquals(0, server.asked.size)
    }
}
