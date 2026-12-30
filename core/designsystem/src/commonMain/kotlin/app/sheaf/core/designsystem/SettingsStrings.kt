// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import app.sheaf.core.model.DockItem

/** A change on trial: its name, what it changes, and where to try it. */
data class ExperimentWords(val name: String, val change: String, val tryIt: String)

/** The settings pages, the experiments, the app's lock and reminders. Part of [SheafStrings]. */
interface SettingsStrings {
    // The hub
    val searchSettings: String
    fun noSettingFound(query: String): String
    val noSettingFoundHint: String
    val pageNotes: String
    val pageTime: String
    val pageText: String
    val pageBars: String
    val pageLists: String
    val pageFiles: String
    val pageSaving: String
    val pageSync: String
    val pagePrivacy: String
    val pageExperiments: String

    /** What the rows of the hub are about, group by group. */
    val hubEveryday: String
    val hubData: String
    val hubMore: String
    val barsSummary: String

    /** How many places the bottom bar has now. */
    fun placesInBar(count: Int): String
    val writingSummary: String
    val filesSummary: String
    val backUpSummary: String

    /** The three bars, in a word each: at the foot of a phone, at the side, and the one with the tools for writing. */
    val barTabs: List<String>

    /** The same in a word, for a narrow window. */
    val barTabsShort: List<String>

    /** A page's present state in a few words, one after another: "Dark, Verdigris". */
    fun listed(parts: List<String>): String
    val wallpaperColors: String

    /** The order of the notes, after how they are shown: "List, newest edits first". */
    val byEdited: String
    val byCreated: String
    val byTitle: String
    fun experimentsOn(count: Int): String
    val lockOn: String
    val lockOff: String

    // The end of a page
    val resetPage: String

    /** Under it: what it leaves alone. */
    val resetPageHint: String
    val pageWasReset: String

    /** What a switch is set to, where it is said in words. */
    val settingOn: String
    val settingOff: String

    /** Why the switch rests while the theme is light. */
    val pureBlackNeedsDark: String

    // Groups on the pages
    val groupColors: String
    val groupPage: String
    val groupTouch: String
    val groupEachNote: String
    val groupWriting: String
    val groupCalendar: String
    val groupSaveFiles: String
    val groupImport: String

    // Appearance
    /** What the small sample page is, for a screen reader. */
    val samplePage: String
    val sampleTitle: String
    val sampleDate: String
    val sampleTodo: String
    val sampleDone: String
    val sampleFolder: String
    val sampleTag: String

    /** A line of a note with its sum worked out. */
    val sampleSum: String

    /** The notes of a sample list: the title of each and how it begins. */
    val sampleNotes: List<Pair<String, String>>
    val showSample: String
    val foldSample: String
    val fontSetting: String
    val fontSettingHint: String
    val arabicFont: String
    val latinFont: String
    val latinFontHint: String

    /** Under the two fonts while a style other than the default is chosen, which they are no part of. */
    val fontRests: String

    /** Neither of the fonts that come with the app. */
    val systemFont: String

    /** Where one text can't mix two fonts. */
    val oneFontHint: String
    val fontEverywhere: String
    val fontEverywhereHint: String

    /** In the order of `NoteFont`: the default, serif, monospaced, handwriting. */
    val fontSettingNames: List<String>

    // Notes
    val showPreviewsHint: String
    val groupByDateHint: String

    /** In its place while the notes are in an order that has no dates. */
    val groupByDateUnused: String
    val checkedToBottomHint: String
    val showNoteDate: String
    val showNoteDateHint: String
    val hideBars: String
    val hideBarsHint: String

    // Language and time
    val weekStart: String

    /** [day] is the system's own first day: "System (Saturday)". */
    fun systemIs(day: String): String

    /** A weekday's name, 1 (Monday) to 7. */
    fun weekStartDay(day: Int): String
    fun weekStarts(day: String): String
    val timeFormat: String
    val timeSystem: String
    val time12: String
    val time24: String

    // Saving
    val saveTo: String
    val saveToDownloads: String
    val saveToDownloadsHint: String
    val saveToFolder: String
    val saveToFolderHint: String
    val saveToAsk: String
    val saveToAskHint: String
    val fileName: String
    val fileNaming: String

