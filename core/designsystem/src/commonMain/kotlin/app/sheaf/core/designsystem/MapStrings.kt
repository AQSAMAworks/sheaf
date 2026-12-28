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

    /** What a note is linked with, and what may belong with it; counted apart, since the second is only a guess. */
    fun around(links: Int, suggestions: Int): String
    fun neighbourAt(index: Int, count: Int): String
    val nextNeighbour: String
    val previousNeighbour: String
    val noNeighbours: String

    /** Why the note on a card is there, as seen from [title], the chosen one. */
    fun mentionedIn(title: String): String
    fun mentions(title: String): String
    fun linkedBothWays(title: String): String
    fun mayBelongWith(title: String): String

    /** On the cards of a note without links: another note of its [island], or of those in no folder. */
    fun alsoOn(island: String?): String

    /** Someone's own words, as they stand in the note. */
    fun quoted(from: Boolean): String

    /** Why two notes may belong together. */
    fun relatedBecause(by: RelatedBy.Shared): String
    val linkThem: String
    val notRelated: String

    /** Over a card, before what the two notes have to do with each other: there is a link, or only a guess at one. */
    val linkedNote: String
    val suggestedLink: String

    /** What "Link them" is going to do, said before it is done. */
    fun linkWill(from: String, to: String, atEnd: Boolean): String

    /** The buttons of a card, where there is room for a word. */
    val moveNote: String
    val linkNote: String
    val closeCard: String

    /** On a note without links: what else lies on its island. */
    val othersNearby: String

    /** Begins a link from the chosen note to the next one touched. */
    val linkTo: String
    fun tapToLink(title: String): String

    /** After a link was made in the note [from]: on words it had already, or on a line at its end. */
    fun linkedTo(from: String, to: String, atEnd: Boolean): String
    val couldNotLink: String
    val linkStays: String
    val keptApart: String

    /** Over the whole map: so many pairs of notes look related and have no link. */
    fun linksOffered(count: Int): String

    // A sheet in the hand, on its way to another island
    fun dropOn(island: String): String
    val dropSomewhere: String
    val chooseOnMap: String

    // Options
    val mapColour: String
    val colourFolder: String
    val colourRecent: String
    val colourTodos: String
    val colourAlone: String

    /** What each of them would show now, said on its tile. */
    fun colourFolderHint(folders: Int): String
    fun colourRecentHint(notes: Int): String
    fun colourTodosHint(todos: Int): String
    fun colourAloneHint(notes: Int): String

    /** What the lines between the sheets are. */
    val lineLink: String
    val lineSuggested: String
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

    /** The island of the notes in no folder, for someone who has no folders. */
    val otherNotes: String

    /** An island of notes written from one month to another: months 1 to 12. It breaks only between the two. */
    fun writtenBetween(fromMonth: Int, fromYear: Int, toMonth: Int, toYear: Int): String
}

internal object EnglishMapStrings : MapStrings {
    override val noteMap = "Map"
    override val closeMap = "Close the map"
    override val wholeMap = "See the whole map"
    override val mapOptions = "Map options"
    override val showOnNoteMap = "Show on the map"
    override val aroundThisNote = "Around it on the map"

