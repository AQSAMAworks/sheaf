// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

/** Backing notes up into a file, and taking them back. Part of [SheafStrings]. */
interface BackupStrings {
    val groupBackup: String
    val backUpEllipsis: String
    val restoreBackupEllipsis: String
    val restoreBackupHint: String
    val backUpFolderEllipsis: String

    /** When everything was last backed up; [time] is a date or a time of day, or null when it never was. */
    fun lastBackup(time: String?): String

    // On the row of the page that has the backups, in the settings' list of pages
    val noBackupYet: String
    fun changedSince(count: Int): String
    val autoBackupFailed: String

    // Backups that Sheaf makes by itself
    val groupAutoBackup: String
    val backupEvery: String
    val backupNever: String
    val backupDaily: String
    val backupWeekly: String
    val backupMonthly: String
    val backupAt: String

    /** Also after so many changes, whatever the clock says. */
    val backupAfter: String
    val backupAfterOff: String
    fun backupAfterCount(count: Int): String
    val backupFolder: String

    /** The device's own place for them. */
    val backupOwnFolder: String
    val backupKeep: String
    val backupKeepAll: String
    fun backupKeepCount(count: Int): String
    val autoBackupAbout: String

    /** What is in the open: the files aren't encrypted. */
    val autoBackupOpen: String
    fun autoBackupLocked(count: Int): String
    val autoBackupFailedHint: String

    /** When the next one is due, if there is anything new by then. */
    fun nextBackup(day: String, time: String): String
    val backUpNow: String

    // Making one
    val backUp: String
    val backUpAbout: String
    val everything: String
    val saveBackup: String
    val makingBackup: String

    /** What is in a backup: "48 notes, 6 folders, 12 attachments, 3.4 MB", leaving out what there is none of. */
    fun backupHolds(notes: Int, folders: Int, attachments: Int, bytes: Long = 0): String
    fun lockedGoAlong(count: Int): String
    fun lockedStayOut(count: Int): String
    fun backedUp(notes: Int): String
    val backupFailed: String

    // Taking one back
    val restoreBackup: String
    val restoreMarkdown: String
    val restoreAction: String
    val restoringBackup: String

    /** [day] is a date in words. */
    fun backupMade(day: String): String
    fun backupOfFolder(name: String): String

    /** How many of a backup's [notes] aren't here. */
    fun backupBrings(coming: Int, notes: Int): String
    val restoreMarkdownBrings: String
    val restoreKeeps: String
    fun restored(back: Int, merged: Int, failed: Int): String
    val notABackup: String
    val newerBackup: String
}

/** "820 KB", "3.4 MB". */
internal fun size(bytes: Long, kilo: String, mega: String): String {
    val tenths = (bytes * 10 + 524_288) / 1_048_576
    return when {
        bytes < 1_000_000 -> "${(bytes / 1024).coerceAtLeast(1)} $kilo"
        tenths < 100 && tenths % 10 != 0L -> "${tenths / 10}.${tenths % 10} $mega"
        else -> "${(tenths + 5) / 10} $mega"
    }
}

internal object EnglishBackupStrings : BackupStrings {
    override val groupBackup = "Backup"
    override val backUpEllipsis = "Back up…"
    override val restoreBackupEllipsis = "Restore…"
    override val restoreBackupHint = "From a Sheaf backup, or a ZIP of Markdown files"
    override val backUpFolderEllipsis = "Back up folder…"
    override fun lastBackup(time: String?) = if (time == null) "Everything or one folder, as a ZIP you can restore" else "Last backup: $time"

    override val noBackupYet = "No backup yet"
    override fun changedSince(count: Int) = if (count == 1) "1 note changed since the last backup" else "$count notes changed since the last backup"
    override val autoBackupFailed = "The last automatic backup didn’t work"

