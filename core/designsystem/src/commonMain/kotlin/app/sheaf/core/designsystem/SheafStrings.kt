// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

/**
 * Every word the app shows, in one typed catalog per language. A missing translation is a compile error, and
 * plurals are code, so Arabic gets all six of its forms (zero, one, two, few, many, other) rather than the
 * English two. Screens read the catalog through `SheafTheme.strings`.
 *
 * Wording follows the calm ink style: short, plain, sentence case, no exclamation marks.
 */
interface SheafStrings {
    /** The BCP 47 language this catalog speaks. */
    val language: String

    /** Whether the language is written right to left. */
    val rightToLeft: Boolean

    // Shared
    val untitled: String
    val back: String
    val cancel: String
    val keep: String
    val delete: String
    val create: String
    val rename: String
    val restore: String
    val name: String
    val current: String

    // Home and the dock
    val allNotes: String
    val homeEmpty: String
    val filterAll: String
    val todos: String
    val noTodosLeft: String
    val noNotesWithTag: String
    val pinnedSection: String
    val notesSection: String
    val newNote: String
    val searchYourNotes: String
    val library: String

    // A note in a list
    val pinned: String
    val noteActions: String
    val pin: String
    val unpin: String
    val moveToFolder: String
    val moveToTrash: String
    fun todosDone(done: Int, total: Int): String

    /** Hashtags shown as #tag; a separate function so a language can change the mark. */
    fun tag(label: String): String = "#$label"

    // Folders
    val noFolder: String
    val newFolder: String
    val newFolderEllipsis: String
    val renameFolder: String
    val newFolderInside: String
    val notes: String
    val onThisPhone: String
    val close: String
    val recentlyDeleted: String
    val viewAsGallery: String
    val viewAsList: String
    val move: String

    /** When a note was last edited, at the top of the note: "December 11, 2026 at 10:31 PM". Months are 1 to 12. */
    fun editedStamp(day: Int, month: Int, year: Int, hour: Int, minute: Int): String
    val folders: String
    val foldersEmpty: String
    val notInFolder: String
    val folderActions: String
    val folder: String
    val folderEmpty: String
    val deleteFolderBody: String
    fun deleteNamed(name: String): String
    fun deleteNamedQuestion(name: String): String

    // Library and lists
    val tags: String
    val noNotesHere: String

    // Trash
    val trash: String
    val emptyTrashAction: String
    val trashEmpty: String
    val emptyTrashTitle: String
    val emptyTrashBody: String
    val deleteNoteBody: String
    fun edited(elapsed: Elapsed): String

    // Search
    val search: String
    val clear: String
    val searchHint: String
    fun results(count: Int, query: String): String

    // Editor
    val backToNotes: String
    val moreActions: String
    val titlePlaceholder: String
    val startWriting: String
    val picture: String
    val copyAsMarkdown: String
    val copied: String
    val share: String

    // Markdown import
    val importMarkdown: String
    val importMarkdownHint: String
    val importAction: String
    val pasteHere: String

    /** How long ago, said briefly, for a list: "5 min", "Yesterday". */
    fun ago(elapsed: Elapsed): String

    // Lists grouped by date, the way a notes app files them
    fun noteCount(count: Int): String
    val noAdditionalText: String
    fun dateGroup(group: DateGroup): String

    /** When a note in a list was last edited: a time today, "Yesterday", a weekday this week, else a date. */
    fun stamp(stamp: Stamp): String

    // The format bar above the keyboard
    val done: String
    val format: String
    val styleTitle: String
    val styleHeading: String
    val styleSubheading: String
    val styleBody: String
    val styleMonospaced: String
    val bulletedList: String
    val numberedList: String
    val checklist: String
    val quote: String
    val bold: String
    val italic: String
    val underline: String
    val strikethrough: String
    val indent: String
    val outdent: String

    // Editor (M3)
    val undo: String
    val redo: String
    val findInNote: String
    val findPrevious: String
    val findNext: String
    val closeFind: String
    val noMatches: String
    val duplicate: String
    val noteInfo: String
    val created: String
    val lastEdited: String
    val words: String
    val characters: String
    val blocks: String
    val noTags: String
    val hideKeyboard: String
    val insertImage: String
    val highlight: String
    val callout: String
    val toggleList: String
    val divider: String
    val expand: String
    val collapse: String
    val expanded: String
    val collapsed: String
    val openPicture: String
    val deletePicture: String
    val pictureMissing: String
    val inTrash: String
    val movedToTrash: String
    val paragraphStyles: String
    val textStyles: String
    val listsAndIndents: String
    val insertBlocks: String
    /** Which match of how many the find bar is on: "2 of 7". */
    fun matchOf(current: Int, total: Int): String
}

