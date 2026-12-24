// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

/** A note's look, its options, ink over it, and saving a table or a drawing. Part of [SheafStrings]. */
interface LookStrings {
    // Writing by hand over a note
    val drawOnNote: String
    val drawOnNoteCanvas: String
    val clearInk: String
    val clearInkQuestion: String

    // How the note looks
    val noteLook: String
    val lookColor: String
    val lookColorFolder: String
    val lookColorPlain: String
    val lookColorCustom: String
    val lookColorPicture: String
    val lookHue: String
    val lookFont: String
    val fontDefault: String
    val fontSerif: String
    val fontMono: String
    val fontHand: String
    val lookAsInSettings: String

    // The day and the emoji
    val noteDay: String
    val changeDay: String
    val changeTime: String
    val dayMade: String
    val emoji: String
    val addEmoji: String
    val removeEmoji: String
    val anyEmoji: String

    /** The kinds of emoji to pick from, in the order they are offered. */
    val emojiKinds: List<String>

    // Options, the lock and the reminder
    val noteOptions: String
    val lockNote: String
    val unlockNote: String
    val noteLocked: String
    val noteLockedHint: String
    val noteLockedElsewhere: String
    val openLocked: String
    val openLockedReason: String
    val lockedNow: String
    val lockNeedsScreenLock: String
    val contents: String
    val remindMe: String
    val remindInAnHour: String
    val remindTonight: String
    val remindTomorrow: String
    val remindNextWeek: String
    val remindPick: String
    val removeReminder: String
    val remindersOff: String
    val remindPast: String

    // Saving a table or a drawing, or the whole note
    val saveAsPicture: String
    val saveAsPdf: String
    val shareAsPicture: String
    val savePart: String

    /** [savePart] in a word, on a small button. */
    val savePartShort: String
    val saveNote: String
    val saveElsewhere: String
    val downloadsFolder: String
    val saveFolderGone: String
    val savePartFailed: String

    /** Where a file went: "Saved to Downloads/Sheaf". */
    fun savedTo(place: String): String
    /** A drawing's or a table's file, named after its note. */
    fun partOf(part: String, note: String): String
    /** The day on a note: "Tue, Dec 22", with the [year] when it isn't this one. Weekdays 1 (Monday) to 7, months 1 to 12. */
    fun dayChip(weekday: Int, day: Int, month: Int, year: Int?): String
    /** The emoji already chosen, read aloud on its button. */
    fun emojiChosen(emoji: String): String
    /** The reminder on a note, before its day and time. */
    fun reminderAt(time: String): String
}

internal object EnglishLookStrings : LookStrings {
    // Writing by hand over a note
    override val drawOnNote = "Write over the note"
    override val drawOnNoteCanvas = "The note, to write over by hand"
    override val clearInk = "Clear the handwriting"
    override val clearInkQuestion = "Clear everything written over this note? You can undo this."

    // How the note looks
    override val noteLook = "Look"
    override val lookColor = "Colour"
    override val lookColorFolder = "From the folder"
    override val lookColorPlain = "No colour"
    override val lookColorCustom = "Your own colour"
    override val lookColorPicture = "From the picture"
    override val lookHue = "Hue"
    override val lookFont = "Typeface"
    override val fontDefault = "Default"
    override val fontSerif = "Serif"
    override val fontMono = "Mono"
    override val fontHand = "Handwriting"
    override val lookAsInSettings = "As in settings"

    // The day and the emoji
    override val noteDay = "Day and time"
    override val changeDay = "Change the day"
    override val changeTime = "Change the time"
    override val dayMade = "Back to when it was made"
    override val emoji = "Emoji"
    override val addEmoji = "Add an emoji"
    override val removeEmoji = "Remove the emoji"
    override val anyEmoji = "Any emoji from your keyboard"
    override val emojiKinds = listOf("Feelings", "Nature", "Food and drink", "Work and study", "Home and life", "Travel", "Play", "Signs")

    // Options, the lock and the reminder
    override val noteOptions = "Note options"
    override val lockNote = "Lock"
    override val unlockNote = "Remove lock"
    override val noteLocked = "This note is locked"
    override val noteLockedHint = "Open it with this device’s own unlock."
    override val noteLockedElsewhere = "It was locked on another device. This one has no unlock to ask for, so the note stays closed here."
    override val openLocked = "Open"
    override val openLockedReason = "Open the locked note"
    override val lockedNow = "Locked. It asks for this device’s unlock each time, and stays out of search and previews. It isn’t encrypted."
    override val lockNeedsScreenLock = "Set a screen lock on this device first"
    override val contents = "Contents"
    override val remindMe = "Remind me"
    override val remindInAnHour = "In an hour"
    override val remindTonight = "This evening"
    override val remindTomorrow = "Tomorrow morning"
    override val remindNextWeek = "Next week"
    override val remindPick = "Pick a day and time"
    override val removeReminder = "Remove the reminder"
    override val remindersOff = "Allow notifications to get reminders"
    override val remindPast = "That time has passed"