    override val groupAutoBackup = "Automatic backup"
    override val backupEvery = "On a schedule"
    override val backupNever = "Off"
    override val backupDaily = "Every day"
    override val backupWeekly = "Every week"
    override val backupMonthly = "Every month"
    override val backupAt = "Time"
    override val backupAfter = "After changes"
    override val backupAfterOff = "Off"
    override fun backupAfterCount(count: Int) = if (count == 1) "Once 1 note has changed" else "Once $count notes have changed"
    override val backupFolder = "Where copies go"
    override val backupOwnFolder = "Downloads, in Sheaf/Backups"
    override val backupKeep = "Copies to keep"
    override val backupKeepAll = "Every backup"
    override fun backupKeepCount(count: Int) = if (count == 1) "The newest one" else "The newest $count"
    override val autoBackupAbout = "Sheaf can back up by itself: at a set time, once enough notes have changed, or whichever comes first."
    override val autoBackupOpen = "A backup is made only when something is new. The files aren’t encrypted, so anyone who can open them can read your notes."
    override fun autoBackupLocked(count: Int) =
        if (count == 1) "1 locked note stays out, since nobody is there to unlock it." else "$count locked notes stay out, since nobody is there to unlock them."
    override val autoBackupFailedHint = "The last automatic backup couldn’t be saved. Check that the folder is still there and has room; Sheaf tries again by itself."
    override fun nextBackup(day: String, time: String) = "Next backup: $day, $time."
    override val backUpNow = "Try again now"

    override val backUp = "Back up"
    override val backUpAbout = "One ZIP with the notes, their pictures and folders. Sheaf brings them back just as they were, and the Markdown copy inside opens in any app. The trash stays out."
    override val everything = "Everything"
    override val saveBackup = "Save ZIP"
    override val makingBackup = "Making the backup…"
    override fun backupHolds(notes: Int, folders: Int, attachments: Int, bytes: Long) = listOfNotNull(
        if (notes == 1) "1 note" else "$notes notes",
        if (folders == 0) null else if (folders == 1) "1 folder" else "$folders folders",
        if (attachments == 0) null else if (attachments == 1) "1 attachment" else "$attachments attachments",
        if (bytes == 0L) null else size(bytes, "KB", "MB"),
    ).joinToString(", ")
    override fun lockedGoAlong(count: Int) = if (count == 1) "1 locked note goes along once you unlock" else "$count locked notes go along once you unlock"
    override fun lockedStayOut(count: Int) =
        if (count == 1) "1 locked note stays out, because this device has no screen lock" else "$count locked notes stay out, because this device has no screen lock"
    override fun backedUp(notes: Int) = if (notes == 1) "Backed up 1 note" else "Backed up $notes notes"
    override val backupFailed = "The backup couldn’t be saved"

    override val restoreBackup = "Restore this backup?"
    override val restoreMarkdown = "Bring in these notes?"
    override val restoreAction = "Restore"
    override val restoringBackup = "Restoring…"
    override fun backupMade(day: String) = "Made on $day"
    override fun backupOfFolder(name: String) = "Of the folder “$name”"
    override fun backupBrings(coming: Int, notes: Int) = when {
        coming == 0 -> "All of these are here already"
        coming == notes -> if (notes == 1) "It isn’t here now, and will come back" else "None of them is here now, and all will come back"
        coming == 1 -> "1 of them isn’t here now, and will come back"
        else -> "$coming of them aren’t here now, and will come back"
    }
    override val restoreMarkdownBrings = "Each Markdown file becomes a note, in the folders of the ZIP"
    override val restoreKeeps = "What you have stays as it is: nothing is deleted or replaced."
    override fun restored(back: Int, merged: Int, failed: Int) = listOfNotNull(
        when {
            back == 1 -> "1 note came back"
            back > 1 -> "$back notes came back"
            merged == 0 && failed == 0 -> "Everything was here already"
            else -> null
        },
        if (merged == 0) null else if (merged == 1) "1 note was completed" else "$merged notes were completed",
        if (failed == 0) null else if (failed == 1) "1 note couldn’t be read" else "$failed notes couldn’t be read",
    ).joinToString(". ")
    override val notABackup = "Sheaf can’t read a backup in that file"
    override val newerBackup = "That backup is from a newer Sheaf. Update the app here to restore it."
}