/** A heading in a date-grouped list. Months are 1 to 12. */
sealed interface DateGroup {
    data object Today : DateGroup
    data object Yesterday : DateGroup
    data object Previous7Days : DateGroup
    data object Previous30Days : DateGroup
    data class Month(val year: Int, val month: Int) : DateGroup
    data class Year(val year: Int) : DateGroup
}

/** The time beside a note in a list. Hours run 0 to 23, weekdays 1 (Monday) to 7, months 1 to 12. */
sealed interface Stamp {
    data class Time(val hour: Int, val minute: Int) : Stamp
    data object Yesterday : Stamp
    data class Weekday(val day: Int) : Stamp
    data class Date(val day: Int, val month: Int, val year: Int) : Stamp
}

/** Time since an edit, in the unit a person would say. */
sealed interface Elapsed {
    data object JustNow : Elapsed
    data class Minutes(val count: Long) : Elapsed
    data class Hours(val count: Long) : Elapsed
    data object Yesterday : Elapsed
    data class Days(val count: Long) : Elapsed
    data class Weeks(val count: Long) : Elapsed
    data class Months(val count: Long) : Elapsed
    data class Years(val count: Long) : Elapsed

    companion object {
        /** From [then] to [now], both in milliseconds. A time in the future counts as just now. */
        fun between(then: Long, now: Long): Elapsed {
            val minutes = (now - then).coerceAtLeast(0) / 60_000
            val hours = minutes / 60
            val days = hours / 24
            return when {
                minutes < 1 -> JustNow
                minutes < 60 -> Minutes(minutes)
                hours < 24 -> Hours(hours)
                days < 2 -> Yesterday
                days < 7 -> Days(days)
                days < 30 -> Weeks(days / 7)
                days < 365 -> Months(days / 30)
                else -> Years(days / 365)
            }
        }
    }
}

/** The catalog for a language tag such as "ar", "ar-IQ" or "en-GB". Anything but Arabic gets English. */
fun sheafStrings(languageTag: String): SheafStrings =
    if (languageTag.substringBefore('-').substringBefore('_').equals("ar", ignoreCase = true)) ArabicStrings else EnglishStrings

object EnglishStrings : SheafStrings {
    override val language = "en"
    override val rightToLeft = false

    override val untitled = "Untitled"
    override val back = "Back"
    override val cancel = "Cancel"
    override val keep = "Keep"
    override val delete = "Delete"
    override val create = "Create"
    override val rename = "Rename"
    override val restore = "Restore"
    override val name = "Name"
    override val current = "Current"

    override val allNotes = "All notes"
    override val homeEmpty = "Nothing here yet. Tap + to write your first note."
    override val filterAll = "All"
    override val todos = "To-dos"
    override val noTodosLeft = "No to-dos left."
    override val noNotesWithTag = "No notes with this tag."
    override val pinnedSection = "Pinned"
    override val notesSection = "Notes"
    override val newNote = "New note"
    override val searchYourNotes = "Search your notes"
    override val library = "Library"

    override val pinned = "Pinned"
    override val noteActions = "Note actions"
    override val pin = "Pin to the top"
    override val unpin = "Unpin"
    override val moveToFolder = "Move to folder"
    override val moveToTrash = "Move to trash"
    override fun todosDone(done: Int, total: Int) = "$done of $total to-dos done"

    override val noFolder = "No folder"
    override val newFolder = "New folder"
    override val newFolderEllipsis = "New folder…"
    override val renameFolder = "Rename folder"
    override val newFolderInside = "New folder inside"
    override val notes = "Notes"
    override val onThisPhone = "On this phone"
    override val close = "Close"
    override val recentlyDeleted = "Recently deleted"
    override val viewAsGallery = "View as gallery"
    override val viewAsList = "View as list"
    override val move = "Move"

