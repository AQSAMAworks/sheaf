// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ExportFilesTest {
    @Test
    fun namesAreSafeAndUnique() {
        val names = exportFileNames(listOf("Groceries", "groceries", "", "a/b: c?", "Trip...", "  ", "قائمة التسوق", "Groceries"), "Untitled")
        assertEquals(
            listOf("Groceries.md", "groceries (2).md", "Untitled.md", "a-b- c-.md", "Trip.md", "Untitled (2).md", "قائمة التسوق.md", "Groceries (3).md"),
            names,
        )
    }

    @Test
    fun longTitlesAreCut() {
        val name = exportFileNames(listOf("x".repeat(300)), "Untitled").single()
        assertTrue(name.length <= 83, name)
    }
}