internal object ArabicBackupStrings : BackupStrings {
    private fun notes(count: Int) = ArabicStrings.noteCount(count)

    /** The count after a preposition or a noun, where two takes its other form. */
    private fun ofNotes(count: Int) = if (arabicPlural(count.toLong()) == ArabicPlural.Two) "ملاحظتين" else notes(count)
    private fun folders(count: Int) = when (arabicPlural(count.toLong())) {
        ArabicPlural.One -> "مجلد واحد"
        ArabicPlural.Two -> "مجلدان"
        ArabicPlural.Few -> "$count مجلدات"
        ArabicPlural.Many -> "$count مجلدًا"
        else -> "$count مجلد"
    }
    private fun attachments(count: Int) = when (arabicPlural(count.toLong())) {
        ArabicPlural.One -> "مرفق واحد"
        ArabicPlural.Two -> "مرفقان"
        ArabicPlural.Few -> "$count مرفقات"
        ArabicPlural.Many -> "$count مرفقًا"
        else -> "$count مرفق"
    }
    private fun locked(count: Int) = when (arabicPlural(count.toLong())) {
        ArabicPlural.One -> "ملاحظة مقفلة"
        ArabicPlural.Two -> "ملاحظتان مقفلتان"
        ArabicPlural.Few -> "$count ملاحظات مقفلة"
        else -> "$count ملاحظة مقفلة"
    }

    override val groupBackup = "النسخ الاحتياطي"
    override val backUpEllipsis = "إنشاء نسخة احتياطية…"
    override val restoreBackupEllipsis = "استعادة نسخة…"
    override val restoreBackupHint = "من نسخة احتياطية أنشأها Sheaf، أو من ملف ZIP يحتوي على ملفات Markdown"
    override val backUpFolderEllipsis = "نسخة احتياطية للمجلد…"
    override fun lastBackup(time: String?) = if (time == null) "كل شيء أو مجلد واحد، في ملف ZIP يمكن استعادته" else "آخر نسخة: $time"

    override val noBackupYet = "لا نسخة احتياطية بعد"
    override fun changedSince(count: Int) = "تغيّرت ${notes(count)} منذ آخر نسخة"
    override val autoBackupFailed = "لم تُحفظ آخر نسخة تلقائية"

    override val groupAutoBackup = "النسخ التلقائي"
    override val backupEvery = "في موعد محدد"
    override val backupNever = "متوقف"
    override val backupDaily = "كل يوم"
    override val backupWeekly = "كل أسبوع"
    override val backupMonthly = "كل شهر"
    override val backupAt = "الوقت"
    override val backupAfter = "عند كثرة التغييرات"
    override val backupAfterOff = "متوقف"
    override fun backupAfterCount(count: Int) = "بعد تغيّر ${ofNotes(count)}"
    override val backupFolder = "مكان النسخ"
    override val backupOwnFolder = "التنزيلات، في Sheaf/Backups"
    override val backupKeep = "عدد النسخ المحفوظة"
    override val backupKeepAll = "كل النسخ"
    override fun backupKeepCount(count: Int) = when (arabicPlural(count.toLong())) {
        ArabicPlural.One -> "أحدث نسخة"
        ArabicPlural.Two -> "أحدث نسختين"
        ArabicPlural.Few -> "أحدث $count نسخ"
        else -> "أحدث $count نسخة"
    }
    override val autoBackupAbout = "ينشئ Sheaf النسخ الاحتياطية تلقائيًا: في موعد تحدده، أو بعد أن يتغير عدد من الملاحظات، أيهما أسبق."
    override val autoBackupOpen = "لا تُنشأ نسخة إلا إذا استجدّ شيء. الملفات غير مشفّرة، فمن يستطيع فتحها يستطيع قراءة ملاحظاتك."
    override fun autoBackupLocked(count: Int) =
        "لا تشمل ${if (arabicPlural(count.toLong()) == ArabicPlural.Two) "ملاحظتين مقفلتين" else locked(count)}، إذ لا أحد حاضر لفتح القفل."
    override val autoBackupFailedHint = "تعذّر حفظ آخر نسخة تلقائية. تأكد أن المجلد موجود وفيه متسع، وسيعيد Sheaf المحاولة وحده."
    override fun nextBackup(day: String, time: String) = "النسخة القادمة: $day، $time."
    override val backUpNow = "حاول الآن"