    /** Each way to name a file and an example, in the order of [app.sheaf.core.model.FileNaming]. */
    val fileNamings: List<Pair<String, String>>
    val askFileName: String
    val askFileNameHint: String
    val saveFolder: String
    val chooseFolder: String
    val importHint: String
    /** Every note written in files of Markdown, picked one by one. */
    val importFiles: String
    val importZip: String
    val importZipHint: String
    val exportHint: String

    // The app's lock
    val appLock: String
    val appLockHint: String

    /** The head of the privacy page. */
    val notesStayHere: String

    /** The same while they are synced. */
    val notesGoToSync: String
    val onlyWhereYouSync: String
    val appLockAbout: String

    /** The device has no PIN, pattern, fingerprint or face to ask for. */
    val appLockNeedsScreenLock: String

    /** What the lock does and what it doesn't. */
    /** What a lock could be taken for and isn't, always in sight under its switch. */
    val appLockLimit: String
    val appLockFacts: List<String>
    val appLocked: String
    val unlockApp: String
    val unlockReason: String
    val unlockToTurnOn: String
    val unlockToTurnOff: String

    // Reminders
    val reminderChannel: String
    val remindersOffHint: String
    val reminderChannelHint: String

    /** In place of a locked note's title. */
    val reminderLockedNote: String
    val reminderBody: String

    /** What clicking a reminder does, where the system wants a name for it. */
    val reminderOpen: String

    // The bar at the bottom of a phone
    val dockBar: String

    /** [most] is how many places it can hold. */
    fun dockHint(most: Int): String
    val addToDock: String
    fun dockIsFull(most: Int): String

    /** For a screen reader, on the button that takes [place] out. */
    fun removeFromDock(place: String): String
    fun dockItemHint(item: DockItem): String

    // Experiments
    val experimentsIntro: String

    /** Before where to try an experiment. */
    val experimentTry: String
    val experimentColor: ExperimentWords
    val experimentPaint: ExperimentWords
    val experimentMap: ExperimentWords
    val liquidGlass: String
    val liquidGlassHint: String
    val glassLook: String
    val glassLookHint: String
    val glassClear: String
    val glassFrosted: String
}

internal object EnglishSettingsStrings : SettingsStrings {
    override val searchSettings = "Search settings"
    override fun noSettingFound(query: String) = "No setting for “$query”"
    override val noSettingFoundHint = "Try another word, or one of these."
    override val pageNotes = "Writing"
    override val pageTime = "Language and time"
    override val pageText = "Text and paper"
    override val pageBars = "Bars and tools"
    override val pageLists = "Notes list"
    override val pageFiles = "Import and files"
    override val pageSaving = "Backup"
    override val pageSync = "Sync"
    override val pagePrivacy = "Privacy and lock"
    override val pageExperiments = "Experimental"
    override val hubEveryday = "Everyday use"
    override val hubData = "Your notes and data"
    override val hubMore = "More"
    override val barsSummary = "Bottom bar, sidebar, writing toolbar"
    override fun placesInBar(count: Int) = if (count == 1) "1 place in the bar" else "$count places in the bar"
    override val writingSummary = "New notes, to-dos, reading"
    override val filesSummary = "From other apps, export, space used"
    override val backUpSummary = "Copy everything, or bring it back"
    override val barTabs = listOf("Bottom bar", "Sidebar", "Writing toolbar")
    override val barTabsShort = listOf("Bottom", "Side", "Writing")
    override fun listed(parts: List<String>) = parts.joinToString(", ")
    override val wallpaperColors = "Wallpaper colours"
    override val byEdited = "by last edit"
    override val byCreated = "by date made"
    override val byTitle = "by title"
    override fun experimentsOn(count: Int) = if (count == 0) "All off" else "$count on"
    override val lockOn = "App lock on"
    override val lockOff = "App lock off"

