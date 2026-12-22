// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import kotlin.test.Test
import kotlin.test.assertEquals

class RowPreviewTest {
    @Test
    fun linesBecomeOneLineWithSeparators() {
        assertEquals("Milk\u00A0· Bread\u00A0· Coffee beans", rowPreview("Milk\n Bread \n\nCoffee   beans", emptyList()))
    }

    @Test
    fun aTrailingTagTheRowShowsGoes() {
        assertEquals("Milk\u00A0· For the week", rowPreview("Milk\nFor the week #home", listOf("Home")))
        assertEquals("Milk", rowPreview("Milk\n#home #work", listOf("home", "work")))
    }

    @Test
    fun otherTagsAndTagsInTheMiddleStay() {
        assertEquals("For the week #home", rowPreview("For the week #home", listOf("work")))
        assertEquals("#home is where the heart is", rowPreview("#home is where the heart is", listOf("home")))
        assertEquals("للأسبوع", rowPreview("للأسبوع #منزل", listOf("منزل")))
    }

    @Test
    fun aLoneHashIsText() {
        assertEquals("Price #", rowPreview("Price #", listOf("")))
        assertEquals("", rowPreview("  \n ", emptyList()))
    }

    @Test
    fun aSearchSnippetEndsBeforeTheTagsTheRowShows() {
        fun shown(snippet: String, vararg marks: IntRange) = snippet.take(snippetEnd(snippet, marks.toList(), listOf("work", "plan")))
        assertEquals("Ship the plan", shown("Ship the plan #work #Plan "))
        assertEquals("Ship #other", shown("Ship #other #work"))
        assertEquals("Ship it #work", shown("Ship it #work", 9..12), "a tag that matched stays")
        assertEquals("", shown("#work"))
        assertEquals("Plain words", shown("Plain words"))
    }
}