    // Saving a table or a drawing, or the whole note
    override val saveAsPicture = "Save as picture"
    override val saveAsPdf = "Save as PDF"
    override val shareAsPicture = "Share as picture"
    override val savePart = "Save or share"
    override val savePartShort = "Save"
    override val saveNote = "Save"
    override val saveElsewhere = "Save somewhere else"
    override val downloadsFolder = "Downloads/Sheaf"
    override val saveFolderGone = "The save folder can’t be reached. Choose a place for this one."
    override val savePartFailed = "Couldn’t save it"

    override fun savedTo(place: String) = "Saved to $place"
    override fun partOf(part: String, note: String) = "$note, ${part.lowercase()}"
    override fun dayChip(weekday: Int, day: Int, month: Int, year: Int?) = "${EnglishStrings.weekday(weekday).take(3)}, ${EnglishStrings.month(month).take(3)} $day" + if (year == null) "" else ", $year"
    override fun emojiChosen(emoji: String) = "Emoji $emoji, change"
    override fun reminderAt(time: String) = "Reminder: $time"
}

internal object ArabicLookStrings : LookStrings {
    // Writing by hand over a note
    override val drawOnNote = "الكتابة باليد على الملاحظة"
    override val drawOnNoteCanvas = "الملاحظة، للكتابة عليها باليد"
    override val clearInk = "مسح الكتابة باليد"
    override val clearInkQuestion = "أتمسح كل ما كُتب باليد على هذه الملاحظة؟ يمكنك التراجع عن ذلك."

    // How the note looks
    override val noteLook = "المظهر"
    override val lookColor = "اللون"
    override val lookColorFolder = "من المجلد"
    override val lookColorPlain = "بلا لون"
    override val lookColorCustom = "لون من اختيارك"
    override val lookColorPicture = "من الصورة"
    override val lookHue = "درجة اللون"
    override val lookFont = "الخط"
    override val fontDefault = "الافتراضي"
    override val fontSerif = "نسخي"
    override val fontMono = "متساوي العرض"
    override val fontHand = "خط اليد"
    override val lookAsInSettings = "كما في الإعدادات"

    // The day and the emoji
    override val noteDay = "اليوم والوقت"
    override val changeDay = "تغيير اليوم"
    override val changeTime = "تغيير الوقت"
    override val dayMade = "العودة إلى وقت الإنشاء"
    override val emoji = "رمز تعبيري"
    override val addEmoji = "إضافة رمز تعبيري"
    override val removeEmoji = "إزالة الرمز"
    override val anyEmoji = "أي رمز من لوحة المفاتيح"
    override val emojiKinds = listOf("مشاعر", "طبيعة", "طعام وشراب", "عمل ودراسة", "بيت وحياة", "سفر", "لعب وهوايات", "إشارات")

    // Options, the lock and the reminder
    override val noteOptions = "خيارات الملاحظة"
    override val lockNote = "قفل"
    override val unlockNote = "إزالة القفل"
    override val noteLocked = "هذه الملاحظة مقفلة"
    override val noteLockedHint = "افتحها بقفل هذا الجهاز نفسه."
    override val noteLockedElsewhere = "قُفلت على جهاز آخر، ولا يوجد على هذا الجهاز قفل يُطلب، فتبقى الملاحظة مغلقة هنا."
    override val openLocked = "فتح"
    override val openLockedReason = "فتح الملاحظة المقفلة"
    override val lockedNow = "قُفلت. ستطلب قفل الجهاز في كل مرة، ولا تظهر في البحث ولا المعاينات. القفل ليس تشفيرًا."
    override val lockNeedsScreenLock = "عيّن قفلًا لشاشة هذا الجهاز أولًا"
    override val contents = "المحتويات"
    override val remindMe = "ذكّرني"
    override val remindInAnHour = "بعد ساعة"
    override val remindTonight = "هذا المساء"
    override val remindTomorrow = "صباح الغد"
    override val remindNextWeek = "الأسبوع القادم"
    override val remindPick = "اختيار يوم ووقت"
    override val removeReminder = "إزالة التذكير"
    override val remindersOff = "اسمح بالإشعارات لتصلك التذكيرات"
    override val remindPast = "مضى ذلك الوقت"

    // Saving a table or a drawing, or the whole note
    override val saveAsPicture = "حفظ كصورة"
    override val saveAsPdf = "حفظ كملف PDF"
    override val shareAsPicture = "مشاركة كصورة"
    override val savePart = "حفظ أو مشاركة"
    override val savePartShort = "حفظ"
    override val saveNote = "حفظ"
    override val saveElsewhere = "الحفظ في مكان آخر"
    override val downloadsFolder = "Downloads/Sheaf"
    override val saveFolderGone = "تعذّر الوصول إلى مجلد الحفظ. اختر مكانًا لهذا الملف."
    override val savePartFailed = "تعذّر الحفظ"

    override fun savedTo(place: String) = "حُفظ في $place"
    override fun partOf(part: String, note: String) = "$part من $note"
    override fun dayChip(weekday: Int, day: Int, month: Int, year: Int?) = "${ArabicStrings.weekday(weekday)}، $day ${ArabicStrings.month(month)}" + if (year == null) "" else " $year"
    override fun emojiChosen(emoji: String) = "الرمز $emoji، تغيير"
    override fun reminderAt(time: String) = "تذكير: $time"
}
