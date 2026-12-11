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

    /** "يوم", "يومين", "3 أيام", "11 يومًا", "100 يوم": the noun form Arabic uses after each count. */
    private fun counted(n: Long, one: String, two: String, few: String, many: String): String = when (arabicPlural(n)) {
        ArabicPlural.Zero -> "0 $one"
        ArabicPlural.One -> one
        ArabicPlural.Two -> two
        ArabicPlural.Few -> "$n $few"
        ArabicPlural.Many -> "$n $many"
        ArabicPlural.Other -> "$n $one"
    }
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