    override fun editedStamp(day: Int, month: Int, year: Int, hour: Int, minute: Int) =
        "${MONTHS[month - 1]} $day, $year at " + stamp(Stamp.Time(hour, minute))
    override val folders = "Folders"
    override val foldersEmpty = "Folders you make show here."
    override val notInFolder = "Not in a folder"
    override val folderActions = "Folder actions"
    override val folder = "Folder"
    override val folderEmpty = "This folder is empty. Long-press a note to move it here."
    override val deleteFolderBody = "The notes and folders inside it move up a level. No note is deleted."
    override fun deleteNamed(name: String) = "Delete “$name”"
    override fun deleteNamedQuestion(name: String) = "Delete “$name”?"

    override val tags = "Tags"
    override val noNotesHere = "No notes here."

    override val trash = "Trash"
    override val emptyTrashAction = "Empty"
    override val trashEmpty = "The trash is empty."
    override val emptyTrashTitle = "Empty the trash?"
    override val emptyTrashBody = "Every note in the trash is deleted for good. This can’t be undone."
    override val deleteNoteBody = "The note is deleted for good. This can’t be undone."
    override fun edited(elapsed: Elapsed) = when (elapsed) {
        Elapsed.JustNow -> "Edited just now"
        Elapsed.Yesterday -> "Edited yesterday"
        else -> "Edited ${ago(elapsed)} ago"
    }

    override val search = "Search"
    override val clear = "Clear"
    override val searchHint = "Words in titles and text. Accents, case and Arabic diacritics don’t matter."
    override fun results(count: Int, query: String) =
        if (count == 1) "1 result for “$query”" else "$count results for “$query”"

    override val backToNotes = "Back to notes"
    override val moreActions = "More actions"
    override val titlePlaceholder = "Title"
    override val startWriting = "Start writing"
    override val picture = "Picture"
    override val copyAsMarkdown = "Copy as Markdown"
    override val copied = "Copied"
    override val share = "Share"

    override val importMarkdown = "Import Markdown"
    override val importMarkdownHint = "Paste Markdown from another app. A first “# heading” becomes the title."
    override val importAction = "Import"
    override val pasteHere = "Paste here"

    override fun ago(elapsed: Elapsed) = when (elapsed) {
        Elapsed.JustNow -> "Just now"
        is Elapsed.Minutes -> "${elapsed.count} min"
        is Elapsed.Hours -> "${elapsed.count} h"
        Elapsed.Yesterday -> "Yesterday"
        is Elapsed.Days -> "${elapsed.count} days"
        is Elapsed.Weeks -> "${elapsed.count} wk"
        is Elapsed.Months -> "${elapsed.count} mo"
        is Elapsed.Years -> "${elapsed.count} yr"
    }

    override fun noteCount(count: Int) = if (count == 1) "1 note" else "$count notes"
    override val noAdditionalText = "No additional text"

    override fun dateGroup(group: DateGroup) = when (group) {
        DateGroup.Today -> "Today"
        DateGroup.Yesterday -> "Yesterday"
        DateGroup.Previous7Days -> "Previous 7 days"
        DateGroup.Previous30Days -> "Previous 30 days"
        is DateGroup.Month -> MONTHS[group.month - 1]
        is DateGroup.Year -> group.year.toString()
    }

    override fun stamp(stamp: Stamp) = when (stamp) {
        is Stamp.Time -> {
            val hour = if (stamp.hour % 12 == 0) 12 else stamp.hour % 12
            "$hour:${stamp.minute.toString().padStart(2, '0')} ${if (stamp.hour < 12) "AM" else "PM"}"
        }
        Stamp.Yesterday -> "Yesterday"
        is Stamp.Weekday -> WEEKDAYS[stamp.day - 1]
        is Stamp.Date -> "${stamp.month}/${stamp.day}/${stamp.year % 100}"
    }

    override val done = "Done"
    override val format = "Format"
    override val styleTitle = "Title"
    override val styleHeading = "Heading"
    override val styleSubheading = "Subheading"
    override val styleBody = "Body"
    override val styleMonospaced = "Monospaced"
    override val bulletedList = "Bulleted list"
    override val numberedList = "Numbered list"
    override val checklist = "Checklist"
    override val quote = "Quote"
    override val bold = "Bold"
    override val italic = "Italic"
    override val underline = "Underline"
    override val strikethrough = "Strikethrough"
    override val indent = "Indent"
    override val outdent = "Outdent"