    override val backUp = "نسخة احتياطية"
    override val backUpAbout = "ملف ZIP واحد فيه الملاحظات وصورها ومجلداتها. يعيدها Sheaf كما كانت تمامًا، وفيه نسخة Markdown يفتحها أي تطبيق. لا يشمل سلة المهملات."
    override val everything = "كل شيء"
    override val saveBackup = "حفظ ملف ZIP"
    override val makingBackup = "جارٍ إنشاء النسخة…"
    override fun backupHolds(notes: Int, folders: Int, attachments: Int, bytes: Long) = listOfNotNull(
        notes(notes),
        if (folders == 0) null else folders(folders),
        if (attachments == 0) null else attachments(attachments),
        if (bytes == 0L) null else size(bytes, "ك.ب", "م.ب"),
    ).joinToString("، ")
    override fun lockedGoAlong(count: Int) = "معها ${locked(count)}، بعد فتح القفل"
    override fun lockedStayOut(count: Int) = "لا تشمل ${if (arabicPlural(count.toLong()) == ArabicPlural.Two) "ملاحظتين مقفلتين" else locked(count)}، لأن الجهاز بلا قفل شاشة"
    override fun backedUp(notes: Int) = "حُفظت النسخة: ${notes(notes)}"
    override val backupFailed = "تعذّر حفظ النسخة الاحتياطية"

    override val restoreBackup = "استعادة هذه النسخة؟"
    override val restoreMarkdown = "إضافة هذه الملاحظات؟"
    override val restoreAction = "استعادة"
    override val restoringBackup = "جارٍ الاستعادة…"
    override fun backupMade(day: String) = "أُنشئت يوم $day"
    override fun backupOfFolder(name: String) = "للمجلد «$name»"
    override fun backupBrings(coming: Int, notes: Int) = when (coming) {
        0 -> "كلها موجودة هنا أصلًا"
        notes -> if (notes == 1) "ليست هنا الآن، وستعود" else "ليست هنا الآن، وستعود كلها"
        else -> "غير موجود هنا وسيعود: ${notes(coming)}"
    }
    override val restoreMarkdownBrings = "يصبح كل ملف Markdown ملاحظة، في مجلدات ملف ZIP نفسها"
    override val restoreKeeps = "ما لديك يبقى كما هو: لا يُحذف شيء ولا يُستبدل."
    override fun restored(back: Int, merged: Int, failed: Int) = listOfNotNull(
        when {
            back > 0 -> "عادت ${notes(back)}"
            merged == 0 && failed == 0 -> "كل ما في النسخة موجود هنا أصلًا"
            else -> null
        },
        if (merged == 0) null else "اكتمل ما نقص من ${ofNotes(merged)}",
        if (failed == 0) null else "تعذّرت قراءة ${ofNotes(failed)}",
    ).joinToString(". ")
    override val notABackup = "لم يجد Sheaf نسخة احتياطية في هذا الملف"
    override val newerBackup = "هذه النسخة من إصدار أحدث من Sheaf. حدّث التطبيق هنا لاستعادتها."
}
