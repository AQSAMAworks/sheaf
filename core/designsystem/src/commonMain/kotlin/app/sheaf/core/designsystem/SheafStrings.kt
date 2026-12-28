// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

/**
 * Every word the app shows, in one typed catalog per language. A missing translation is a compile error, and
 * plurals are code, so Arabic gets all six of its forms (zero, one, two, few, many, other) rather than the
 * English two. Screens read the catalog through `SheafTheme.strings`.
 *
 * Wording follows the calm ink style: short, plain, sentence case, no exclamation marks.
 */
interface SheafStrings :
    SyncStrings,
    SettingsStrings,
    CalendarStrings,
    ArrangeStrings,
    BackupStrings,
    MediaStrings,
    FrameStrings,
    LookStrings,
    TodoStrings, PictureStrings, InkStrings,
    EditorToolStrings,
    MapStrings,
    MakerStrings {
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
    val filterAll: String
    val todos: String
    val noTodosLeft: String

    /** Open to-dos with no words in them, on a card that has nothing else to show. */
    fun blankTodos(count: Int): String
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
    /** The notes in no folder, wherever they are spoken of: a place beside the folders, with this one name. */
    val noFolder: String
    val newFolder: String
    val newFolderEllipsis: String
    val renameFolder: String
    val newFolderInside: String
    val notes: String
    val close: String
    val move: String

    /** When a note was last edited, at the top of the note: "December 11, 2026 at 10:31 PM". Months are 1 to 12. */
    fun editedStamp(day: Int, month: Int, year: Int, hour: Int, minute: Int): String
    val folders: String
    val foldersEmpty: String

    /** In the place of the notes in no folder, once there are none. */
    val emptyUnfiled: String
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
    val copy: String
    val cut: String
    val paste: String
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

    // The number of a line in a numbered list
    fun lineNumber(number: Int): String
    val changeNumber: String
    fun countOn(number: Int): String
    val startAtOne: String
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
    val readingTime: String

    /** A short reading time: "3 min", or "Under 1 min" for 0. */
    fun minutesShort(minutes: Int): String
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
    // Library, shell and settings (M3)
    val appName: String
    val openMenu: String
    val newChecklist: String
    val closeSearch: String
    val scopeChecklists: String
    fun scopeIn(name: String): String
    val viewOptions: String
    val sortBy: String
    val sortEdited: String
    val sortCreated: String
    val sortTitle: String
    val groupByDate: String
    val showPreviews: String
    val layoutList: String
    val layoutGallery: String
    fun selectedCount(count: Int): String
    val clearSelection: String
    val selectAll: String
    val duplicateNotes: String
    val selected: String
    val notSelected: String
    fun movedToTrash(count: Int): String
    fun movedToFolder(name: String): String
    val undoAction: String
    fun restoredCount(count: Int): String
    /** A trashed note's countdown; [days] is 0 on its last day. */
    fun deletesIn(days: Int): String
    val keptUntilDeleted: String
    /** The line above the trash; [days] is 0 when notes stay until the trash is emptied. */
    fun trashRetention(days: Int): String
    val emptyTrash: String
    val deleteForever: String
    fun deleteForeverQuestion(count: Int): String
    val emptyAllTitle: String
    val emptyAllBody: String
    val emptyPinned: String
    val noResultsHint: String
    /** Ticked to-dos of all to-dos, shown beside a small checkbox: "1/4". */
    fun todoProgress(done: Int, total: Int): String
    val settings: String
    val appearance: String
    val theme: String
    val themeSystem: String
    val themeLight: String
    val themeDark: String
    val dynamicColor: String
    val dynamicColorHint: String
    val accentColor: String
    val accentColorHint: String
    /** Names of the accent seeds, in the order of `AccentSeed`: verdigris, ink, plum, clay, saffron, slate. */
    val accentNames: List<String>
    val pureBlack: String
    val pureBlackHint: String
    val appIcon: String
    /** Names of the app's icons, in the order of `AppIcon`. */
    val appIconNames: List<String>
    /** The idea behind each icon in a few words, in the same order. */
    val appIconIdeas: List<String>
    /** Names of the opening animation styles, in the order of `AppIconAnimation`. */
    val appIconAnimationNames: List<String>
    val appIconAll: String
    val appIconClassic: String
    val appIconSignature: String
    val appIconStudio: String
    val appIconReplay: String
    val appIconLaunchPreview: String
    val appIconShapeSquircle: String
    val appIconShapeCircle: String
    val appIconShapeRounded: String
    val appIconShapeMono: String
    val appIconLaunchAnimation: String
    val appIconLaunchAnimationHint: String
    fun appIconCraftedWith(skill: String): String
    val textSize: String
    /** Names of the text sizes, smallest first: small, default, large, extra large. */
    val textSizeNames: List<String>
    val textSample: String
    val paper: String
    val paperPlain: String
    val paperLines: String
    val paperGrid: String
    val languageSetting: String
    val languageSystem: String
    val newNotesStartWith: String
    val startWithTitle: String
    val startWithHeading: String
    val startWithBody: String
    val defaultView: String
    val checkedToBottom: String
    val deletedNotes: String
    val keepDeletedFor: String
    fun keepDays(days: Int): String
    val keepForever: String
    val confirmDelete: String
    val confirmDeleteHint: String
    val dataSection: String
    val importMarkdownEllipsis: String
    val exportAllEllipsis: String
    fun exportedCount(count: Int): String
    val exportFailed: String
    fun importedCount(count: Int): String
    val about: String
    fun version(name: String): String
    val aboutTagline: String
    val licence: String
    val menuFile: String
    val menuView: String
    val quit: String
    val folderOptions: String

    // Round 2: editor and data
    /** Under a note's title, in full words: "Edited 5 minutes ago". The library keeps the shorter [edited]. */
    fun editedAgo(elapsed: Elapsed): String
    /** Where an editor stood when its note was deleted meanwhile (emptied from the trash, say). */
    val noteGone: String
    // Round 2: library and shell
    /** The plain note in that menu, beside [checklist]. */
    val noteKind: String
    /** The small and large letter at the ends of the text size slider. */
    val textSizeGlyph: String
    val showAll: String
    val showFewer: String
    // Round 3: editor and data
    /** A picked or shared file was over the size the app takes in. */
    val fileTooLarge: String
    // Round 3: library and shell
    /** The search bar's short placeholder, short enough for a 320dp phone at a large font size. */
    val searchNotes: String
    /** The search bar's placeholder in the trash, where it looks only through deleted notes. */
    val searchDeleted: String
    /** After the tags that fit under a note, how many more it has: "+2". */
    fun moreTags(count: Int): String
    /** [moreTags] read aloud: "2 more tags". */
    fun moreTagsDescription(count: Int): String
    /** A search that stopped at its limit, so there may be more: "50+ results for “plan”". */
    fun resultsAtLeast(count: Int, query: String): String
    /** A trashed note's own Restore button, read aloud with its title. */
    fun restoreNamed(title: String): String
    /** A trashed note's own Delete forever button, read aloud with its title. */
    fun deleteForeverNamed(title: String): String
    // Round 4: editor and data
    /** The desktop app started a second time, while the first still has the notes open. */
    val alreadyOpenTitle: String
    val alreadyOpenBody: String
    // Round 4: library and shell
    /** All notes' short name on the navigation rail. */
    val railNotes: String
    /** The rail's way to the drawer that holds the folders and the tags. */
    val railFoldersAndTags: String
    // Round 5: editor and platform
    /** Read aloud for the loading indicator shown while the notes open. */
    val openingNotes: String
    // Round 5: library and shell
    /** The new-note menu's way to the built-in templates. */
    val fromTemplate: String
    /** The heading of the sheet that lists the templates. */
    val templatesTitle: String
    /** The built-in templates: each one's name and line in the sheet, its note's title and section headings. */
    val templateChecklist: TemplateWords
    val templateMeeting: TemplateWords
    val templateShopping: TemplateWords
    val templateJournal: TemplateWords
    val templateRecipe: TemplateWords
    /** A template note's title with today's date: "Meeting notes, December 20". Months are 1 to 12. */
    fun datedTitle(title: String, day: Int, month: Int, year: Int): String
    /** Beside the list when no note is open: ways to start, and the notes edited last. */
    val quickStartTitle: String
    val quickStartHint: String
    val recentlyEdited: String
    /** Beside the trash when no deleted note is open. */
    val trashNothingOpen: String
    val trashNothingOpenHint: String
    /** What tapping the Pinned heading does, read aloud. */
    val showPinned: String
    val hidePinned: String
    /** The new-note split button's menu of the other ways to start a note. */
    val moreWaysToStart: String
    // Wave 5: drawing and export
    /** A drawing in a note. */
    val drawing: String
    /** A drawing read aloud, with how many strokes it holds. */
    fun drawingDescription(strokes: Int): String
    /** The toolbar's and the format panel's way to add a drawing. */
    val insertDrawing: String
    /** What a tap on a drawing does, read aloud. */
    val editDrawing: String
    /** The surface drawn on, read aloud. */
    val drawingCanvas: String
    val pen: String
    val marker: String
    /** The tool that erases whole strokes. */
    val eraser: String
    /** Ink colours: black on white paper (white on dark), the paper's own colour, then the colours. */
    val colorInk: String
    val colorPaper: String
    val colorRed: String
    val colorOrange: String
    val colorYellow: String
    val colorGreen: String
    val colorBlue: String
    val colorPurple: String
    /** Stroke widths. */
    val strokeFine: String
    val strokeMedium: String
    val strokeBold: String
    val clearDrawing: String
    val clearDrawingQuestion: String
    /** Closes the drawing canvas; every stroke is already saved. */
    val doneDrawing: String
    /** The note menu's way to a PDF or a picture of the note. */
    val exportNote: String
    val exportPdf: String
    val exportImage: String
    /** One line under each export format, saying what it makes. */
    val exportPdfDetail: String
    val exportImageDetail: String
    val exportShare: String
    val exportSaveTo: String
    val exportPreparing: String
    /** The words of the note as Markdown, beside [exportPdf] and [exportImage] when sharing. */
    val shareText: String
    val shareTextDetail: String
    val exportSaved: String
    val exportNoteFailed: String
    /** At the foot of each printed page. */
    fun pageNumber(page: Int, total: Int): String
    /** At the foot of a picture of a note too long for one picture. */
    val imageContinues: String
    /** A block's handle, read aloud, and what it does. */
    val dragToMove: String
    val moveUp: String
    val moveDown: String
    val dropToAdd: String
    val blockMenu: String
    val noBlocksMatch: String
    val openLink: String
    val copyLink: String
    val linkCopied: String
    // Wave 5: library
    /** The screen and menu item for ordering, nesting, colouring and deleting folders. */
    val manageFolders: String
    val manageFoldersHint: String
    /** A folder's colour and icon, and the sheet that picks them. */
    val folderLook: String
    val folderColor: String
    val folderIcon: String
    /** No colour or icon: the plain folder. */
    val plainFolder: String
    /** A folder colour's name, read aloud on its swatch; keys are FolderColor's. */
    fun folderColorName(key: String): String
    /** A folder icon's name, read aloud on its button. */
    fun folderIconName(key: String): String
    val moveInto: String
    /** The heading of the sheet that picks where a folder goes. */
    fun moveFolderInto(name: String): String
    /** The top of the folder tree, as a place to move a folder to. */
    val topLevel: String
    /** A folder's drag handle, read aloud. */
    val reorderFolder: String
    // The phone's dock, the drawer's tiles and week, and the block handle
    /** What a hold on an item of the dock does, read aloud: opens its card. */
    val peek: String
    /** Over the open to-dos, in the dock's card. */
    val nextUp: String
    /** Over the ways to start a note, in the dock's card. */
    val startWith: String
    /** Goes back to the top of the list, from its name in the top bar. */
    val scrollToTop: String
    /** The last seven days in the drawer, a day at a time. */
    val yourWeek: String
    val nothingThatDay: String
    /** One letter or so for a weekday, 1 (Monday) to 7, over its bar in the week. */
    fun weekdayLetter(day: Int): String
    /** The to-dos tile: "7 left". */
    fun leftToDo(count: Int): String
    val allDone: String
    /** A to-do ticked from the dock without opening its note, with Undo. */
    fun ticked(text: String): String
    val nothingPinned: String
    /** "5 more" under the day's first notes. */
    fun moreNotes(count: Int): String
    /** A block's handle in the editor: tap for its menu, drag to move it. */
    val blockActions: String
    /** The toolbar button that moves the line it is on: held, it follows the finger up and down. */
    val slideToMove: String
    val duplicateLine: String
    val deleteLine: String
    val haptics: String
    val hapticsHint: String
    /** Notes dropped on Pinned: "Note pinned", "3 notes pinned". */
    fun pinnedCount(count: Int): String
    /** The smart view of notes with a picture or a drawing, and what it says while empty. */
    val picturesView: String
    val emptyPictures: String
    /** Over a few notes to pick up again, in the dock's card. */
    val jumpBackIn: String
    /** A month's name, 1 to 12. */
    fun month(month: Int): String

    /** A weekday's name, 1 (Monday) to 7. */
    fun weekday(day: Int): String

    /** Today's date over All notes: "Monday, December 21". Weekdays 1 (Monday) to 7, months 1 to 12. */
    fun todayHeader(weekday: Int, day: Int, month: Int): String
    val recentSearches: String
    val clearRecentSearches: String
    fun removeRecentSearch(query: String): String
    /** Tags, folders and notes that match what is typed, while searching. */
    val suggestions: String
    /** Search filters, as chips. */
    val hasTodos: String
    val hasPictures: String
    val inFolderFilter: String
    val anyDateFilter: String
    val last7Days: String
    val last30Days: String
    val thisYear: String
    val beforeThisYear: String
    /** Over the list while files or text from another app are dragged over it. */
    val dropToAddNotes: String
    /** Under To-dos: "7 left in 3 notes". */
    fun todosLeft(todos: Int, notes: Int): String
    /** Shows the rest of a long checklist, or says how many more a card has: "3 more". */
    fun moreTodos(count: Int): String
    /** Unfolds or folds the folders inside a folder in the drawer. */
    fun showInside(folder: String): String
    fun hideInside(folder: String): String
    // Round 6: library
    /** After a folder is dragged to a new place, with Undo. */
    fun folderMoved(name: String): String
    /** When the store refuses a folder's move or its colour and icon. */
    val folderMoveFailed: String
    val folderLookFailed: String
    // Links between notes and sums
    /** In the "/" menu, and over the notes to choose from after "[[". */
    val linkToNote: String
    val noNotesToLink: String
    /** In the menu after "[[", when no note has that title: makes the note and links to it. */
    fun createNoteTitled(title: String): String
    /** Opens the note a link leads to. */
    val openNote: String
    /** Under the title of a linked note that is in the trash. */
    val linkedNoteTrashed: String
    val linkedNoteGone: String
    /** Over the notes that link to this one, at its end. */
    val linkedFrom: String
    /** Reads out the result offered after a sum's "=". */
    fun insertResult(result: String): String
    val workOutSums: String
    val workOutSumsHint: String
    // Tables
    /** A table in a note, and the way to add one. */
    val table: String
    val insertTable: String
    /** A table read aloud, before its cells. */
    fun tableDescription(rows: Int, columns: Int): String
    /** A cell read aloud: its [column] (the header's words, or [tableColumn]), its row counted from the header, its words. */
    fun tableCell(column: String, row: Int, text: String): String
    /** A cell of the header row read aloud. */
    fun tableHeader(text: String): String
    /** A column whose header is blank, by its number. */
    fun tableColumn(number: Int): String
    /** What a tap on a cell does, read aloud. */
    val editCell: String
    /** The menus on the focused cell's row and column. */
    val tableRow: String
    val tableColumn: String
    val insertRowAbove: String
    val insertRowBelow: String
    val moveRowUp: String
    val moveRowDown: String
    val deleteRow: String
    val insertColumnBefore: String
    val insertColumnAfter: String
    val moveColumnBack: String
    val moveColumnForward: String
    val deleteColumn: String
    /** The buttons at a table's end that add a row or a column there. */
    val addRow: String
    val addColumn: String
    val deleteTable: String
}