    private val MONTHS = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December",
    )
    private val WEEKDAYS = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

    // Editor (M3)
    override val undo = "Undo"
    override val redo = "Redo"
    override val findInNote = "Find in note"
    override val findPrevious = "Previous match"
    override val findNext = "Next match"
    override val closeFind = "Close find"
    override val noMatches = "No matches"
    override val duplicate = "Duplicate"
    override val noteInfo = "Note info"
    override val created = "Created"
    override val lastEdited = "Edited"
    override val words = "Words"
    override val characters = "Characters"
    override val blocks = "Blocks"
    override val noTags = "No tags"
    override val hideKeyboard = "Hide keyboard"
    override val insertImage = "Insert picture"
    override val highlight = "Highlight"
    override val callout = "Callout"
    override val toggleList = "Toggle list"
    override val divider = "Divider"
    override val expand = "Expand"
    override val collapse = "Collapse"
    override val expanded = "Expanded"
    override val collapsed = "Collapsed"
    override val openPicture = "Open picture"
    override val deletePicture = "Delete picture"
    override val pictureMissing = "This picture isn’t on this device yet"
    override val inTrash = "This note is in the trash"
    override val movedToTrash = "Moved to trash"
    override val paragraphStyles = "Paragraph styles"
    override val textStyles = "Text styles"
    override val listsAndIndents = "Lists and indents"
    override val insertBlocks = "Insert"
    override fun matchOf(current: Int, total: Int) = "$current of $total"
}

object ArabicStrings : SheafStrings {
    override val language = "ar"
    override val rightToLeft = true

    override val untitled = "بلا عنوان"
    override val back = "رجوع"
    override val cancel = "إلغاء"
    override val keep = "إبقاء"
    override val delete = "حذف"
    override val create = "إنشاء"
    override val rename = "إعادة تسمية"
    override val restore = "استعادة"
    override val name = "الاسم"
    override val current = "الحالي"

    override val allNotes = "كل الملاحظات"
    override val homeEmpty = "لا شيء هنا بعد. اضغط + لتكتب أول ملاحظة."
    override val filterAll = "الكل"
    override val todos = "المهام"
    override val noTodosLeft = "لا مهام متبقية."
    override val noNotesWithTag = "لا ملاحظات بهذا الوسم."
    override val pinnedSection = "المثبّتة"
    override val notesSection = "الملاحظات"
    override val newNote = "ملاحظة جديدة"
    override val searchYourNotes = "ابحث في ملاحظاتك"
    override val library = "المكتبة"

    override val pinned = "مثبّتة"
    override val noteActions = "إجراءات الملاحظة"
    override val pin = "تثبيت في الأعلى"
    override val unpin = "إلغاء التثبيت"
    override val moveToFolder = "نقل إلى مجلد"
    override val moveToTrash = "نقل إلى المحذوفات"
    override fun todosDone(done: Int, total: Int) = "أُنجز $done من $total"

    override val noFolder = "بلا مجلد"
    override val newFolder = "مجلد جديد"
    override val newFolderEllipsis = "مجلد جديد…"
    override val renameFolder = "إعادة تسمية المجلد"
    override val newFolderInside = "مجلد جديد بداخله"
    override val notes = "الملاحظات"
    override val onThisPhone = "على هذا الهاتف"
    override val close = "إغلاق"
    override val recentlyDeleted = "المحذوفة مؤخرًا"
    override val viewAsGallery = "عرض كمعرض"
    override val viewAsList = "عرض كقائمة"
    override val move = "نقل"

    override fun editedStamp(day: Int, month: Int, year: Int, hour: Int, minute: Int) =
        "$day ${MONTHS[month - 1]} $year، " + stamp(Stamp.Time(hour, minute))
    override val folders = "المجلدات"
    override val foldersEmpty = "تظهر هنا المجلدات التي تنشئها."
    override val notInFolder = "خارج المجلدات"
    override val folderActions = "إجراءات المجلد"
    override val folder = "مجلد"
    override val folderEmpty = "هذا المجلد فارغ. اضغط مطولًا على ملاحظة لنقلها إليه."
    override val deleteFolderBody = "تنتقل الملاحظات والمجلدات التي بداخله مستوى إلى الأعلى، ولا تُحذف أي ملاحظة."
    override fun deleteNamed(name: String) = "حذف «$name»"
    override fun deleteNamedQuestion(name: String) = "حذف «$name»؟"