    override val resetPage = "Put these settings back"
    override val resetPageHint = "As they were when Sheaf was new. Your notes and files stay."
    override val pageWasReset = "This page is back to its original settings"
    override val settingOn = "On"
    override val settingOff = "Off"
    override val pureBlackNeedsDark = "Only with the dark theme"
    override val groupColors = "Colour"
    override val groupPage = "Font"
    override val groupTouch = "Touch and motion"
    override val groupEachNote = "On each note"
    override val groupWriting = "While reading and writing"
    override val groupCalendar = "Calendar and clock"
    override val groupSaveFiles = "Pictures and files you save"
    override val groupImport = "Import notes"

    override val samplePage = "A sample note in your chosen look"
    override val sampleTitle = "At the book market"
    override val sampleDate = "Friday, 9 October"
    override val sampleTodo = "Return the poems"
    override val sampleDone = "Ask about the atlas"
    override val sampleFolder = "Reading"
    override val sampleTag = "books"
    override val sampleSum = "Two tickets: 2 × 14 = 28"
    override val sampleNotes = listOf(
        "At the book market" to "The poet’s corner opens at nine.",
        "Weekend by the sea" to "Pack light, and leave early.",
        "Lentil soup" to "Onions first, then the cumin.",
        "Gift ideas" to "A lamp, or something for the garden.",
    )
    override val showSample = "Show the whole sample"
    override val foldSample = "Make the sample small"
    override val fontSetting = "Font style"
    override val arabicFont = "Arabic font"
    override val latinFont = "English font"
    override val latinFontHint = "And every other Latin alphabet"
    override val fontRests = "Only in the Default style. Choosing one goes back to it."
    override val systemFont = "System font"
    override val oneFontHint = "Here a note has one font: an Arabic font you choose writes English too"
    override val fontEverywhere = "Use in the whole app"
    override val fontEverywhereHint = "In lists, menus and settings too"
    override val fontSettingHint = "For notes that don’t have a font of their own"
    override val fontSettingNames = listOf("Default", "Serif", "Mono", "Hand")

    override val showPreviewsHint = "The first lines of the note under its title"
    override val groupByDateHint = "Under headings such as Today and Yesterday"
    override val groupByDateUnused = "Shows once notes are sorted by date"
    override val checkedToBottomHint = "What is left stays at the top"
    override val showNoteDate = "Show date, folder and tags"
    override val showNoteDateHint = "In a small line under the title"
    override val hideBars = "Hide the bars while reading"
    override val hideBarsHint = "They slide away as you scroll down, and the top one as you write. Scroll back to see them."

    override val weekStart = "Week starts on"
    override fun systemIs(day: String) = "System ($day)"
    override fun weekStartDay(day: Int) = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")[day - 1]
    override fun weekStarts(day: String) = "week from $day"
    override val timeFormat = "Clock"
    override val timeSystem = "System"
    override val time12 = "12-hour"
    override val time24 = "24-hour"

    override val saveTo = "Save files to"
    override val saveToDownloads = "Downloads"
    override val saveToDownloadsHint = "In a Sheaf folder, without asking"
    override val saveToFolder = "A folder you choose"
    override val saveToFolderHint = "Files go there without asking you"
    override val saveToAsk = "Ask every time"
    override val saveToAskHint = "Pick the place and the name for each file"
    override val fileName = "File name"
    override val fileNaming = "Name files by"
    override val fileNamings = listOf(
        "Title, date and number" to "Trip plan 2026-05-01 02",
        "Title, date and time" to "Trip plan 2026-05-01 14.32",
        "Number only" to "Sheaf 0017",
        "Title only" to "Trip plan",
    )
    override val askFileName = "Ask for a name"
    override val askFileNameHint = "Before each picture or table is saved"
    override val saveFolder = "Folder"
    override val chooseFolder = "Choose a folder"
    override val importHint = "Each file becomes a note"
    override val importFiles = "From Markdown files…"
    override val importZip = "From another app…"
    override val importZipHint = "Export your notes there as Markdown, then choose the ZIP here. Nothing you have is replaced."
    override val exportHint = "One Markdown file for each note"

