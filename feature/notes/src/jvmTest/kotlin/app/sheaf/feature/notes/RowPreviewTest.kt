// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import kotlin.test.Test
import kotlin.test.assertEquals

class RowPreviewTest {
    @Test
    fun linesBecomeOneLineWithSeparators() {
        assertEquals("Milk · Bread · Coffee beans", rowPreview("Milk\n Bread \n\nCoffee   beans", emptyList()))
    }

    @Test
    fun aTrailingTagTheRowShowsGoes() {
        assertEquals("Milk · For the week", rowPreview("Milk\nFor the week #home", listOf("Home")))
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
}