    override fun around(links: Int, suggestions: Int) = listOfNotNull(
        if (links == 0) noNeighbours.takeIf { suggestions == 0 } else if (links == 1) "1 link" else "$links links",
        if (suggestions == 0) null else if (suggestions == 1) "1 suggestion" else "$suggestions suggestions",
    ).joinToString(" · ")
    override fun neighbourAt(index: Int, count: Int) = "$index of $count"
    override val nextNeighbour = "Next neighbour"
    override val previousNeighbour = "Previous neighbour"
    override val noNeighbours = "No links yet"
    override fun mentionedIn(title: String) = "Mentioned in “$title”"
    override fun mentions(title: String) = "Mentions “$title”"
    override fun linkedBothWays(title: String) = "Linked both ways with “$title”"
    override fun mayBelongWith(title: String) = "May belong with “$title”"
    override fun alsoOn(island: String?) = if (island == null) "Also in no folder" else "Also in $island"
    override fun quoted(from: Boolean) = if (from) "“" else "”"
    override fun relatedBecause(by: RelatedBy.Shared) = listOfNotNull(
        by.tags.takeIf { it.isNotEmpty() }?.let { tags -> "Both are tagged " + tags.joinToString(" ") { "#$it" } + "." },
        by.words.takeIf { it.isNotEmpty() }?.let { words -> "Both speak of " + words.joinToString(", ") + "." },
    ).joinToString(" ")
    override val linkThem = "Link them"
    override val notRelated = "Not related"
    override val linkedNote = "Linked note"
    override val suggestedLink = "Suggested link"
    override fun linkWill(from: String, to: String, atEnd: Boolean) = if (atEnd) "Adds a link at the end of “$from”" else "Its name in “$from” becomes a link"
    override val moveNote = "Move"
    override val linkNote = "Link"
    override val closeCard = "Close the card"
    override val othersNearby = "Others nearby"
    override val linkTo = "Link to…"
    override fun tapToLink(title: String) = "Tap the note to link “$title” to"
    override fun linkedTo(from: String, to: String, atEnd: Boolean) = if (atEnd) "Link to “$to” added at the end of “$from”" else "“$from” now links to “$to”"
    override val couldNotLink = "These notes couldn’t be linked"
    override val linkStays = "Something was written there since, so the link stays"
    override val keptApart = "Won’t suggest these two again"
    override fun linksOffered(count: Int) = if (count == 1) "1 possible link" else "$count possible links"
    override fun dropOn(island: String) = "Move to $island"
    override val dropSomewhere = "Drop it on an island"
    override val chooseOnMap = "Show its neighbours"

    override val mapColour = "Show on the map"
    override val colourFolder = "Everything"
    override val colourRecent = "Lately edited"
    override val colourTodos = "To-dos"
    override val colourAlone = "Without links"
    override fun colourFolderHint(folders: Int) = if (folders == 0) "All your notes" else if (folders == 1) "1 folder" else "$folders folders"
    override fun colourRecentHint(notes: Int) = if (notes == 0) "Nothing this week" else if (notes == 1) "1 note this week" else "$notes notes this week"
    override fun colourTodosHint(todos: Int) = if (todos == 0) "Nothing left to do" else "$todos left to do"
    override fun colourAloneHint(notes: Int) = if (notes == 0) "All are linked" else if (notes == 1) "1 note stands alone" else "$notes notes stand alone"
    override val lineLink = "Link"
    override val lineSuggested = "Suggestion"
    override val backInTime = "Back in time"
    override val timeNow = "Now"
    override val backToNow = "Back to now"
    override val offerLinks = "Suggest links"
    override val offerLinksHint = "Notes that say similar things are joined by dots. Worked out on this device"

    override val searchNoteMap = "A word or #tag"
    override val nothingLit = "No match"

    override val mapTip = "Pinch to zoom, tap a note to see what it is linked to"
    override val emptyMap = "Your map starts with a note"
    override val emptyMapHint = "Each note becomes a sheet of paper here, on the island of its folder."
    override fun islandWithNotes(name: String, count: Int) = if (count == 1) "$name, 1 note" else "$name, $count notes"
    override val otherNotes = "Everything else"
    override fun writtenBetween(fromMonth: Int, fromYear: Int, toMonth: Int, toYear: Int): String {
        fun short(month: Int) = EnglishCalendarStrings.monthName(month).take(3)
        return when {
            fromYear != toYear -> "${short(fromMonth)}\u00A0$fromYear\u00A0– ${short(toMonth)}\u00A0$toYear"
            fromMonth != toMonth -> "${short(fromMonth)} – ${short(toMonth)} $toYear"
            else -> "${short(toMonth)} $toYear"
        }
    }
}

internal object ArabicMapStrings : MapStrings {
    override val noteMap = "الخريطة"
    override val closeMap = "إغلاق الخريطة"
    override val wholeMap = "عرض الخريطة كلها"
    override val mapOptions = "خيارات الخريطة"
    override val showOnNoteMap = "عرض على الخريطة"
    override val aroundThisNote = "جاراتها على الخريطة"

