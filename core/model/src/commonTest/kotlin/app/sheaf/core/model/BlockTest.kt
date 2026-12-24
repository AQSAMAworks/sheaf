// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BlockTest {
    @Test
    fun textJoinsSpans() {
        val block = Block(
            id = BlockId("1@1"),
            parent = null,
            depth = 0,
            kind = BlockKind.Paragraph,
            spans = listOf(Span("Hello "), Span("world", setOf(TextStyle.Bold))),
        )
        assertEquals("Hello world", block.text)
    }

    @Test
    fun headingLevelIsChecked() {
        assertFailsWith<IllegalArgumentException> { BlockKind.Heading(4) }
    }

    @Test
    fun dividersAndImagesHaveNoText() {
        assertFalse(BlockKind.Divider.hasText)
        assertFalse(BlockKind.Image("abc").hasText)
        assertTrue(BlockKind.Todo(checked = false).hasText)
    }

    @Test
    fun whatIsAttachedIsNamedButNotTypedIn() {
        val place = BlockKind.Place(33_337_900, 44_393_300, 16, "", "")
        val sound = BlockKind.Audio("abc", 1_000, "")
        for (kind in listOf(BlockKind.Image("abc"), place, sound)) {
            assertTrue(kind.isNamed, "$kind")
            assertFalse(kind.hasText, "$kind")
        }
        assertFalse(BlockKind.Paragraph.isNamed)
        assertFalse(BlockKind.Divider.isNamed)
    }
}
