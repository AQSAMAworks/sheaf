// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import app.sheaf.core.model.RelatedBy

/** The map of the notes. Part of [SheafStrings]. */
interface MapStrings {
    /** Its place in the dock, the rail and the drawer. */
    val noteMap: String
    val closeMap: String
    val wholeMap: String
    val mapOptions: String

    /** From a note: to its place on the map. */
    val showOnNoteMap: String

    /** Over the small picture of a note's neighbours, at its end. */
    val aroundThisNote: String

    // One note chosen, and the ones around it
    fun neighbours(count: Int): String
    fun neighbourAt(index: Int, count: Int): String
    val nextNeighbour: String
    val previousNeighbour: String
    val noNeighbours: String
    val tapToOpen: String
    val tapOrSwipe: String
    val linksToIt: String
    val linkedFromIt: String
    val linkedBothWays: String
    val maybeRelated: String

    /** Why two notes may belong together. */
    fun relatedBecause(by: RelatedBy.Shared): String
    val linkThem: String
    val notesLinked: String
    val couldNotLink: String
    val chooseOnMap: String

    // Options
    val mapColour: String
    val colourFolder: String
    val colourRecent: String
    val colourTodos: String
    val colourFolderHint: String
    val colourRecentHint: String
    val colourTodosHint: String
    val backInTime: String
    val timeNow: String
    val backToNow: String
    val offerLinks: String
    val offerLinksHint: String

    // Search
    val searchNoteMap: String
    val nothingLit: String

    // The first time, and an empty library
    val mapTip: String
    val emptyMap: String
    val emptyMapHint: String

    /** An island for a screen reader: its name and how many notes are on it. */
    fun islandWithNotes(name: String, count: Int): String

    /** Around which note loosely linked notes gather, when they are in no folder. */
    fun around(title: String): String
}

internal object EnglishMapStrings : MapStrings {
    override val noteMap = "Map"
    override val closeMap = "Close the map"
    override val wholeMap = "See the whole map"
    override val mapOptions = "Map options"
    override val showOnNoteMap = "Show on the map"
    override val aroundThisNote = "Around it on the map"

    override fun neighbours(count: Int) = if (count == 1) "1 neighbour" else "$count neighbours"
    override fun neighbourAt(index: Int, count: Int) = "$index of $count"
    override val nextNeighbour = "Next neighbour"
    override val previousNeighbour = "Previous neighbour"
    override val noNeighbours = "No links yet"
    override val tapToOpen = "Tap to open"
    override val tapOrSwipe = "Tap to open, swipe for neighbours"
    override val linksToIt = "This note links to it"
    override val linkedFromIt = "It links to this note"
    override val linkedBothWays = "They link to each other"
    override val maybeRelated = "May belong together"
    override fun relatedBecause(by: RelatedBy.Shared) = listOfNotNull(
        by.tags.takeIf { it.isNotEmpty() }?.let { tags -> "Both are tagged " + tags.joinToString(" ") { "#$it" } + "." },
        by.words.takeIf { it.isNotEmpty() }?.let { words -> "Both speak of " + words.joinToString(", ") + "." },
    ).joinToString(" ")
    override val linkThem = "Link them"
    override val notesLinked = "Notes linked"
    override val couldNotLink = "These notes couldn’t be linked"
    override val chooseOnMap = "Show its neighbours"

    override val mapColour = "Colour shows"
    override val colourFolder = "Folder"
    override val colourRecent = "Recent"
    override val colourTodos = "To-dos"
    override val colourFolderHint = "Each island has its folder’s colour"
    override val colourRecentHint = "The stronger the colour, the newer the last edit"
    override val colourTodosHint = "Notes with something left to do stay lit"
    override val backInTime = "Back in time"
    override val timeNow = "Now"
    override val backToNow = "Back to now"
    override val offerLinks = "Suggest missing links"
    override val offerLinksHint = "Found on this device, never sent anywhere"

    override val searchNoteMap = "A word or #tag"
    override val nothingLit = "No match"