    override fun around(links: Int, suggestions: Int) = listOfNotNull(
        when (arabicPlural(links.toLong())) {
            ArabicPlural.Zero -> noNeighbours.takeIf { suggestions == 0 }
            ArabicPlural.One -> "رابط واحد"
            ArabicPlural.Two -> "رابطان"
            ArabicPlural.Few -> "$links روابط"
            ArabicPlural.Many -> "$links رابطًا"
            ArabicPlural.Other -> "$links رابط"
        },
        when (arabicPlural(suggestions.toLong())) {
            ArabicPlural.Zero -> null
            ArabicPlural.One -> "اقتراح واحد"
            ArabicPlural.Two -> "اقتراحان"
            ArabicPlural.Few -> "$suggestions اقتراحات"
            ArabicPlural.Many -> "$suggestions اقتراحًا"
            ArabicPlural.Other -> "$suggestions اقتراح"
        },
    ).joinToString(" · ")
    override fun neighbourAt(index: Int, count: Int) = "$index من $count"
    override val nextNeighbour = "الملاحظة التالية"
    override val previousNeighbour = "الملاحظة السابقة"
    override val noNeighbours = "لا روابط بعد"
    override fun mentionedIn(title: String) = "مذكورة في «$title»"
    override fun mentions(title: String) = "تذكر «$title»"
    override fun linkedBothWays(title: String) = "كل منهما تذكر الأخرى: «$title»"
    override fun mayBelongWith(title: String) = "ربما ترتبط بـ «$title»"
    override fun alsoOn(island: String?) = if (island == null) "بلا مجلد أيضًا" else "معها في $island"
    override fun quoted(from: Boolean) = if (from) "«" else "»"
    override fun relatedBecause(by: RelatedBy.Shared) = listOfNotNull(
        by.tags.takeIf { it.isNotEmpty() }?.let { tags -> "تشتركان في الوسم " + tags.joinToString(" ") { "#$it" } + "." },
        by.words.takeIf { it.isNotEmpty() }?.let { words -> "تشتركان في كلمات: " + words.joinToString("، ") + "." },
    ).joinToString(" ")
    override val linkThem = "اربطهما"
    override val notRelated = "لا علاقة"
    override val linkedNote = "ملاحظة مرتبطة"
    override val suggestedLink = "رابط مقترح"
    override fun linkWill(from: String, to: String, atEnd: Boolean) = if (atEnd) "يُضاف رابط في آخر «$from»" else "يصبح اسمها في «$from» رابطًا"
    override val moveNote = "نقل"
    override val linkNote = "ربط"
    override val closeCard = "إغلاق البطاقة"
    override val othersNearby = "ملاحظات مجاورة"
    override val linkTo = "ربط بملاحظة…"
    override fun tapToLink(title: String) = "المس الملاحظة التي تريد ربط «$title» بها"
    override fun linkedTo(from: String, to: String, atEnd: Boolean) = if (atEnd) "أُضيف في آخر «$from» رابط إلى «$to»" else "في «$from» الآن رابط إلى «$to»"
    override val couldNotLink = "تعذّر ربط الملاحظتين"
    override val linkStays = "تغيّر النص بعد الربط، فبقي الرابط"
    override val keptApart = "لن يُقترح ربطهما مرة أخرى"
    override fun linksOffered(count: Int) = when (arabicPlural(count.toLong())) {
        ArabicPlural.Zero, ArabicPlural.One -> "اقتراح للربط"
        ArabicPlural.Two -> "اقتراحان للربط"
        ArabicPlural.Few -> "$count اقتراحات للربط"
        ArabicPlural.Many -> "$count اقتراحًا للربط"
        ArabicPlural.Other -> "$count اقتراح للربط"
    }
    override fun dropOn(island: String) = "نقل إلى $island"
    override val dropSomewhere = "أفلتها على جزيرة"
    override val chooseOnMap = "عرض ما يرتبط بها"

