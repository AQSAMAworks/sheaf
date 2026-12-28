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
    val pageSaving: String
    val pageSync: String
    val pagePrivacy: String
    val pageExperiments: String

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
    val pageWasReset: String

    // Groups on the pages
    val groupColors: String
    val groupPage: String
    val groupTouch: String
    val groupLists: String
    val groupWriting: String
    val groupCalendar: String
    val groupSaveFiles: String
    val groupAllNotes: String

    // Appearance
    /** What the small sample page is, for a screen reader. */
    val samplePage: String
    val sampleTitle: String
    val sampleDate: String
    val sampleTodo: String
    val sampleDone: String
    val sampleFolder: String
    val sampleTag: String
    val showSample: String
    val foldSample: String
    val fontSetting: String
    val fontSettingHint: String
    val arabicFont: String
    val latinFont: String
    val latinFontHint: String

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
    val exportHint: String

    // The app's lock
    val appLock: String
    val appLockHint: String

    /** The device has no PIN, pattern, fingerprint or face to ask for. */
    val appLockNeedsScreenLock: String

    /** What the lock does and what it doesn't. */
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
    val groupTrials: String
    val experimentsIntro: String
    val experimentsBack: String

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
    override val noSettingFoundHint = "Try another word, such as colour, clock or trash."
    override val pageNotes = "Notes and editor"
    override val pageTime = "Language and time"
    override val pageSaving = "Saving and backup"
    override val pageSync = "Sync"
    override val pagePrivacy = "Privacy"
    override val pageExperiments = "Experimental"
    override fun listed(parts: List<String>) = parts.joinToString(", ")
    override val wallpaperColors = "Wallpaper colours"
    override val byEdited = "by last edit"
    override val byCreated = "by date made"
    override val byTitle = "by title"
    override fun experimentsOn(count: Int) = if (count == 0) "All off" else "$count on"
    override val lockOn = "App lock on"
    override val lockOff = "App lock off"

    override val resetPage = "Reset this page"
    override val pageWasReset = "This page is back to its original settings"
    override val groupColors = "Colours"
    override val groupPage = "The page"
    override val groupTouch = "Touch"
    override val groupLists = "Lists"
    override val groupWriting = "Writing"
    override val groupCalendar = "Calendar and clock"
    override val groupSaveFiles = "From inside a note"
    override val groupAllNotes = "To and from other apps"

    override val samplePage = "A sample note in your chosen look"
    override val sampleTitle = "At the book market"
    override val sampleDate = "Friday, 9 October"
    override val sampleTodo = "Return the poems"
    override val sampleDone = "Ask about the atlas"
    override val sampleFolder = "Reading"
    override val sampleTag = "books"
    override val showSample = "Show the whole sample"
    override val foldSample = "Make the sample small"
    override val fontSetting = "Typeface"
    override val arabicFont = "Arabic font"
    override val latinFont = "English font"
    override val latinFontHint = "For English and every other Latin alphabet"
    override val systemFont = "The system’s own"
    override val oneFontHint = "Here a note has one font: an Arabic font you choose writes English too"
    override val fontEverywhere = "Use them in the whole app"
    override val fontEverywhereHint = "Lists, menus and settings too, not only your notes"
    override val fontSettingHint = "For notes that don’t choose their own. Default is written in the two fonts below."
    override val fontSettingNames = listOf("Default", "Serif", "Mono", "Hand")

    override val showPreviewsHint = "The first lines of each note under its title"
    override val groupByDateHint = "Today, yesterday, last week and so on"
    override val groupByDateUnused = "Shows once notes are sorted by date"
    override val checkedToBottomHint = "What is left stays at the top"
    override val showNoteDate = "Details under the title"
    override val showNoteDateHint = "A note’s day, folder and tags"
    override val hideBars = "Hide the bars while scrolling"
    override val hideBarsHint = "As you read on, and the top one as you write. Scroll back or tap where it was, and it returns"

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
    override val saveToFolderHint = "Without asking"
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
    override val exportHint = "One Markdown file for each note"

    override val appLock = "App lock"
    override val appLockHint = "Ask for your fingerprint, face or PIN when Sheaf opens, and when you come back after a minute away"
    override val appLockNeedsScreenLock = "Set up a screen lock on this device first"
    override val appLockFacts = listOf(
        "It locks the screen. It doesn’t encrypt your notes on the device.",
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
    override fun dockHint(most: Int) = "This is the bar at the bottom of a phone. Drag to put it in your own order, take out what you don’t use, and add what you do: up to $most places. Holding a place looks inside it without leaving the list."
    override val addToDock = "Add to the bar"
    override fun dockIsFull(most: Int) = "The bar holds $most. Take one out to add another."
    override fun removeFromDock(place: String) = "Take $place out of the bar"
    override fun dockItemHint(item: DockItem) = when (item) {
        DockItem.Notes -> "Your way back, so it always stays"
        DockItem.Todos -> "What is left to do in every note"
        DockItem.Calendar -> "Your notes by day"
        DockItem.Pinned -> "The notes you keep at hand"
        DockItem.Pictures -> "Notes with pictures and recordings"
        DockItem.Unfiled -> "The notes you keep outside folders"
        DockItem.Search -> "Find a note by its words"
        DockItem.Map -> "Your notes and what links them"
    }

    override val groupTrials = "On trial"
    override val experimentsIntro = "Parts of Sheaf you can change, and changes we are trying out. They may change or go away."
    override val experimentsBack = "To go back from a trial, turn it off. It takes effect at once, and your notes stay as they are."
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
    override val noSettingFoundHint = "جرّب كلمة أخرى، مثل لون أو ساعة أو محذوفات."
    override val pageNotes = "الملاحظات والكتابة"
    override val pageTime = "اللغة والوقت"
    override val pageSaving = "الحفظ والنسخ الاحتياطي"
    override val pageSync = "المزامنة"
    override val pagePrivacy = "الخصوصية"
    override val pageExperiments = "تجريبي"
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

    override val resetPage = "إعادة ضبط هذه الصفحة"
    override val pageWasReset = "عادت الصفحة إلى إعداداتها الأصلية"
    override val groupColors = "الألوان"
    override val groupPage = "الصفحة"
    override val groupTouch = "اللمس"
    override val groupLists = "القوائم"
    override val groupWriting = "الكتابة"
    override val groupCalendar = "التقويم والساعة"
    override val groupSaveFiles = "من داخل الملاحظة"
    override val groupAllNotes = "من التطبيقات الأخرى وإليها"

    override val samplePage = "ملاحظة نموذجية بالشكل الذي اخترته"
    override val sampleTitle = "صباح في شارع المتنبي"
    override val sampleDate = "الجمعة، 9 تشرين الأول"
    override val sampleTodo = "إعادة ديوان الشعر"
    override val sampleDone = "السؤال عن الأطلس"
    override val sampleFolder = "قراءة"
    override val sampleTag = "كتب"
    override val showSample = "إظهار النموذج كاملًا"
    override val foldSample = "تصغير النموذج"
    override val fontSetting = "الخط"
    override val arabicFont = "الخط العربي"
    override val latinFont = "الخط الإنجليزي"
    override val latinFontHint = "للإنجليزية وكل لغة بحروف لاتينية"
    override val systemFont = "خط النظام"
    override val oneFontHint = "للملاحظة هنا خط واحد: الخط العربي الذي تختاره يكتب الإنجليزية أيضًا"
    override val fontEverywhere = "استخدامهما في التطبيق كله"
    override val fontEverywhereHint = "في القوائم والإعدادات أيضًا، لا في ملاحظاتك فقط"
    override val fontSettingHint = "للملاحظات التي لم تختر لها خطًا. يُكتب «الافتراضي» بالخطين أدناه."
    override val fontSettingNames = listOf("الافتراضي", "نسخي", "متساوٍ", "يدوي")

    override val showPreviewsHint = "السطور الأولى من كل ملاحظة تحت عنوانها"
    override val groupByDateHint = "اليوم وأمس والأسبوع الماضي وهكذا"
    override val groupByDateUnused = "يظهر حين تُرتَّب الملاحظات حسب التاريخ"
    override val checkedToBottomHint = "يبقى ما لم يُنجز في الأعلى"
    override val showNoteDate = "التفاصيل تحت العنوان"
    override val showNoteDateHint = "يوم الملاحظة ومجلدها ووسومها"
    override val hideBars = "إخفاء الأشرطة أثناء التمرير"
    override val hideBarsHint = "وأثناء الكتابة يختفي العلوي. مرّر للخلف أو اضغط أعلى الشاشة لإظهاره"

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
    override val saveToFolderHint = "دون سؤال"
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
    override val exportHint = "ملف Markdown لكل ملاحظة"

    override val appLock = "قفل التطبيق"
    override val appLockHint = "طلب البصمة أو الوجه أو رمز PIN عند فتح Sheaf، وعند العودة إليه بعد دقيقة"
    override val appLockNeedsScreenLock = "فعّل قفل الشاشة على هذا الجهاز أولًا"
    override val appLockFacts = listOf(
        "يقفل الشاشة فقط، ولا يشفّر ملاحظاتك على الجهاز.",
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
    override fun dockHint(most: Int) = "هذا هو الشريط أسفل الشاشة في الهاتف. اسحب لترتيبه كما تريد، وأزل ما لا تستخدمه وأضف ما تحتاجه، حتى $most أماكن. والضغط المطوّل على أي مكان يريك ما فيه من دون مغادرة القائمة."
    override val addToDock = "إضافة إلى الشريط"
    override fun dockIsFull(most: Int) = "يتسع الشريط لـ $most أماكن. أزل واحدًا لتضيف غيره."
    override fun removeFromDock(place: String) = "إزالة $place من الشريط"
    override fun dockItemHint(item: DockItem) = when (item) {
        DockItem.Notes -> "طريق عودتك، لذلك يبقى دائمًا"
        DockItem.Todos -> "ما بقي من مهام في كل الملاحظات"
        DockItem.Calendar -> "ملاحظاتك بحسب الأيام"
        DockItem.Pinned -> "ملاحظاتك التي تريدها قريبة"
        DockItem.Pictures -> "ملاحظات فيها صور وتسجيلات"
        DockItem.Unfiled -> "ملاحظات لم تضعها في مجلد"
        DockItem.Search -> "ابحث عن ملاحظة بكلماتها"
        DockItem.Map -> "ملاحظاتك وما يربط بينها"
    }

    override val groupTrials = "قيد التجربة"
    override val experimentsIntro = "أجزاء من التطبيق يمكنك تغييرها، وتغييرات نجرّبها. قد تتغير أو تُزال."
    override val experimentsBack = "للرجوع أوقف التجربة. يعود كل شيء فورًا، وتبقى ملاحظاتك كما هي."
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