    override val appLock = "App lock"
    override val appLockHint = "Fingerprint, face or PIN to open Sheaf"
    override val notesStayHere = "Your notes stay on this device"
    override val notesGoToSync = "Your notes are here and where you sync"
    override val onlyWhereYouSync = "They go to the storage you connected, and to nobody else unless you share them."
    override val appLockAbout = "What the lock does and doesn’t do"
    override val appLockNeedsScreenLock = "Set up a screen lock on this device first"
    override val appLockLimit = "It keeps others out of Sheaf. It doesn’t encrypt the notes on this device."
    override val appLockFacts = listOf(
        "It asks when Sheaf opens, and when you come back after a minute away.",
        "Sheaf’s picture in recent apps is hidden too. On Android 12 and earlier, that also turns off screenshots of Sheaf.",
        "A reminder still shows its note’s title. Lock the note itself to hide that.",
    )
    override val appLocked = "Sheaf is locked"
    override val unlockApp = "Unlock"
    override val unlockReason = "Unlock to see your notes"
    override val unlockToTurnOn = "Confirm it’s you to turn on the app lock"
    override val unlockToTurnOff = "Confirm it’s you to turn off the app lock"

    override val reminderChannel = "Reminders"
    override val remindersOffHint = "Notifications are off for Sheaf. Tap to turn them on."
    override val reminderChannelHint = "Rings when a note’s reminder is due"
    override val reminderLockedNote = "A locked note"
    override val reminderBody = "Reminder"
    override val reminderOpen = "Open"

    override val dockBar = "Bottom bar"
    override fun dockHint(most: Int) = "The bar at the foot of a phone, with up to $most places. Drag them into your order. While using Sheaf, press and hold one for a quick look at its page."
    override val addToDock = "Add to the bar"
    override fun dockIsFull(most: Int) = "The bar holds $most. Take one out to add another."
    override fun removeFromDock(place: String) = "Take $place out of the bar"
    override fun dockItemHint(item: DockItem) = when (item) {
        DockItem.Notes -> "Your way back, so it always stays"
        DockItem.Todos -> "What is left to do"
        DockItem.Calendar -> "Your notes by day"
        DockItem.Pinned -> "The notes you keep at hand"
        DockItem.Pictures -> "Notes with pictures and recordings"
        DockItem.Unfiled -> "The notes you keep outside folders"
        DockItem.Search -> "Find a note by its words"
        DockItem.Map -> "Your notes and what links them"
    }

    override val experimentsIntro = "Changes we are trying out. They may change or go away. Turn one off and everything is as it was; your notes stay as they are."
    override val experimentTry = "Try it"
    override val experimentColor = ExperimentWords(
        "Colour from a picture",
        "A note without a colour takes one from its first picture.",
        "Open a note with a photo in it, or look for it in your list.",
    )
    override val experimentPaint = ExperimentWords(
        "Slide to tick",
        "Slide a finger down the boxes of a checklist to tick several. One undo takes them all back.",
        "In any note with a checklist, start on a box and slide.",
    )
    override val experimentMap = ExperimentWords(
        "Map of your notes",
        "Zoom out of your notes to see them all: a sheet of paper each, on the island of its folder, with the links between them. Zoom in on one to enter it.",
        "The Map button appears in the bottom bar. Or pinch two fingers together on the list, or inside a note.",
    )
    override val liquidGlass = "Liquid glass"
    override val liquidGlassHint = "Buttons, bars, menus and these settings turn to glass that bends the page under it and catches the light. Your notes stay paper."
    override val glassLook = "Kind of glass"
    override val glassLookHint = "Clear shows the page through it. Frosted keeps only its colours."
    override val glassClear = "Clear"
    override val glassFrosted = "Frosted"
}