    override val tags = "الوسوم"
    override val noNotesHere = "لا ملاحظات هنا."

    override val trash = "المحذوفات"
    override val emptyTrashAction = "إفراغ"
    override val trashEmpty = "لا شيء في المحذوفات."
    override val emptyTrashTitle = "إفراغ المحذوفات؟"
    override val emptyTrashBody = "تُحذف كل الملاحظات هنا نهائيًا، ولا يمكن التراجع عن ذلك."
    override val deleteNoteBody = "تُحذف الملاحظة نهائيًا، ولا يمكن التراجع عن ذلك."
    override fun edited(elapsed: Elapsed) = when (elapsed) {
        Elapsed.JustNow -> "عُدّلت الآن"
        Elapsed.Yesterday -> "عُدّلت أمس"
        else -> "عُدّلت ${ago(elapsed)}"
    }

    override val search = "بحث"
    override val clear = "مسح"
    override val searchHint = "كلمات من العناوين والنصوص. لا يهم التشكيل ولا الهمزات ولا حالة الأحرف."
    override fun results(count: Int, query: String) = when (arabicPlural(count.toLong())) {
        ArabicPlural.Zero -> "لا نتائج لـ«$query»"
        ArabicPlural.One -> "نتيجة واحدة لـ«$query»"
        ArabicPlural.Two -> "نتيجتان لـ«$query»"
        ArabicPlural.Few -> "$count نتائج لـ«$query»"
        ArabicPlural.Many, ArabicPlural.Other -> "$count نتيجة لـ«$query»"
    }

    override val backToNotes = "العودة إلى الملاحظات"
    override val moreActions = "إجراءات أخرى"
    override val titlePlaceholder = "العنوان"
    override val startWriting = "ابدأ الكتابة"
    override val picture = "صورة"
    override val copyAsMarkdown = "نسخ بصيغة Markdown"
    override val copied = "تم النسخ"
    override val share = "مشاركة"

    override val importMarkdown = "استيراد Markdown"
    override val importMarkdownHint = "الصق نص Markdown من تطبيق آخر. أول عنوان «#» يصبح عنوان الملاحظة."
    override val importAction = "استيراد"
    override val pasteHere = "الصق هنا"

    override fun ago(elapsed: Elapsed) = when (elapsed) {
        Elapsed.JustNow -> "الآن"
        is Elapsed.Minutes -> "قبل ${elapsed.count} د"
        is Elapsed.Hours -> "قبل ${elapsed.count} س"
        Elapsed.Yesterday -> "أمس"
        is Elapsed.Days -> "قبل " + counted(elapsed.count, "يوم", "يومين", "أيام", "يومًا")
        is Elapsed.Weeks -> "قبل " + counted(elapsed.count, "أسبوع", "أسبوعين", "أسابيع", "أسبوعًا")
        is Elapsed.Months -> "قبل " + counted(elapsed.count, "شهر", "شهرين", "أشهر", "شهرًا")
        is Elapsed.Years -> "قبل " + counted(elapsed.count, "سنة", "سنتين", "سنوات", "سنة")
    }

    override fun noteCount(count: Int) = when (arabicPlural(count.toLong())) {
        ArabicPlural.Zero -> "لا ملاحظات"
        ArabicPlural.One -> "ملاحظة واحدة"
        ArabicPlural.Two -> "ملاحظتان"
        ArabicPlural.Few -> "$count ملاحظات"
        ArabicPlural.Many, ArabicPlural.Other -> "$count ملاحظة"
    }
    override val noAdditionalText = "لا يوجد نص إضافي"

    override fun dateGroup(group: DateGroup) = when (group) {
        DateGroup.Today -> "اليوم"
        DateGroup.Yesterday -> "أمس"
        DateGroup.Previous7Days -> "الأيام السبعة الماضية"
        DateGroup.Previous30Days -> "الأيام الثلاثون الماضية"
        is DateGroup.Month -> MONTHS[group.month - 1]
        is DateGroup.Year -> group.year.toString()
    }