    override val mapColour = "أظهر على الخريطة"
    override val colourFolder = "كل شيء"
    override val colourRecent = "المعدّلة حديثًا"
    override val colourTodos = "المهام"
    override val colourAlone = "بلا روابط"
    override fun colourFolderHint(folders: Int) = when (arabicPlural(folders.toLong())) {
        ArabicPlural.Zero -> "كل ملاحظاتك"
        ArabicPlural.One -> "مجلد واحد"
        ArabicPlural.Two -> "مجلدان"
        ArabicPlural.Few -> "$folders مجلدات"
        ArabicPlural.Many -> "$folders مجلدًا"
        ArabicPlural.Other -> "$folders مجلد"
    }
    private fun notes(count: Int, none: String) = when (arabicPlural(count.toLong())) {
        ArabicPlural.Zero -> none
        ArabicPlural.One -> "ملاحظة واحدة"
        ArabicPlural.Two -> "ملاحظتان"
        ArabicPlural.Few -> "$count ملاحظات"
        ArabicPlural.Many, ArabicPlural.Other -> "$count ملاحظة"
    }
    override fun colourRecentHint(notes: Int) = if (notes == 0) "لا شيء هذا الأسبوع" else notes(notes, "") + " هذا الأسبوع"
    override fun colourTodosHint(todos: Int) = when (arabicPlural(todos.toLong())) {
        ArabicPlural.Zero -> "لا مهام متبقية"
        ArabicPlural.One -> "مهمة متبقية"
        ArabicPlural.Two -> "مهمتان متبقيتان"
        ArabicPlural.Few -> "$todos مهام متبقية"
        ArabicPlural.Many, ArabicPlural.Other -> "$todos مهمة متبقية"
    }
    override fun colourAloneHint(notes: Int) = notes(notes, "كلها مترابطة")
    override val lineLink = "رابط"
    override val lineSuggested = "اقتراح"
    override val backInTime = "الخريطة في تاريخ سابق"
    override val timeNow = "الآن"
    override val backToNow = "العودة إلى الآن"
    override val offerLinks = "اقترح روابط محتملة"
    override val offerLinksHint = "تصل النقاط بين ملاحظات تتشابه كلماتها. يُستخرج ذلك على جهازك"

    override val searchNoteMap = "كلمة أو #وسم"
    override val nothingLit = "لا نتيجة"

    override val mapTip = "قرّب بإصبعين، والمس ملاحظة لترى ما يرتبط بها"
    override val emptyMap = "تبدأ خريطتك بملاحظة"
    override val emptyMapHint = "تظهر كل ملاحظة هنا كورقة، على جزيرة مجلدها."
    override fun islandWithNotes(name: String, count: Int) = when (arabicPlural(count.toLong())) {
        ArabicPlural.Zero -> name
        ArabicPlural.One -> "$name، ملاحظة واحدة"
        ArabicPlural.Two -> "$name، ملاحظتان"
        ArabicPlural.Few -> "$name، $count ملاحظات"
        ArabicPlural.Many -> "$name، $count ملاحظة"
        ArabicPlural.Other -> "$name، $count ملاحظة"
    }
    override val otherNotes = "باقي الملاحظات"
    override fun writtenBetween(fromMonth: Int, fromYear: Int, toMonth: Int, toYear: Int): String {
        fun name(month: Int) = ArabicCalendarStrings.monthName(month).replace(' ', '\u00A0')
        // Its months have no short forms, and two of them with a year are wider than what they are the name of.
        val part = if (fromYear != toYear) null else when (fromMonth to toMonth) {
            1 to 3 -> "الربع الأول"
            4 to 6 -> "الربع الثاني"
            7 to 9 -> "الربع الثالث"
            10 to 12 -> "الربع الرابع"
            1 to 6 -> "النصف الأول"
            7 to 12 -> "النصف الثاني"
            1 to 12 -> "سنة"
            else -> null
        }
        return when {
            part != null -> "$part $toYear"
            fromYear != toYear -> "${name(fromMonth)}\u00A0$fromYear\u00A0– ${name(toMonth)}\u00A0$toYear"
            fromMonth != toMonth -> "${name(fromMonth)}\u00A0– ${name(toMonth)}\u00A0$toYear"
            else -> "${name(toMonth)} $toYear"
        }
    }
}