internal object ArabicSettingsStrings : SettingsStrings {
    override val searchSettings = "ابحث في الإعدادات"
    override fun noSettingFound(query: String) = "لا يوجد إعداد لـ«$query»"
    override val noSettingFoundHint = "جرّب كلمة أخرى، أو أحد هذه."
    override val pageNotes = "الكتابة"
    override val pageTime = "اللغة والوقت"
    override val pageText = "الخط والورق"
    override val pageBars = "الأشرطة والأدوات"
    override val pageLists = "قائمة الملاحظات"
    override val pageFiles = "الاستيراد والملفات"
    override val pageSaving = "النسخ الاحتياطي"
    override val pageSync = "المزامنة"
    override val pagePrivacy = "الخصوصية والقفل"
    override val pageExperiments = "تجريبي"
    override val hubEveryday = "الاستخدام اليومي"
    override val hubData = "ملاحظاتك وبياناتك"
    override val hubMore = "المزيد"
    override val barsSummary = "الشريط السفلي والجانبي وأدوات الكتابة"
    override fun placesInBar(count: Int) = when (arabicPlural(count.toLong())) {
        ArabicPlural.One -> "مكان واحد في الشريط"
        ArabicPlural.Two -> "مكانان في الشريط"
        ArabicPlural.Few -> "$count أماكن في الشريط"
        else -> "$count مكانًا في الشريط"
    }
    override val writingSummary = "الملاحظات الجديدة والمهام والقراءة"
    override val filesSummary = "من تطبيقات أخرى، والتصدير، والمساحة"
    override val backUpSummary = "نسخ كل شيء أو استعادته"
    override val barTabs = listOf("الشريط السفلي", "الشريط الجانبي", "أدوات الكتابة")
    override val barTabsShort = listOf("بالأسفل", "بالجانب", "للكتابة")
    override fun listed(parts: List<String>) = parts.joinToString("، ")
    override val wallpaperColors = "ألوان الخلفية"
    override val byEdited = "حسب آخر تعديل"
    override val byCreated = "حسب تاريخ الإنشاء"
    override val byTitle = "حسب العنوان"
    override fun experimentsOn(count: Int) = when (arabicPlural(count.toLong())) {
        ArabicPlural.Zero -> "كلها متوقفة"
        ArabicPlural.One -> "واحدة مفعّلة"
        ArabicPlural.Two -> "اثنتان مفعّلتان"
        else -> "$count مفعّلة"
    }
    override val lockOn = "قفل التطبيق مفعّل"
    override val lockOff = "قفل التطبيق متوقف"

    override val resetPage = "إعادة هذه الإعدادات إلى أصلها"
    override val resetPageHint = "كما كانت أول مرة. ملاحظاتك وملفاتك تبقى كما هي."
    override val pageWasReset = "عادت الصفحة إلى إعداداتها الأصلية"
    override val settingOn = "مفعّل"
    override val settingOff = "متوقف"
    override val pureBlackNeedsDark = "مع الوضع الداكن فقط"
    override val groupColors = "اللون"
    override val groupPage = "الخط"
    override val groupTouch = "اللمس والحركة"
    override val groupEachNote = "في كل ملاحظة"
    override val groupWriting = "أثناء القراءة والكتابة"
    override val groupCalendar = "التقويم والساعة"
    override val groupSaveFiles = "الصور والملفات التي تحفظها"
    override val groupImport = "استيراد الملاحظات"

    override val samplePage = "ملاحظة نموذجية بالشكل الذي اخترته"
    override val sampleTitle = "صباح في شارع المتنبي"
    override val sampleDate = "الجمعة، 9 تشرين الأول"
    override val sampleTodo = "إعادة ديوان الشعر"
    override val sampleDone = "السؤال عن الأطلس"
    override val sampleFolder = "قراءة"
    override val sampleTag = "كتب"
    override val sampleSum = "ثمن تذكرتين: \u20662 × 14 = 28\u2069"
    override val sampleNotes = listOf(
        "صباح في شارع المتنبي" to "تفتح المكتبات أبوابها عند التاسعة.",
        "عطلة عند البحر" to "حقيبة خفيفة، وانطلاق مبكر.",
        "شوربة العدس" to "البصل أولًا، ثم الكمّون.",
        "أفكار للهدية" to "مصباح، أو شيء للحديقة.",
    )
    override val showSample = "إظهار النموذج كاملًا"
    override val foldSample = "تصغير النموذج"
    override val fontSetting = "نمط الخط"
    override val arabicFont = "الخط العربي"
    override val latinFont = "الخط الإنجليزي"
    override val latinFontHint = "ولكل لغة بحروف لاتينية"
    override val fontRests = "للنمط الافتراضي وحده، واختيار خط هنا يعيدك إليه."
    override val systemFont = "خط النظام"
    override val oneFontHint = "للملاحظة هنا خط واحد: الخط العربي الذي تختاره يكتب الإنجليزية أيضًا"
    override val fontEverywhere = "في التطبيق كله"
    override val fontEverywhereHint = "في القوائم والإعدادات أيضًا"
    override val fontSettingHint = "للملاحظات التي لم تختر لها خطًا بنفسها"
    override val fontSettingNames = listOf("الافتراضي", "نسخي", "متساوٍ", "يدوي")