/**
 * The words of one built-in template: its [name] and one-line [description] in the template sheet, the [title] its
 * note starts with, and the headings of the note's [sections], in order.
 */
data class TemplateWords(val name: String, val description: String, val title: String, val sections: List<String>)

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
    /** [thisYear] lets a language leave the year out. */
    data class Date(val day: Int, val month: Int, val year: Int, val thisYear: Boolean = false) : Stamp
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
        /**
         * From [then] to [now], both in milliseconds. A time in the future counts as just now. [calendarDays] is how
         * many midnights lie between them where the reader is: past a day it decides, so "yesterday" is the day before
         * today, as in the lists, and not anything under 48 hours.
         */
        fun between(then: Long, now: Long, calendarDays: Int? = null): Elapsed {
            val minutes = (now - then).coerceAtLeast(0) / 60_000
            val hours = minutes / 60
            val days = calendarDays?.toLong() ?: (hours / 24)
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

object EnglishStrings :
    SheafStrings,
    SyncStrings by EnglishSyncStrings,
    SettingsStrings by EnglishSettingsStrings,
    CalendarStrings by EnglishCalendarStrings,
    ArrangeStrings by EnglishArrangeStrings,
    BackupStrings by EnglishBackupStrings,
    MediaStrings by EnglishMediaStrings,
    FrameStrings by EnglishFrameStrings,
    LookStrings by EnglishLookStrings,
    TodoStrings by EnglishTodoStrings, PictureStrings by EnglishPictureStrings, InkStrings by EnglishInkStrings,
    EditorToolStrings by EnglishEditorToolStrings,
    MapStrings by EnglishMapStrings,
    MakerStrings by EnglishMakerStrings {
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
    override val filterAll = "All"
    override val todos = "To-dos"
    override val noTodosLeft = "No to-dos left."
    override fun blankTodos(count: Int) = if (count == 1) "1 blank to-do" else "$count blank to-dos"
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
    override val close = "Close"
    override val move = "Move"

    override fun editedStamp(day: Int, month: Int, year: Int, hour: Int, minute: Int) =
        "${MONTHS[month - 1]} $day, $year at " + stamp(Stamp.Time(hour, minute))
    override val folders = "Folders"
    override val foldersEmpty = "Folders you make show here."
    override val emptyUnfiled = "Notes you don’t put in a folder show here."
    override val folder = "Folder"
    override val folderEmpty = "This folder is empty. Long-press a note to move it here."
    override val deleteFolderBody = "The notes and folders inside it move up a level. No note is deleted."
    override fun deleteNamed(name: String) = "Delete “$name”"
    override fun deleteNamedQuestion(name: String) = "Delete “$name”?"

    override val tags = "Tags"
    override val noNotesHere = "No notes here."

    override val trash = "Trash"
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
    override fun results(count: Int, query: String) = when (count) {
        0 -> "No results for “$query”"
        1 -> "1 result for “$query”"
        else -> "$count results for “$query”"
    }

    override val backToNotes = "Back to notes"
    override val moreActions = "More actions"
    override val titlePlaceholder = "Title"
    override val startWriting = "Start writing"
    override val picture = "Picture"
    override val copyAsMarkdown = "Copy as Markdown"
    override val copied = "Copied"
    override val copy = "Copy"
    override val cut = "Cut"
    override val paste = "Paste"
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
        is Stamp.Date -> "${MONTHS[stamp.month - 1].take(3)} ${stamp.day}" + if (stamp.thisYear) "" else ", ${stamp.year}"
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
    override fun lineNumber(number: Int) = "Number $number"
    override val changeNumber = "Change the number"
    override fun countOn(number: Int) = "Go on from the list above ($number)"
    override val startAtOne = "Start at 1"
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
    override val readingTime = "Reading time"
    override fun minutesShort(minutes: Int) = if (minutes == 0) "< 1 min" else "$minutes min"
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
    // Library, shell and settings (M3)
    override val appName = "Sheaf"
    override val openMenu = "Open menu"
    override val newChecklist = "New checklist"
    override val closeSearch = "Close search"
    override val scopeChecklists = "Checklists"
    override fun scopeIn(name: String) = "In “$name”"
    override val viewOptions = "View options"
    override val sortBy = "Sort by"
    override val sortEdited = "Date edited"
    override val sortCreated = "Date created"
    override val sortTitle = "Title"
    override val groupByDate = "Group by date"
    override val showPreviews = "Show previews"
    override val layoutList = "List"
    override val layoutGallery = "Gallery"
    override fun selectedCount(count: Int) = "$count selected"
    override val clearSelection = "Clear selection"
    override val selectAll = "Select all"
    override val duplicateNotes = "Duplicate"
    override val selected = "Selected"
    override val notSelected = "Not selected"
    override fun movedToTrash(count: Int) = if (count == 1) "Note moved to trash" else "$count notes moved to trash"
    override fun movedToFolder(name: String) = "Moved to “$name”"
    override val undoAction = "Undo"
    override fun restoredCount(count: Int) = if (count == 1) "Note restored" else "$count notes restored"
    override fun deletesIn(days: Int) = when (days) {
        0 -> "Deleted for good today"
        1 -> "Deleted for good tomorrow"
        else -> "Deleted for good in $days days"
    }
    override val keptUntilDeleted = "Kept until you delete it"
    override fun trashRetention(days: Int) =
        if (days == 0) "Notes stay here until you delete them." else "Notes here are deleted for good after ${keepDays(days)}."
    override val emptyTrash = "Empty trash"
    override val deleteForever = "Delete forever"
    override fun deleteForeverQuestion(count: Int) = if (count == 1) "Delete 1 note forever?" else "Delete $count notes forever?"
    override val emptyAllTitle = "No notes yet"
    override val emptyAllBody = "Notes you write show up here."
    override val emptyPinned = "Pin the notes you come back to and they stay at the top."
    override val noResultsHint = "Try fewer words, or a different spelling."
    override fun todoProgress(done: Int, total: Int) = "$done/$total"
    override val settings = "Settings"
    override val appearance = "Appearance"
    override val theme = "Theme"
    override val themeSystem = "System"
    override val themeLight = "Light"
    override val themeDark = "Dark"
    override val dynamicColor = "Dynamic colour"
    override val dynamicColorHint = "Colours from your wallpaper"
    override val accentColor = "Accent colour"
    override val accentColorHint = "Used when dynamic colour is off"
    override val accentNames = listOf("Verdigris", "Ink", "Plum", "Clay", "Saffron", "Slate")
    override val pureBlack = "Pure black"
    override val pureBlackHint = "A black background in the dark theme"
    override val appIcon = "App icon"
    override val appIconNames = listOf(
        // Classic (10)
        "Sheaf", "Harvest", "Nun", "Moons", "Bird", "Khatam", "Dunes", "Caret", "Pixel", "Waraqa",
        // Pure Creativity — Signature (10)
        "Pulse", "Wax Seal", "Inkwell", "Lantern", "Prism", "Keycap", "Firefly", "Compass", "Fold", "Amulet",
        // Skill Studio (20)
        "Monogram", "Nib", "Bind", "Quill",
        "Ledger", "Spark", "Stack", "Bookmark",
        "Monolith", "Aperture", "Hourglass", "Echo",
        "Journal", "Glass", "Typewriter", "Brass",
        "Owl", "Sprout", "Rocket", "Ghost",
    )
    override val appIconIdeas = listOf(
        // Classic (10)
        "Pages gathered and tied, like wheat",
        "Every grain is a folded sheet",
        "The letter as an inkwell, with its first drop",
        "For what you write late at night",
        "One sheet, folded until it flies",
        "Two square sheets make an eight-pointed star",
        "Cut paper, the nearest dune ruled like a page",
        "Three lines, and room for the next word",
        "Saved right here, on your device",
        "A little page with a bookmark for a tongue",
        // Pure Creativity — Signature (10)
        "A luminous emerald nib pulsing to pull your thumb right in",
        "Hot crimson wax stamped in gold on warm lined parchment",
        "Cut crystal brimming with molten golden ink and a poised nib",
        "An amber paper lantern glowing softly through midnight",
        "Liquid glass splitting one clear thought into a full spectrum",
        "A sculpted mechanical keycap with mint glow, begging to be pressed",
        "A living spark of inspiration caught in a quiet glass jar",
        "Brushed brass and a ruby needle pointed toward your next idea",
        "A crisp note curling at the corner to reveal a hidden gleam",
        "Volcanic obsidian mended with molten gold Kintsugi veins",
        // Skill Studio (20)
        "Interlocking paper ribbons folded into a sculpted S",
        "Pure negative-space fountain nib holding a drop of gold",
        "Twin geometric page loops woven into an endless knot",
        "A golden-spiral feather slicing beside a single vermilion drop",
        "Duotone hardcover notebook cinched with an amber band",
        "A crisp four-point thought star locked inside focus brackets",
        "Three stepped note cards topped with a fresh coral check",
        "A bold navy ribbon cut clean with a hollow golden star",
        "Architectural white monolith with carved lines and emerald fold",
        "Six symmetric shutter blades framing a calm emerald core",
        "Solid-mass platinum hourglass with one golden grain mid-fall",
        "Symmetric acoustic waves radiating from a cyan writing pillar",
        "Stitched saddle leather cradling cream parchment and silk",
        "Frosted liquid glass with specular rim and floating pen",
        "Emerald-enamel typewriter carriage feeding a fresh sheet",
        "Machined brushed-gold plaque with an engraved obsidian sheaf",
        "A wide-eyed night owl keeping watch over your midnight notes",
        "A fresh idea sprouting right out of a folded paper boat",
        "A chunky paper rocket blasting upward on a golden plume",
        "A cheerful ruled-paper ghost floating with starry eyes",
    )
    override val appIconAnimationNames = listOf(
        "Fan bloom",
        "Ink ripple",
        "Wax stamp",
        "Origami unfold",
        "Lantern glow",
        "Prism sweep",
        "Compass spin",
        "Mascot bounce",
        "Key punch",
        "Card fan",
    )
    override val appIconAll = "All"
    override val appIconClassic = "Classic"
    override val appIconSignature = "Pure creativity"
    override val appIconStudio = "Skill studio"
    override val appIconReplay = "Replay motion"
    override val appIconLaunchPreview = "Preview launch"
    override val appIconShapeSquircle = "Squircle"
    override val appIconShapeCircle = "Circle"
    override val appIconShapeRounded = "Square"
    override val appIconShapeMono = "Themed"
    override val appIconLaunchAnimation = "Opening animation"
    override val appIconLaunchAnimationHint = "Play your chosen icon’s animation when Sheaf opens"
    override fun appIconCraftedWith(skill: String) = "Skill: $skill"
    override val textSize = "Text size"
    override val textSizeNames = listOf("Small", "Default", "Large", "Extra large")
    override val textSample = "Your notes live on this device, and they are yours."
    override val paper = "Paper"
    override val paperPlain = "Plain"
    override val paperLines = "Lines"
    override val paperGrid = "Grid"
    override val languageSetting = "Language"
    override val languageSystem = "System"
    override val newNotesStartWith = "New notes start with"
    override val startWithTitle = "Title"
    override val startWithHeading = "Heading"
    override val startWithBody = "Body"
    override val defaultView = "Default view"
    override val checkedToBottom = "Move ticked to-dos to the bottom"
    override val deletedNotes = "Deleted notes"
    override val keepDeletedFor = "Keep deleted notes for"
    override fun keepDays(days: Int) = if (days == 1) "1 day" else "$days days"
    override val keepForever = "Forever"
    override val confirmDelete = "Ask before deleting"
    override val confirmDeleteHint = "Before a note is deleted for good"
    override val dataSection = "Data"
    override val importMarkdownEllipsis = "Import Markdown…"
    override val exportAllEllipsis = "Export all as Markdown…"
    override fun exportedCount(count: Int) = if (count == 1) "Exported 1 note" else "Exported $count notes"
    override val exportFailed = "Couldn’t export the notes"
    override fun importedCount(count: Int) = if (count == 1) "Imported 1 note" else "Imported $count notes"
    override val about = "About"
    override fun version(name: String) = "Version $name"
    override val aboutTagline = "Local-first notes: yours, and on your device."
    override val licence = "Free software under the GNU GPL, version 3 or later"
    override val menuFile = "File"
    override val menuView = "View"
    override val quit = "Quit"
    override val folderOptions = "Folder options"

    // Round 2: editor and data
    override fun editedAgo(elapsed: Elapsed): String {
        fun counted(n: Long, unit: String) = if (n == 1L) "1 $unit" else "$n ${unit}s"
        return when (elapsed) {
            Elapsed.JustNow -> "Edited just now"
            Elapsed.Yesterday -> "Edited yesterday"
            is Elapsed.Minutes -> "Edited ${counted(elapsed.count, "minute")} ago"
            is Elapsed.Hours -> "Edited ${counted(elapsed.count, "hour")} ago"
            is Elapsed.Days -> "Edited ${counted(elapsed.count, "day")} ago"
            is Elapsed.Weeks -> "Edited ${counted(elapsed.count, "week")} ago"
            is Elapsed.Months -> "Edited ${counted(elapsed.count, "month")} ago"
            is Elapsed.Years -> "Edited ${counted(elapsed.count, "year")} ago"
        }
    }
    override val noteGone = "This note is no longer here."
    // Round 2: library and shell
    override val noteKind = "Note"
    override val textSizeGlyph = "A"
    override val showAll = "Show all"
    override val showFewer = "Show fewer"
    // Round 3: editor and data
    override val fileTooLarge = "That file is too large to add"
    // Round 3: library and shell
    override val searchNotes = "Search notes"
    override val searchDeleted = "Search deleted notes"
    override fun moreTags(count: Int) = "+$count"
    override fun moreTagsDescription(count: Int) = if (count == 1) "1 more tag" else "$count more tags"
    override fun resultsAtLeast(count: Int, query: String) = "$count+ results for “$query”"
    override fun restoreNamed(title: String) = "Restore “$title”"
    override fun deleteForeverNamed(title: String) = "Delete “$title” forever"
    // Round 4: editor and data
    override val alreadyOpenTitle = "Sheaf is already open"
    override val alreadyOpenBody = "Sheaf is already running in another window. Switch to that window to keep writing: only one can hold your notes at a time."
    // Round 4: library and shell
    override val railNotes = "Notes"
    override val railFoldersAndTags = "Folders & tags"
    // Round 5: editor and platform
    override val openingNotes = "Opening your notes"
    // Round 5: library and shell
    override val fromTemplate = "From a template"
    override val templatesTitle = "Start from a template"
    override val templateChecklist = TemplateWords("Checklist", "What must happen today, then what can wait", "To do", listOf("Must do", "If there’s time"))
    override val templateMeeting =
        TemplateWords("Meeting notes", "Who came, what was said, what happens next", "Meeting notes", listOf("Attendees", "Agenda", "Decisions", "Action items"))
    override val templateShopping =
        TemplateWords("Shopping list", "Grouped by aisle, ticked off as you go", "Shopping list", listOf("Fruit and vegetables", "Pantry", "Household"))
    override val templateJournal = TemplateWords("Journal entry", "A few lines about today", "Journal", listOf("Grateful for", "What happened", "For tomorrow"))
    override val templateRecipe = TemplateWords("Recipe", "Ingredients to tick off, then the steps", "Recipe", listOf("Ingredients", "Steps", "Notes"))
    override fun datedTitle(title: String, day: Int, month: Int, year: Int) = "$title, ${MONTHS[month - 1]} $day"
    override val quickStartTitle = "Start something new"
    override val quickStartHint = "Or pick a note from the list."
    override val recentlyEdited = "Recently edited"
    override val trashNothingOpen = "Nothing open"
    override val trashNothingOpenHint = "Open a deleted note to read it before you restore it or delete it for good."
    override val showPinned = "Show pinned notes"
    override val hidePinned = "Hide pinned notes"
    override val moreWaysToStart = "More ways to start"
    // Wave 5: drawing and export
    override val drawing = "Drawing"
    override fun drawingDescription(strokes: Int) = when (strokes) {
        0 -> "Empty drawing"
        1 -> "Drawing, 1 stroke"
        else -> "Drawing, $strokes strokes"
    }
    override val insertDrawing = "Add a drawing"
    override val editDrawing = "Edit drawing"
    override val drawingCanvas = "Drawing canvas"
    override val pen = "Pen"
    override val marker = "Marker"
    override val eraser = "Eraser"
    override val colorInk = "Ink"
    override val colorPaper = "Paper"
    override val colorRed = "Red"
    override val colorOrange = "Orange"
    override val colorYellow = "Yellow"
    override val colorGreen = "Green"
    override val colorBlue = "Blue"
    override val colorPurple = "Purple"
    override val strokeFine = "Fine"
    override val strokeMedium = "Medium"
    override val strokeBold = "Bold"
    override val clearDrawing = "Clear drawing"
    override val clearDrawingQuestion = "Clear the whole drawing? You can undo this."
    override val doneDrawing = "Done"
    override val exportNote = "Export"
    override val exportPdf = "PDF"
    override val exportImage = "Image"
    override val exportPdfDetail = "Pages to print or send"
    override val exportImageDetail = "One picture of the whole note, for a chat or a post"
    override val exportShare = "Share"
    override val exportSaveTo = "Save to…"
    override val exportPreparing = "Preparing…"
    override val shareText = "Text"
    override val shareTextDetail = "The words as Markdown, for a message or another app"
    override val exportSaved = "Saved"
    override val exportNoteFailed = "Couldn’t export this note"
    override fun pageNumber(page: Int, total: Int) = "Page $page of $total"
    override val imageContinues = "The note continues: export it as a PDF to see all of it"
    override val dragToMove = "Drag to move"
    override val moveUp = "Move up"
    override val moveDown = "Move down"
    override val dropToAdd = "Drop to add to the note"
    override val blockMenu = "Turn into"
    override val noBlocksMatch = "No block by that name"
    override val openLink = "Open link"
    override val copyLink = "Copy link"
    override val linkCopied = "Link copied"
    // Wave 5: library
    override val manageFolders = "Manage folders"
    override val manageFoldersHint = "Drag a folder to reorder it, or onto another folder to put it inside."
    override val folderLook = "Colour and icon"
    override val folderColor = "Colour"
    override val folderIcon = "Icon"
    override val plainFolder = "Plain"
    override fun folderColorName(key: String) = when (key) {
        "rose" -> "Rose"
        "tangerine" -> "Tangerine"
        "amber" -> "Amber"
        "lime" -> "Lime"
        "green" -> "Green"
        "teal" -> "Teal"
        "sky" -> "Sky"
        "indigo" -> "Indigo"
        "violet" -> "Violet"
        "berry" -> "Berry"
        else -> plainFolder
    }
    override fun folderIconName(key: String) = when (key) {
        "work" -> "Work"
        "home" -> "Home"
        "school" -> "School"
        "travel" -> "Travel"
        "restaurant" -> "Food"
        "shopping" -> "Shopping"
        "favorite" -> "Favourites"
        "star" -> "Star"
        "lightbulb" -> "Ideas"
        "book" -> "Reading"
        "music" -> "Music"
        "fitness" -> "Fitness"
        "savings" -> "Money"
        "code" -> "Code"
        "palette" -> "Art"
        "pets" -> "Pets"
        else -> folder
    }
    override val moveInto = "Move into…"
    override fun moveFolderInto(name: String) = "Move “$name” into"
    override val topLevel = "Top level"
    override val reorderFolder = "Drag to reorder"
    override val peek = "Show more"
    override val nextUp = "Next up"
    override val startWith = "Start with"
    override val scrollToTop = "Scroll to top"
    override val yourWeek = "Your week"
    override val nothingThatDay = "Nothing written that day"
    override fun weekdayLetter(day: Int) = listOf("M", "T", "W", "T", "F", "S", "S")[day - 1]
    override fun leftToDo(count: Int) = "$count left"
    override val allDone = "All done"
    override fun ticked(text: String) = "Done: $text"
    override val nothingPinned = "Nothing pinned"
    override fun moreNotes(count: Int) = "$count more"
    override val blockActions = "Line options"
    override val slideToMove = "Move line: hold and slide"
    override val duplicateLine = "Duplicate line"
    override val deleteLine = "Delete line"
    override val haptics = "Vibrations"
    override val hapticsHint = "A small tick as you slide, hold and swipe"
    override fun pinnedCount(count: Int) = if (count == 1) "Note pinned" else "$count notes pinned"
    override val picturesView = "Media"
    override val emptyPictures = "Notes with a picture, a drawing, a recording or a place show up here."
    override val jumpBackIn = "Jump back in"
    override fun month(month: Int) = MONTHS[month - 1]

    override fun weekday(day: Int) = WEEKDAYS[day - 1]

    override fun todayHeader(weekday: Int, day: Int, month: Int) = "${WEEKDAYS[weekday - 1]}, ${MONTHS[month - 1]} $day"
    override val recentSearches = "Recent searches"
    override val clearRecentSearches = "Clear recent searches"
    override fun removeRecentSearch(query: String) = "Remove “$query”"
    override val suggestions = "Suggestions"
    override val hasTodos = "Has to-dos"
    override val hasPictures = "Has media"
    override val inFolderFilter = "In folder"
    override val anyDateFilter = "Edited"
    override val last7Days = "Last 7 days"
    override val last30Days = "Last 30 days"
    override val thisYear = "This year"
    override val beforeThisYear = "Before this year"
    override val dropToAddNotes = "Drop to add as notes"
    override fun todosLeft(todos: Int, notes: Int) = "$todos left in ${noteCount(notes)}"
    override fun moreTodos(count: Int) = "$count more"
    override fun showInside(folder: String) = "Show folders in “$folder”"
    override fun hideInside(folder: String) = "Hide folders in “$folder”"
    // Round 6: library
    override fun folderMoved(name: String) = "Moved “$name”"
    override val folderMoveFailed = "Couldn’t move the folder"
    override val folderLookFailed = "Couldn’t change the folder’s colour and icon"
    // Links between notes and sums
    override val linkToNote = "Link to a note"
    override val noNotesToLink = "No other notes yet. Type a title to make one."
    override fun createNoteTitled(title: String) = "Create “$title”"
    override val openNote = "Open"
    override val linkedNoteTrashed = "In the trash"
    override val linkedNoteGone = "The linked note is no longer here"
    override val linkedFrom = "Linked from"
    override fun insertResult(result: String) = "Insert the result, $result"
    override val workOutSums = "Work out sums as you type"
    override val workOutSumsHint = "Type = after a sum to see its result"
    // Tables
    override val table = "Table"
    override val insertTable = "Add a table"
    override fun tableDescription(rows: Int, columns: Int) =
        "Table, ${if (rows == 1) "1 row" else "$rows rows"}, ${if (columns == 1) "1 column" else "$columns columns"}"
    override fun tableCell(column: String, row: Int, text: String) = "$column, row $row: ${text.ifBlank { "blank" }}"
    override fun tableHeader(text: String) = if (text.isBlank()) "Blank column header" else "Column header: $text"
    override fun tableColumn(number: Int) = "Column $number"
    override val editCell = "Edit cell"
    override val tableRow = "Row"
    override val tableColumn = "Column"
    override val insertRowAbove = "Insert row above"
    override val insertRowBelow = "Insert row below"
    override val moveRowUp = "Move row up"
    override val moveRowDown = "Move row down"
    override val deleteRow = "Delete row"
    override val insertColumnBefore = "Insert column before"
    override val insertColumnAfter = "Insert column after"
    override val moveColumnBack = "Move column back"
    override val moveColumnForward = "Move column forward"
    override val deleteColumn = "Delete column"
    override val addRow = "Add row"
    override val addColumn = "Add column"
    override val deleteTable = "Delete table"
}

object ArabicStrings :
    SheafStrings,
    SyncStrings by ArabicSyncStrings,
    SettingsStrings by ArabicSettingsStrings,
    CalendarStrings by ArabicCalendarStrings,
    ArrangeStrings by ArabicArrangeStrings,
    BackupStrings by ArabicBackupStrings,
    MediaStrings by ArabicMediaStrings,
    FrameStrings by ArabicFrameStrings,
    LookStrings by ArabicLookStrings,
    TodoStrings by ArabicTodoStrings, PictureStrings by ArabicPictureStrings, InkStrings by ArabicInkStrings,
    EditorToolStrings by ArabicEditorToolStrings,
    MapStrings by ArabicMapStrings,
    MakerStrings by ArabicMakerStrings {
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
    override val filterAll = "الكل"
    override val todos = "المهام"
    override val noTodosLeft = "لا مهام متبقية."
    override fun blankTodos(count: Int) = when (arabicPlural(count.toLong())) {
        ArabicPlural.Zero -> noTodosLeft
        ArabicPlural.One -> "مهمة واحدة بلا نص"
        ArabicPlural.Two -> "مهمتان بلا نص"
        ArabicPlural.Few -> "$count مهام بلا نص"
        else -> "$count مهمة بلا نص"
    }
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
    override val close = "إغلاق"
    override val move = "نقل"

    override fun editedStamp(day: Int, month: Int, year: Int, hour: Int, minute: Int) =
        "$day ${MONTHS[month - 1]} $year، " + stamp(Stamp.Time(hour, minute))
    override val folders = "المجلدات"
    override val foldersEmpty = "تظهر هنا المجلدات التي تنشئها."
    override val emptyUnfiled = "تظهر هنا الملاحظات التي لا تضعها في مجلد."
    override val folder = "مجلد"
    override val folderEmpty = "هذا المجلد فارغ. اضغط مطولًا على ملاحظة لنقلها إليه."
    override val deleteFolderBody = "تنتقل الملاحظات والمجلدات التي بداخله مستوى إلى الأعلى، ولا تُحذف أي ملاحظة."
    override fun deleteNamed(name: String) = "حذف «$name»"
    override fun deleteNamedQuestion(name: String) = "حذف «$name»؟"

    override val tags = "الوسوم"
    override val noNotesHere = "لا ملاحظات هنا."

    override val trash = "المحذوفات"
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
    override val copy = "نسخ"
    override val cut = "قص"
    override val paste = "لصق"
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
    override val styleTitle = "عنوان كبير"
    override val styleHeading = "عنوان"
    override val styleSubheading = "عنوان فرعي"
    override val styleBody = "نص"
    override val styleMonospaced = "أحادي المسافة"
    override val bulletedList = "قائمة نقطية"
    override val numberedList = "قائمة مرقّمة"
    override fun lineNumber(number: Int) = "الرقم $number"
    override val changeNumber = "تغيير الرقم"
    override fun countOn(number: Int) = "متابعة القائمة السابقة ($number)"
    override val startAtOne = "البدء من 1"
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
    override val duplicate = "تكرار"
    override val noteInfo = "معلومات الملاحظة"
    override val created = "تاريخ الإنشاء"
    override val lastEdited = "آخر تعديل"
    override val words = "الكلمات"
    override val characters = "الأحرف"
    override val readingTime = "مدة القراءة"
    override fun minutesShort(minutes: Int) = if (minutes == 0) "< 1 د" else "$minutes د"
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
    // Library, shell and settings (M3)
    override val appName = "Sheaf"
    override val openMenu = "فتح القائمة"
    override val newChecklist = "قائمة مهام جديدة"
    override val closeSearch = "إغلاق البحث"
    override val scopeChecklists = "قوائم المهام"
    override fun scopeIn(name: String) = "في «$name»"
    override val viewOptions = "خيارات العرض"
    override val sortBy = "الترتيب حسب"
    override val sortEdited = "تاريخ التعديل"
    override val sortCreated = "تاريخ الإنشاء"
    override val sortTitle = "العنوان"
    override val groupByDate = "التجميع حسب التاريخ"
    override val showPreviews = "إظهار المعاينات"
    override val layoutList = "قائمة"
    override val layoutGallery = "معرض"
    // Short enough for a top bar beside four actions; the verbal noun takes any number without changing form.
    override fun selectedCount(count: Int) = when (arabicPlural(count.toLong())) {
        ArabicPlural.Zero -> "لا تحديد"
        else -> "تم تحديد $count"
    }
    override val clearSelection = "إلغاء التحديد"
    override val selectAll = "تحديد الكل"
    override val duplicateNotes = "تكرار"
    override val selected = "محددة"
    override val notSelected = "غير محددة"
    override fun movedToTrash(count: Int) = when (arabicPlural(count.toLong())) {
        ArabicPlural.Zero, ArabicPlural.One -> "نُقلت الملاحظة إلى المحذوفات"
        ArabicPlural.Two -> "نُقلت ملاحظتان إلى المحذوفات"
        ArabicPlural.Few -> "نُقلت $count ملاحظات إلى المحذوفات"
        ArabicPlural.Many, ArabicPlural.Other -> "نُقلت $count ملاحظة إلى المحذوفات"
    }
    override fun movedToFolder(name: String) = "نُقلت إلى «$name»"
    override val undoAction = "تراجع"
    override fun restoredCount(count: Int) = when (arabicPlural(count.toLong())) {
        ArabicPlural.Zero, ArabicPlural.One -> "استُعيدت الملاحظة"
        ArabicPlural.Two -> "استُعيدت ملاحظتان"
        ArabicPlural.Few -> "استُعيدت $count ملاحظات"
        ArabicPlural.Many, ArabicPlural.Other -> "استُعيدت $count ملاحظة"
    }
    override fun deletesIn(days: Int) = when (days) {
        0 -> "تُحذف نهائيًا اليوم"
        1 -> "تُحذف نهائيًا غدًا"
        else -> "تُحذف نهائيًا بعد " + counted(days.toLong(), "يوم", "يومين", "أيام", "يومًا")
    }
    override val keptUntilDeleted = "تبقى حتى تحذفها"
    override fun trashRetention(days: Int) =
        if (days == 0) "تبقى الملاحظات هنا حتى تحذفها." else "تُحذف الملاحظات هنا نهائيًا بعد ${keepDays(days)}."
    override val emptyTrash = "إفراغ المحذوفات"
    override val deleteForever = "حذف نهائي"
    override fun deleteForeverQuestion(count: Int) = when (arabicPlural(count.toLong())) {
        ArabicPlural.Zero, ArabicPlural.One -> "حذف الملاحظة نهائيًا؟"
        ArabicPlural.Two -> "حذف الملاحظتين نهائيًا؟"
        ArabicPlural.Few -> "حذف $count ملاحظات نهائيًا؟"
        ArabicPlural.Many, ArabicPlural.Other -> "حذف $count ملاحظة نهائيًا؟"
    }
    override val emptyAllTitle = "لا ملاحظات بعد"
    override val emptyAllBody = "تظهر هنا الملاحظات التي تكتبها."
    override val emptyPinned = "ثبّت الملاحظات التي تعود إليها لتبقى في الأعلى."
    override val noResultsHint = "جرّب كلمات أقل أو تهجئة أخرى."
    // Isolated left to right, so the count reads 1/4 inside Arabic text whatever comes before or after it.
    override fun todoProgress(done: Int, total: Int) = "\u2066$done/$total\u2069"
    override val settings = "الإعدادات"
    override val appearance = "المظهر"
    override val theme = "السمة"
    override val themeSystem = "النظام"
    override val themeLight = "فاتحة"
    override val themeDark = "داكنة"
    override val dynamicColor = "ألوان ديناميكية"
    override val dynamicColorHint = "ألوان مأخوذة من خلفية الشاشة"
    override val accentColor = "لون التمييز"
    override val accentColorHint = "يُستعمل حين تكون الألوان الديناميكية متوقفة"
    override val accentNames = listOf("زنجاري", "حبري", "برقوقي", "طيني", "زعفراني", "أردوازي")
    override val pureBlack = "أسود خالص"
    override val pureBlackHint = "خلفية سوداء في السمة الداكنة"
    override val appIcon = "أيقونة التطبيق"
    override val appIconNames = listOf(
        // Classic (10)
        "حزمة", "حصاد", "نون", "أقمار", "طائر", "خاتم", "كثبان", "مؤشّر", "بكسل", "وُريقة",
        // Pure Creativity — Signature (10)
        "نبض", "ختم شمعي", "محبرة", "فانوس", "منشور", "مفتاح", "يراعة", "بوصلة", "طيّة", "تعويذة",
        // Skill Studio (20)
        "شعار S", "ريشة", "تجليد", "قلم",
        "دفتر", "شرارة", "طبقات", "إشارة",
        "مِسَلّة", "عدسة", "ساعة رملية", "صدى",
        "مذكرة جلدية", "زجاج سائل", "آلة كاتبة", "نحاس",
        "بومة", "برعم", "صاروخ", "شبح لطيف",
    )
    override val appIconIdeas = listOf(
        // Classic (10)
        "أوراق جُمعت ورُبطت كحزمة قمح",
        "كل حبّة ورقة مطوية",
        "الحرف محبرة، ونقطته أول قطرة",
        "لما تكتبه في آخر الليل",
        "ورقة واحدة طُويت حتى طارت",
        "ورقتان مربّعتان تصنعان نجمة ثمانية",
        "ورق مقصوص، وأقرب كثيب مسطّر كالدفتر",
        "ثلاثة أسطر، ومكان للكلمة التالية",
        "محفوظة هنا، على جهازك",
        "ورقة صغيرة لسانها شريط قراءة",
        // Pure Creativity — Signature (10)
        "ريشة زمردية نابضة بضوء ذهبي تجذبك للضغط فوراً",
        "ختم شمعي قرمزي بارز بقلب ذهبي فوق ورق مسطّر",
        "محبرة بلورية تفيض بحبر ذهبي مصهور وريشة مائلة",
        "فانوس ورقي دافئ يشعّ نوره العنبري في سكون الليل",
        "منشور زجاجي يفكّك الفكرة الواحدة إلى طيف لوني ساطع",
        "زرّ ميكانيكي ثلاثي الأبعاد بإضاءة زمردية يغريك بالضغط",
        "ومضة إلهام حية مضيئة محفوظة داخل قارورة زجاجية",
        "بوصلة نحاسية فاخرة بإبرة ياقوتية تشير نحو فكرتك القادمة",
        "ورقة تلتف زاويتها لتكشف عن بريق سري يثير الفضول",
        "حجر بركاني أسود مرمّم بعروق ذهب الكينتسوغي المضيئة",
        // Skill Studio (20)
        "شريطان ورقيان متعانقان يصنعان حرف S منحوتاً برباط ذهبي",
        "ريشة هندسية بفراغ سلبي حاد تحضن قطرة حبر ذهبية",
        "حلقتا أوراق متداخلتان في عقدة ذاكرة لا تنتهي",
        "ريشة كتابة بمنحنى ذهبي بجانب نقطة حبر قرمزية بارزة",
        "دفتر بغلاف صلب وحلقات معدنية ورباط كهرماني أنيق",
        "نجمة أفكار رباعية ساطعة داخل إطار تركيز هندسي",
        "ثلاث بطاقات ملاحظات متدرّجة تعلوها علامة إنجاز مرجانية",
        "شريط قراءة كحلي عريض تتوسطه نجمة ذهبية مفرّغة",
        "لوح ورقي أبيض بكتلة صلبة وطيّة زمردية على خلفية داكنة",
        "ست شفرات عدسة متماثلة تحيط بنواة تركيز زمردية مضيئة",
        "ساعة رملية بلاتينية متماثلة تتوسطها حبة ذهب ساقطة",
        "موجات صوتية متماثلة تنبعث من مؤشر كتابة سماوي مضيء",
        "مذكرة من الجلد المخيط تحتضن ورقاً عاجياً وشريطاً حريرياً",
        "زجاج سائل مصقول بحافة لامعة وقلم أبيض طافٍ",
        "آلة كاتبة مينا زمردية تُخرج ورقة جديدة بذراع نحاسية",
        "لوح نحاسي مصقول محفور عليه شعار الحزمة باللون الأسود",
        "بومة ليلية بعينين لامعتين تسهر على ملاحظاتك المتأخرة",
        "برعم فكرة نضر ينبت مباشرة من قارب ورقي مطوي",
        "صاروخ ورقي منطلق للأعلى بذيل ذهبي ونجوم متلألئة",
        "شبح لطيف من ورق مسطّر بعيون لامعة ونجوم عائمة",
    )
    override val appIconAnimationNames = listOf(
        "تفتّح الأوراق",
        "تموّج الحبر",
        "ضغطة الختم",
        "فرد الأوريغامي",
        "توهّج الفانوس",
        "وميض المنشور",
        "دوران البوصلة",
        "قفزة لطيفة",
        "نقرة المفتاح",
        "انزلاق البطاقات",
    )
    override val appIconAll = "الكل"
    override val appIconClassic = "الكلاسيكية"
    override val appIconSignature = "إبداع خالص"
    override val appIconStudio = "استوديو المهارات"
    override val appIconReplay = "إعادة الحركة"
    override val appIconLaunchPreview = "معاينة الفتح"
    override val appIconShapeSquircle = "منحني"
    override val appIconShapeCircle = "دائري"
    override val appIconShapeRounded = "مربّع"
    override val appIconShapeMono = "أحادي"
    override val appIconLaunchAnimation = "أنميشن فتح التطبيق"
    override val appIconLaunchAnimationHint = "تشغيل حركة الأيقونة المختارة عند فتح التطبيق"
    override fun appIconCraftedWith(skill: String) = "بمهارة: $skill"
    override val textSize = "حجم النص"
    override val textSizeNames = listOf("صغير", "افتراضي", "كبير", "كبير جدًا")
    override val textSample = "ملاحظاتك تعيش على هذا الجهاز، وهي ملكك."
    override val paper = "الورق"
    override val paperPlain = "سادة"
    override val paperLines = "مسطّر"
    override val paperGrid = "مربعات"
    override val languageSetting = "اللغة"
    override val languageSystem = "لغة النظام"
    override val newNotesStartWith = "تبدأ الملاحظة الجديدة بـ"
    override val startWithTitle = "عنوان كبير"
    override val startWithHeading = "عنوان"
    override val startWithBody = "نص"
    override val defaultView = "طريقة العرض"
    override val checkedToBottom = "نقل العناصر المنجزة إلى الأسفل"
    override val deletedNotes = "الملاحظات المحذوفة"
    override val keepDeletedFor = "الاحتفاظ بالمحذوفات لمدة"
    override fun keepDays(days: Int) = counted(days.toLong(), "يوم", "يومين", "أيام", "يومًا")
    override val keepForever = "دائمًا"
    override val confirmDelete = "السؤال قبل الحذف"
    override val confirmDeleteHint = "قبل حذف أي ملاحظة نهائيًا"
    override val dataSection = "البيانات"
    override val importMarkdownEllipsis = "استيراد Markdown…"
    override val exportAllEllipsis = "تصدير الكل بصيغة Markdown…"
    override fun exportedCount(count: Int) = when (arabicPlural(count.toLong())) {
        ArabicPlural.Zero -> "لم تُصدَّر أي ملاحظة"
        ArabicPlural.One -> "صُدّرت ملاحظة واحدة"
        ArabicPlural.Two -> "صُدّرت ملاحظتان"
        ArabicPlural.Few -> "صُدّرت $count ملاحظات"
        ArabicPlural.Many, ArabicPlural.Other -> "صُدّرت $count ملاحظة"
    }
    override val exportFailed = "تعذّر تصدير الملاحظات"
    override fun importedCount(count: Int) = when (arabicPlural(count.toLong())) {
        ArabicPlural.Zero -> "لم تُستورد أي ملاحظة"
        ArabicPlural.One -> "استُوردت ملاحظة واحدة"
        ArabicPlural.Two -> "استُوردت ملاحظتان"
        ArabicPlural.Few -> "استُوردت $count ملاحظات"
        ArabicPlural.Many, ArabicPlural.Other -> "استُوردت $count ملاحظة"
    }
    override val about = "حول التطبيق"
    override fun version(name: String) = "الإصدار $name"
    override val aboutTagline = "ملاحظات محلية أولًا: لك، وعلى جهازك."
    override val licence = "برنامج حر بموجب رخصة GNU GPL، الإصدار 3 أو أحدث"
    override val menuFile = "ملف"
    override val menuView = "عرض"
    override val quit = "إنهاء"
    override val folderOptions = "خيارات المجلد"

    // Round 2: editor and data
    override fun editedAgo(elapsed: Elapsed) = "عُدّلت " + when (elapsed) {
        Elapsed.JustNow -> "الآن"
        Elapsed.Yesterday -> "أمس"
        is Elapsed.Minutes -> "قبل " + counted(elapsed.count, "دقيقة", "دقيقتين", "دقائق", "دقيقة")
        is Elapsed.Hours -> "قبل " + counted(elapsed.count, "ساعة", "ساعتين", "ساعات", "ساعة")
        is Elapsed.Days -> "قبل " + counted(elapsed.count, "يوم", "يومين", "أيام", "يومًا")
        is Elapsed.Weeks -> "قبل " + counted(elapsed.count, "أسبوع", "أسبوعين", "أسابيع", "أسبوعًا")
        is Elapsed.Months -> "قبل " + counted(elapsed.count, "شهر", "شهرين", "أشهر", "شهرًا")
        is Elapsed.Years -> "قبل " + counted(elapsed.count, "سنة", "سنتين", "سنوات", "سنة")
    }
    override val noteGone = "لم تعد هذه الملاحظة موجودة."
    // Round 2: library and shell
    override val noteKind = "ملاحظة"
    override val textSizeGlyph = "أ"
    override val showAll = "عرض الكل"
    override val showFewer = "عرض أقل"
    // Round 3: editor and data
    override val fileTooLarge = "الملف أكبر من أن يُضاف"
    // Round 3: library and shell
    override val searchNotes = "ابحث في الملاحظات"
    override val searchDeleted = "ابحث في المحذوفات"
    // Isolated left to right, or the plus sign would trail the number ("1+") in a right-to-left line.
    override fun moreTags(count: Int) = "\u2066+$count\u2069"
    override fun moreTagsDescription(count: Int) = when (arabicPlural(count.toLong())) {
        ArabicPlural.Zero -> "لا وسوم أخرى"
        ArabicPlural.One -> "وسم آخر"
        ArabicPlural.Two -> "وسمان آخران"
        ArabicPlural.Few -> "$count وسوم أخرى"
        ArabicPlural.Many -> "$count وسمًا آخر"
        ArabicPlural.Other -> "$count وسم آخر"
    }
    override fun resultsAtLeast(count: Int, query: String) = when (arabicPlural(count.toLong())) {
        ArabicPlural.Few -> "$count نتائج أو أكثر لـ«$query»"
        else -> "$count نتيجة أو أكثر لـ«$query»"
    }
    override fun restoreNamed(title: String) = "استعادة «$title»"
    override fun deleteForeverNamed(title: String) = "حذف «$title» نهائيًا"
    // Round 4: editor and data
    override val alreadyOpenTitle = "Sheaf مفتوح بالفعل"
    override val alreadyOpenBody = "يعمل Sheaf في نافذة أخرى. انتقل إلى تلك النافذة لمتابعة الكتابة، فلا يمكن إلا لنافذة واحدة أن تحفظ ملاحظاتك في الوقت نفسه."
    // Round 4: library and shell
    override val railNotes = "الملاحظات"
    override val railFoldersAndTags = "المجلدات والوسوم"
    // Round 5: editor and platform
    override val openingNotes = "جارٍ فتح ملاحظاتك"
    // Round 5: library and shell
    override val fromTemplate = "من قالب"
    override val templatesTitle = "ابدأ من قالب"
    override val templateChecklist = TemplateWords("قائمة مهام", "ما يجب إنجازه اليوم، ثم ما يمكن تأجيله", "مهام", listOf("ضروري", "إن سمح الوقت"))
    override val templateMeeting =
        TemplateWords("ملاحظات اجتماع", "من حضر، وما قيل، وما الخطوة التالية", "ملاحظات اجتماع", listOf("الحضور", "جدول الأعمال", "القرارات", "المهام المطلوبة"))
    override val templateShopping =
        TemplateWords("قائمة تسوق", "مرتّبة حسب الأقسام، تشطب عناصرها أثناء التسوق", "قائمة تسوق", listOf("خضار وفواكه", "مؤونة", "مستلزمات المنزل"))
    override val templateJournal = TemplateWords("يوميات", "بضعة أسطر عن يومك", "يوميات", listOf("أشياء أمتنّ لها", "ما حدث اليوم", "للغد"))
    override val templateRecipe = TemplateWords("وصفة", "مكوّنات تشطبها، ثم خطوات التحضير", "وصفة", listOf("المكوّنات", "الخطوات", "ملاحظات"))
    override fun datedTitle(title: String, day: Int, month: Int, year: Int) = "$title، $day ${MONTHS[month - 1]}"
    override val quickStartTitle = "ابدأ شيئًا جديدًا"
    override val quickStartHint = "أو اختر ملاحظة من القائمة."
    override val recentlyEdited = "عُدّلت مؤخرًا"
    override val trashNothingOpen = "لا شيء مفتوح"
    override val trashNothingOpenHint = "افتح ملاحظة محذوفة لتقرأها قبل أن تستعيدها أو تحذفها نهائيًا."
    override val showPinned = "إظهار الملاحظات المثبّتة"
    override val hidePinned = "إخفاء الملاحظات المثبّتة"
    override val moreWaysToStart = "طرق أخرى للبدء"
    // Wave 5: drawing and export
    override val drawing = "رسم"
    override fun drawingDescription(strokes: Int) = when (arabicPlural(strokes.toLong())) {
        ArabicPlural.Zero -> "رسم فارغ"
        ArabicPlural.One -> "رسم، خط واحد"
        ArabicPlural.Two -> "رسم، خطّان"
        ArabicPlural.Few -> "رسم، $strokes خطوط"
        ArabicPlural.Many -> "رسم، $strokes خطًا"
        ArabicPlural.Other -> "رسم، $strokes خط"
    }
    override val insertDrawing = "إضافة رسم"
    override val editDrawing = "تعديل الرسم"
    override val drawingCanvas = "لوحة الرسم"
    override val pen = "قلم"
    override val marker = "قلم تحديد"
    override val eraser = "ممحاة"
    override val colorInk = "حبر"
    override val colorPaper = "لون الورق"
    override val colorRed = "أحمر"
    override val colorOrange = "برتقالي"
    override val colorYellow = "أصفر"
    override val colorGreen = "أخضر"
    override val colorBlue = "أزرق"
    override val colorPurple = "بنفسجي"
    override val strokeFine = "رفيع"
    override val strokeMedium = "متوسط"
    override val strokeBold = "عريض"
    override val clearDrawing = "مسح الرسم"
    override val clearDrawingQuestion = "أتمسح الرسم كله؟ يمكنك التراجع عن ذلك."
    override val doneDrawing = "تم"
    override val exportNote = "تصدير"
    override val exportPdf = "PDF"
    override val exportImage = "صورة"
    override val exportPdfDetail = "صفحات للطباعة أو الإرسال"
    override val exportImageDetail = "صورة واحدة للملاحظة كلها، لمحادثة أو منشور"
    override val exportShare = "مشاركة"
    override val exportSaveTo = "حفظ في…"
    override val exportPreparing = "جارٍ التحضير…"
    override val shareText = "نص"
    override val shareTextDetail = "الكلمات بصيغة Markdown، لرسالة أو تطبيق آخر"
    override val exportSaved = "حُفظ"
    override val exportNoteFailed = "تعذّر تصدير هذه الملاحظة"
    override fun pageNumber(page: Int, total: Int) = "صفحة $page من $total"
    override val imageContinues = "للملاحظة بقية: صدّرها PDF لترى كل ما فيها"
    override val dragToMove = "اسحب للنقل"
    override val moveUp = "نقل لأعلى"
    override val moveDown = "نقل لأسفل"
    override val dropToAdd = "أفلِت لإضافته إلى الملاحظة"
    override val blockMenu = "تحويل إلى"
    override val noBlocksMatch = "لا كتلة بهذا الاسم"
    override val openLink = "فتح الرابط"
    override val copyLink = "نسخ الرابط"
    override val linkCopied = "نُسخ الرابط"
    // Wave 5: library
    override val manageFolders = "إدارة المجلدات"
    override val manageFoldersHint = "اسحب مجلدًا لتغيير ترتيبه، أو أفلته على مجلد آخر ليصبح داخله."
    override val folderLook = "اللون والأيقونة"
    override val folderColor = "اللون"
    override val folderIcon = "الأيقونة"
    override val plainFolder = "عادي"
    override fun folderColorName(key: String) = when (key) {
        "rose" -> "وردي"
        "tangerine" -> "برتقالي"
        "amber" -> "كهرماني"
        "lime" -> "ليموني"
        "green" -> "أخضر"
        "teal" -> "فيروزي"
        "sky" -> "سماوي"
        "indigo" -> "نيلي"
        "violet" -> "بنفسجي"
        "berry" -> "توتي"
        else -> plainFolder
    }
    override fun folderIconName(key: String) = when (key) {
        "work" -> "عمل"
        "home" -> "منزل"
        "school" -> "دراسة"
        "travel" -> "سفر"
        "restaurant" -> "طعام"
        "shopping" -> "تسوق"
        "favorite" -> "مفضلة"
        "star" -> "نجمة"
        "lightbulb" -> "أفكار"
        "book" -> "قراءة"
        "music" -> "موسيقى"
        "fitness" -> "رياضة"
        "savings" -> "مال"
        "code" -> "برمجة"
        "palette" -> "فن"
        "pets" -> "حيوانات أليفة"
        else -> folder
    }
    override val moveInto = "نقل إلى داخل…"
    override fun moveFolderInto(name: String) = "نقل «$name» إلى"
    override val topLevel = "المستوى الأعلى"
    override val reorderFolder = "اسحب لإعادة الترتيب"
    override val peek = "عرض المزيد"
    override val nextUp = "التالي"
    override val startWith = "ابدأ بـ"
    override val scrollToTop = "العودة إلى الأعلى"
    override val yourWeek = "أسبوعك"
    override val nothingThatDay = "لم يُكتب شيء في هذا اليوم"
    override fun weekdayLetter(day: Int) = listOf("ن", "ث", "ر", "خ", "ج", "س", "ح")[day - 1]
    override fun leftToDo(count: Int) = if (count == 1) "مهمة متبقية" else "المتبقي $count"
    override val allDone = "اكتمل الكل"
    override fun ticked(text: String) = "تم: $text"
    override val nothingPinned = "لا شيء مثبّت"
    override fun moreNotes(count: Int) = "و$count أخرى"
    override val blockActions = "خيارات السطر"
    override val slideToMove = "نقل السطر: اضغط مطوّلًا ثم حرّك"
    override val duplicateLine = "تكرار السطر"
    override val deleteLine = "حذف السطر"
    override val haptics = "الاهتزازات"
    override val hapticsHint = "نقرة خفيفة عند التحريك والضغط المطوّل والسحب"
    override fun pinnedCount(count: Int) = when (arabicPlural(count.toLong())) {
        ArabicPlural.Zero -> "لم تُثبَّت أي ملاحظة"
        ArabicPlural.One -> "ثُبّتت الملاحظة"
        ArabicPlural.Two -> "ثُبّتت ملاحظتان"
        ArabicPlural.Few -> "ثُبّتت $count ملاحظات"
        ArabicPlural.Many -> "ثُبّتت $count ملاحظة"
        ArabicPlural.Other -> "ثُبّتت $count ملاحظة"
    }
    override val picturesView = "الوسائط"
    override val emptyPictures = "تظهر هنا الملاحظات التي فيها صورة أو رسم أو تسجيل أو مكان."
    override val jumpBackIn = "تابع من حيث توقفت"
    override fun month(month: Int) = MONTHS[month - 1]

    override fun weekday(day: Int) = WEEKDAYS[day - 1]

    override fun todayHeader(weekday: Int, day: Int, month: Int) = "${WEEKDAYS[weekday - 1]}، $day ${MONTHS[month - 1]}"
    override val recentSearches = "عمليات البحث الأخيرة"
    override val clearRecentSearches = "مسح عمليات البحث الأخيرة"
    override fun removeRecentSearch(query: String) = "إزالة «$query»"
    override val suggestions = "اقتراحات"
    override val hasTodos = "فيها مهام"
    override val hasPictures = "فيها وسائط"
    override val inFolderFilter = "في مجلد"
    override val anyDateFilter = "وقت التعديل"
    override val last7Days = "آخر 7 أيام"
    override val last30Days = "آخر 30 يومًا"
    override val thisYear = "هذه السنة"
    override val beforeThisYear = "قبل هذه السنة"
    override val dropToAddNotes = "أفلت لإضافتها كملاحظات"
    override fun todosLeft(todos: Int, notes: Int): String {
        val left = when (arabicPlural(todos.toLong())) {
            ArabicPlural.Zero -> return noTodosLeft
            ArabicPlural.One -> "بقيت مهمة واحدة"
            ArabicPlural.Two -> "بقيت مهمتان"
            ArabicPlural.Few -> "بقيت $todos مهام"
            ArabicPlural.Many, ArabicPlural.Other -> "بقيت $todos مهمة"
        }
        // After "in", a dual takes its other form.
        return "$left في " + if (notes == 2) "ملاحظتين" else noteCount(notes)
    }
    override fun moreTodos(count: Int) = when (arabicPlural(count.toLong())) {
        ArabicPlural.Zero, ArabicPlural.One -> "مهمة أخرى"
        ArabicPlural.Two -> "مهمتان أخريان"
        ArabicPlural.Few -> "$count مهام أخرى"
        ArabicPlural.Many, ArabicPlural.Other -> "$count مهمة أخرى"
    }
    override fun showInside(folder: String) = "إظهار المجلدات داخل «$folder»"
    override fun hideInside(folder: String) = "إخفاء المجلدات داخل «$folder»"
    // Round 6: library
    override fun folderMoved(name: String) = "نُقل «$name»"
    override val folderMoveFailed = "تعذّر نقل المجلد"
    override val folderLookFailed = "تعذّر تغيير لون المجلد وأيقونته"
    // Links between notes and sums
    override val linkToNote = "رابط إلى ملاحظة"
    override val noNotesToLink = "لا توجد ملاحظات أخرى بعد. اكتب عنوانًا لإنشاء واحدة."
    override fun createNoteTitled(title: String) = "إنشاء «$title»"
    override val openNote = "فتح"
    override val linkedNoteTrashed = "في المحذوفات"
    override val linkedNoteGone = "لم تعد الملاحظة المرتبطة موجودة"
    override val linkedFrom = "ملاحظات تشير إلى هذه"
    override fun insertResult(result: String) = "إدراج الناتج $result"
    override val workOutSums = "حساب العمليات أثناء الكتابة"
    override val workOutSumsHint = "اكتب = بعد العملية ليظهر ناتجها"
    // Tables
    override val table = "جدول"
    override val insertTable = "إضافة جدول"
    override fun tableDescription(rows: Int, columns: Int): String {
        val r = when (arabicPlural(rows.toLong())) {
            ArabicPlural.Zero -> "بلا صفوف"
            ArabicPlural.One -> "صف واحد"
            ArabicPlural.Two -> "صفان"
            ArabicPlural.Few -> "$rows صفوف"
            ArabicPlural.Many -> "$rows صفًا"
            ArabicPlural.Other -> "$rows صف"
        }
        val c = when (arabicPlural(columns.toLong())) {
            ArabicPlural.Zero -> "بلا أعمدة"
            ArabicPlural.One -> "عمود واحد"
            ArabicPlural.Two -> "عمودان"
            ArabicPlural.Few -> "$columns أعمدة"
            ArabicPlural.Many -> "$columns عمودًا"
            ArabicPlural.Other -> "$columns عمود"
        }
        return "جدول، $r، $c"
    }
    override fun tableCell(column: String, row: Int, text: String) = "$column، الصف $row: ${text.ifBlank { "فارغة" }}"
    override fun tableHeader(text: String) = if (text.isBlank()) "عنوان عمود فارغ" else "عنوان العمود: $text"
    override fun tableColumn(number: Int) = "العمود $number"
    override val editCell = "تعديل الخلية"
    override val tableRow = "الصف"
    override val tableColumn = "العمود"
    override val insertRowAbove = "إدراج صف أعلاه"
    override val insertRowBelow = "إدراج صف أسفله"
    override val moveRowUp = "نقل الصف لأعلى"
    override val moveRowDown = "نقل الصف لأسفل"
    override val deleteRow = "حذف الصف"
    override val insertColumnBefore = "إدراج عمود قبله"
    override val insertColumnAfter = "إدراج عمود بعده"
    override val moveColumnBack = "تقديم العمود"
    override val moveColumnForward = "تأخير العمود"
    override val deleteColumn = "حذف العمود"
    override val addRow = "إضافة صف"
    override val addColumn = "إضافة عمود"
    override val deleteTable = "حذف الجدول"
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