    override val mapTip = "Pinch to zoom, tap a note to see what it is linked to"
    override val emptyMap = "Your map starts with a note"
    override val emptyMapHint = "Each note becomes a sheet of paper here, on the island of its folder."
    override fun islandWithNotes(name: String, count: Int) = if (count == 1) "$name, 1 note" else "$name, $count notes"
    override fun around(title: String) = title
}

internal object ArabicMapStrings : MapStrings {
    override val noteMap = "الخريطة"
    override val closeMap = "إغلاق الخريطة"
    override val wholeMap = "عرض الخريطة كلها"
    override val mapOptions = "خيارات الخريطة"
    override val showOnNoteMap = "عرض على الخريطة"
    override val aroundThisNote = "جوارها على الخريطة"

    override fun neighbours(count: Int) = when (arabicPlural(count.toLong())) {
        ArabicPlural.Zero -> noNeighbours
        ArabicPlural.One -> "جار واحد"
        ArabicPlural.Two -> "جاران"
        ArabicPlural.Few -> "$count جيران"
        ArabicPlural.Many -> "$count جارًا"
        ArabicPlural.Other -> "$count جار"
    }
    override fun neighbourAt(index: Int, count: Int) = "$index من $count"
    override val nextNeighbour = "الجار التالي"
    override val previousNeighbour = "الجار السابق"
    override val noNeighbours = "لا روابط بعد"
    override val tapToOpen = "المس لتفتحها"
    override val tapOrSwipe = "المس لتفتحها، أو اسحب لترى جيرانها"
    override val linksToIt = "هذه الملاحظة تشير إليها"
    override val linkedFromIt = "تشير إلى هذه الملاحظة"
    override val linkedBothWays = "كل منهما تشير إلى الأخرى"
    override val maybeRelated = "قد تكون لها صلة"
    override fun relatedBecause(by: RelatedBy.Shared) = listOfNotNull(
        by.tags.takeIf { it.isNotEmpty() }?.let { tags -> "في كلتيهما " + tags.joinToString(" ") { "#$it" } + "." },
        by.words.takeIf { it.isNotEmpty() }?.let { words -> "كلتاهما تذكر: " + words.joinToString("، ") + "." },
    ).joinToString(" ")
    override val linkThem = "اربطهما"
    override val notesLinked = "رُبطت الملاحظتان"
    override val couldNotLink = "تعذّر ربط الملاحظتين"
    override val chooseOnMap = "عرض جيرانها"

    override val mapColour = "اللون يقول"
    override val colourFolder = "المجلد"
    override val colourRecent = "الأحدث"
    override val colourTodos = "المهام"
    override val colourFolderHint = "لكل جزيرة لون مجلدها"
    override val colourRecentHint = "كلما قوي اللون كان آخر تعديل أقرب"
    override val colourTodosHint = "تبقى مضاءة كل ملاحظة فيها مهام لم تُنجز"
    override val backInTime = "ارجع بالزمن"
    override val timeNow = "الآن"
    override val backToNow = "العودة إلى الآن"
    override val offerLinks = "اقترح روابط ناقصة"
    override val offerLinksHint = "تُكتشف على هذا الجهاز ولا يُرسل منها شيء"

    override val searchNoteMap = "كلمة أو #وسم"
    override val nothingLit = "لا نتيجة"

    override val mapTip = "قرّب بإصبعين، والمس ملاحظة لترى ما يرتبط بها"
    override val emptyMap = "تبدأ خريطتك بملاحظة"
    override val emptyMapHint = "تصير كل ملاحظة ورقة هنا، على جزيرة مجلدها."
    override fun islandWithNotes(name: String, count: Int) = when (arabicPlural(count.toLong())) {
        ArabicPlural.Zero -> name
        ArabicPlural.One -> "$name، ملاحظة واحدة"
        ArabicPlural.Two -> "$name، ملاحظتان"
        ArabicPlural.Few -> "$name، $count ملاحظات"
        ArabicPlural.Many -> "$name، $count ملاحظة"
        ArabicPlural.Other -> "$name، $count ملاحظة"
    }
    override fun around(title: String) = title
}