    override val showPreviewsHint = "السطور الأولى من الملاحظة تحت عنوانها"
    override val groupByDateHint = "تحت عناوين مثل «اليوم» و«أمس»"
    override val groupByDateUnused = "يظهر حين تُرتَّب الملاحظات حسب التاريخ"
    override val checkedToBottomHint = "ويبقى ما لم يُنجز في الأعلى"
    override val showNoteDate = "إظهار التاريخ والمجلد والوسوم"
    override val showNoteDateHint = "في سطر صغير تحت العنوان"
    override val hideBars = "إخفاء الأشرطة أثناء القراءة"
    override val hideBarsHint = "تختفي عند التمرير للأسفل، ويختفي العلوي أثناء الكتابة. مرّر للخلف لتعود."

    override val weekStart = "يبدأ الأسبوع يوم"
    override fun systemIs(day: String) = "حسب النظام ($day)"
    override fun weekStartDay(day: Int) = listOf("الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد")[day - 1]
    override fun weekStarts(day: String) = "الأسبوع من $day"
    override val timeFormat = "الساعة"
    override val timeSystem = "النظام"
    override val time12 = "12 ساعة"
    override val time24 = "24 ساعة"

    override val saveTo = "مكان حفظ الملفات"
    override val saveToDownloads = "التنزيلات"
    override val saveToDownloadsHint = "في مجلد Sheaf، دون سؤال"
    override val saveToFolder = "مجلد تختاره"
    override val saveToFolderHint = "تُحفظ فيه الملفات دون سؤالك"
    override val saveToAsk = "السؤال كل مرة"
    override val saveToAskHint = "تختار المكان والاسم لكل ملف"
    override val fileName = "اسم الملف"
    override val fileNaming = "تسمية الملفات"
    override val fileNamings = listOf(
        "العنوان والتاريخ ورقم" to "خطة الرحلة \u20662026-05-01 02\u2069",
        "العنوان والتاريخ والوقت" to "خطة الرحلة \u20662026-05-01 14.32\u2069",
        "رقم فقط" to "Sheaf 0017",
        "العنوان فقط" to "خطة الرحلة",
    )
    override val askFileName = "السؤال عن الاسم"
    override val askFileNameHint = "قبل حفظ كل صورة أو جدول"
    override val saveFolder = "المجلد"
    override val chooseFolder = "اختيار مجلد"
    override val importHint = "يصبح كل ملف ملاحظة"
    override val importFiles = "من ملفات Markdown…"
    override val importZip = "من تطبيق آخر…"
    override val importZipHint = "صدّر ملاحظاتك هناك بصيغة Markdown، ثم اختر ملف ZIP هنا. لا يُستبدل شيء مما عندك."
    override val exportHint = "ملف Markdown لكل ملاحظة"

    override val appLock = "قفل التطبيق"
    override val appLockHint = "بصمة أو وجه أو رمز PIN لفتح Sheaf"
    override val notesStayHere = "ملاحظاتك تبقى على هذا الجهاز"
    override val notesGoToSync = "ملاحظاتك هنا وحيث تزامنها"
    override val onlyWhereYouSync = "تذهب إلى التخزين الذي ربطته، ولا تصل إلى غيره إلا إذا شاركتها."
    override val appLockAbout = "ما يفعله القفل وما لا يفعله"
    override val appLockNeedsScreenLock = "فعّل قفل الشاشة على هذا الجهاز أولًا"
    override val appLockLimit = "يمنع غيرك من فتح Sheaf، لكنه لا يشفّر الملاحظات على هذا الجهاز."
    override val appLockFacts = listOf(
        "يسألك عند فتح Sheaf، وعند العودة إليه بعد دقيقة.",
        "تُخفى صورة Sheaf في التطبيقات الأخيرة أيضًا. في Android 12 وما قبله يمنع ذلك تصوير الشاشة داخل Sheaf.",
        "يبقى عنوان الملاحظة ظاهرًا في التذكير. اقفل الملاحظة نفسها لإخفائه.",
    )
    override val appLocked = "Sheaf مقفل"
    override val unlockApp = "فتح القفل"
    override val unlockReason = "افتح القفل لرؤية ملاحظاتك"
    override val unlockToTurnOn = "أكّد هويتك لتفعيل قفل التطبيق"
    override val unlockToTurnOff = "أكّد هويتك لإيقاف قفل التطبيق"