    override fun stamp(stamp: Stamp) = when (stamp) {
        is Stamp.Time -> {
            val hour = if (stamp.hour % 12 == 0) 12 else stamp.hour % 12
            "$hour:${stamp.minute.toString().padStart(2, '0')} ${if (stamp.hour < 12) "ص" else "م"}"
        }
        Stamp.Yesterday -> "أمس"
        is Stamp.Weekday -> WEEKDAYS[stamp.day - 1]
        is Stamp.Date -> "${stamp.day}/${stamp.month}/${stamp.year}"
    }

    override val done = "تم"
    override val format = "تنسيق"
    override val styleTitle = "عنوان"
    override val styleHeading = "عنوان رئيسي"
    override val styleSubheading = "عنوان فرعي"
    override val styleBody = "نص"
    override val styleMonospaced = "أحادي المسافة"
    override val bulletedList = "قائمة نقطية"
    override val numberedList = "قائمة مرقّمة"
    override val checklist = "قائمة مهام"
    override val quote = "اقتباس"
    override val bold = "عريض"
    override val italic = "مائل"
    override val underline = "تسطير"
    override val strikethrough = "يتوسطه خط"
    override val indent = "زيادة المسافة البادئة"
    override val outdent = "إنقاص المسافة البادئة"

    /** The month names used in Iraq and the Levant. */
    private val MONTHS = listOf(
        "كانون الثاني", "شباط", "آذار", "نيسان", "أيار", "حزيران",
        "تموز", "آب", "أيلول", "تشرين الأول", "تشرين الثاني", "كانون الأول",
    )
    private val WEEKDAYS = listOf("الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد")

    /** "يوم", "يومين", "3 أيام", "11 يومًا", "100 يوم": the noun form Arabic uses after each count. */
    private fun counted(n: Long, one: String, two: String, few: String, many: String): String = when (arabicPlural(n)) {
        ArabicPlural.Zero -> "0 $one"
        ArabicPlural.One -> one
        ArabicPlural.Two -> two
        ArabicPlural.Few -> "$n $few"
        ArabicPlural.Many -> "$n $many"
        ArabicPlural.Other -> "$n $one"
    }

    // Editor (M3)
    override val undo = "تراجع"
    override val redo = "إعادة"
    override val findInNote = "البحث في الملاحظة"
    override val findPrevious = "النتيجة السابقة"
    override val findNext = "النتيجة التالية"
    override val closeFind = "إغلاق البحث"
    override val noMatches = "لا نتائج"
    override val duplicate = "إنشاء نسخة"
    override val noteInfo = "معلومات الملاحظة"
    override val created = "تاريخ الإنشاء"
    override val lastEdited = "آخر تعديل"
    override val words = "الكلمات"
    override val characters = "الأحرف"
    override val blocks = "الكتل"
    override val noTags = "بلا وسوم"
    override val hideKeyboard = "إخفاء لوحة المفاتيح"
    override val insertImage = "إدراج صورة"
    override val highlight = "تظليل"
    override val callout = "ملاحظة بارزة"
    override val toggleList = "قائمة قابلة للطي"
    override val divider = "فاصل"
    override val expand = "توسيع"
    override val collapse = "طي"
    override val expanded = "موسّعة"
    override val collapsed = "مطويّة"
    override val openPicture = "فتح الصورة"
    override val deletePicture = "حذف الصورة"
    override val pictureMissing = "هذه الصورة ليست على هذا الجهاز بعد"
    override val inTrash = "هذه الملاحظة في المحذوفات"
    override val movedToTrash = "نُقلت إلى المحذوفات"
    override val paragraphStyles = "أنماط الفقرة"
    override val textStyles = "أنماط النص"
    override val listsAndIndents = "القوائم والمسافات البادئة"
    override val insertBlocks = "إدراج"
    override fun matchOf(current: Int, total: Int) = "$current من $total"
}

/** The CLDR plural categories of Arabic. */
enum class ArabicPlural { Zero, One, Two, Few, Many, Other }

/** CLDR's rule: 0 zero, 1 one, 2 two, n % 100 in 3..10 few, n % 100 in 11..99 many, everything else other. */
fun arabicPlural(n: Long): ArabicPlural = when {
    n == 0L -> ArabicPlural.Zero
    n == 1L -> ArabicPlural.One
    n == 2L -> ArabicPlural.Two
    n % 100 in 3..10 -> ArabicPlural.Few
    n % 100 in 11..99 -> ArabicPlural.Many
    else -> ArabicPlural.Other
}