    override val reminderChannel = "التذكيرات"
    override val remindersOffHint = "إشعارات Sheaf متوقفة. انقر لتفعيلها."
    override val reminderChannelHint = "تنبيه عند حلول موعد تذكير الملاحظة"
    override val reminderLockedNote = "ملاحظة مقفلة"
    override val reminderBody = "تذكير"
    override val reminderOpen = "فتح"

    override val dockBar = "الشريط السفلي"
    override fun dockHint(most: Int) = "الشريط أسفل شاشة الهاتف، ويتسع لـ $most أماكن. اسحبها لترتيبها. وأثناء استخدام التطبيق اضغط مطولًا على أحدها لتلقي نظرة على صفحته."
    override val addToDock = "إضافة إلى الشريط"
    override fun dockIsFull(most: Int) = "يتسع الشريط لـ $most أماكن. أزل واحدًا لتضيف غيره."
    override fun removeFromDock(place: String) = "إزالة $place من الشريط"
    override fun dockItemHint(item: DockItem) = when (item) {
        DockItem.Notes -> "طريق عودتك، لذلك يبقى دائمًا"
        DockItem.Todos -> "ما بقي عليك من مهام"
        DockItem.Calendar -> "ملاحظاتك بحسب الأيام"
        DockItem.Pinned -> "ملاحظاتك التي تريدها قريبة"
        DockItem.Pictures -> "ملاحظات فيها صور وتسجيلات"
        DockItem.Unfiled -> "ملاحظات لم تضعها في مجلد"
        DockItem.Search -> "ابحث عن ملاحظة بكلماتها"
        DockItem.Map -> "ملاحظاتك وما يربط بينها"
    }

    override val experimentsIntro = "تغييرات نجرّبها، وقد تتبدّل أو تُزال. أوقف أيًا منها ليعود كل شيء كما كان، وتبقى ملاحظاتك كما هي."
    override val experimentTry = "أين تجرّبها"
    override val experimentColor = ExperimentWords(
        "لون من الصورة",
        "الملاحظة التي لا لون لها تأخذ لونها من أول صورة فيها.",
        "افتح ملاحظة فيها صورة، أو ابحث عنها في القائمة.",
    )
    override val experimentPaint = ExperimentWords(
        "الإنجاز بالسحب",
        "مرّر إصبعك على مربعات القائمة لتنجز عدة عناصر. تراجع واحد يعيدها كلها.",
        "في أي ملاحظة فيها قائمة مهام، ابدأ من مربع ثم اسحب.",
    )
    override val experimentMap = ExperimentWords(
        "خريطة الملاحظات",
        "ابتعد عن ملاحظاتك لتراها كلها: كل ملاحظة ورقة على جزيرة مجلدها، وبينها الروابط. واقترب من إحداها لتدخلها.",
        "يظهر زر الخريطة في الشريط السفلي. أو ضمّ إصبعين على القائمة أو داخل ملاحظة.",
    )
    override val liquidGlass = "الزجاج السائل"
    override val liquidGlassHint = "تصير الأزرار والأشرطة والقوائم وهذه الإعدادات زجاجًا يثني الصفحة تحته ويلمع مع الضوء. أما ملاحظاتك فتبقى ورقًا."
    override val glassLook = "نوع الزجاج"
    override val glassLookHint = "الشفاف يُظهر الصفحة من خلاله، والمصنفر يُبقي ألوانها فقط."
    override val glassClear = "شفاف"
    override val glassFrosted = "مصنفر"
}
