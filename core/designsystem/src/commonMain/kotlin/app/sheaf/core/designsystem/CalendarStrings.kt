// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

/** The calendar and what lists show of a note's look. Part of [SheafStrings]. Weekdays 1 (Monday) to 7, months 1 to 12. */
interface CalendarStrings {
    /** The view of the library by day. */
    val calendar: String

    /** "December 2026", over the calendar's days. */
    fun calendarMonth(month: Int, year: Int): String

    /** A month alone, on the page that offers all twelve. */
    fun monthName(month: Int): String

    /** "Monday, December 21", with the year unless it is null (this year). */
    fun calendarDay(weekday: Int, day: Int, month: Int, year: Int?): String

    /** A day or a month and what it holds, read aloud: "Monday, December 21, 3 notes". */
    fun calendarHolds(name: String, notes: String, today: Boolean): String
    val previousMonth: String
    val nextMonth: String
    val previousYear: String
    val nextYear: String

    /** Opens the months of the year, from the month's name; and what it says once they are open. */
    val chooseMonth: String
    val backToDays: String

    /** Goes to today in the calendar. */
    val goToToday: String
    val newNoteOnDay: String
    val nothingThisMonth: String

    /** The calendar's tile in the drawer: how many notes today holds. */
    fun notesToday(count: Int): String

    /** Opens the calendar from the drawer's week. */
    val openCalendar: String

    /** Over today's notes and the ones dated after it, in the dock's card. */
    val todayAndNext: String

    /** In place of a locked note's text in a list. */
    val lockedPreview: String

    /** Why the device's unlock is asked for before every note is exported. */
    val unlockToExport: String

    /** An export on a device with no unlock to ask for, which leaves the locked notes out. */
    fun exportedWithoutLocked(count: Int, locked: Int): String

    /** Several to-dos ticked or unticked in one slide, with Undo. */
    fun tickedCount(count: Int): String
    fun untickedCount(count: Int): String
}

private val ENGLISH_MONTHS = listOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December",
)
private val ENGLISH_WEEKDAYS = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

internal object EnglishCalendarStrings : CalendarStrings {
    override val calendar = "Calendar"
    override fun calendarMonth(month: Int, year: Int) = "${monthName(month)} $year"
    override fun monthName(month: Int) = ENGLISH_MONTHS[month - 1]
    override fun calendarDay(weekday: Int, day: Int, month: Int, year: Int?) =
        "${ENGLISH_WEEKDAYS[weekday - 1]}, ${monthName(month)} $day" + if (year == null) "" else ", $year"
    override fun calendarHolds(name: String, notes: String, today: Boolean) = if (today) "Today, $name, $notes" else "$name, $notes"
    override val previousMonth = "Previous month"
    override val nextMonth = "Next month"
    override val previousYear = "Previous year"
    override val nextYear = "Next year"
    override val chooseMonth = "Choose a month"
    override val backToDays = "Back to the days"
    override val goToToday = "Today"
    override val newNoteOnDay = "New note on this day"
    override val nothingThisMonth = "Nothing this month"
    override fun notesToday(count: Int) = if (count == 0) "Nothing today yet" else "$count today"
    override val openCalendar = "Open calendar"
    override val todayAndNext = "Today and next"
    override val lockedPreview = "Locked"
    override val unlockToExport = "Unlock to export your locked notes"
    override fun exportedWithoutLocked(count: Int, locked: Int) =
        (if (count == 1) "Exported 1 note" else "Exported $count notes") +
            (if (locked == 1) ". 1 locked note was left out: this device has no screen lock" else ". $locked locked notes were left out: this device has no screen lock")
    override fun tickedCount(count: Int) = "$count done"
    override fun untickedCount(count: Int) = "$count to do again"
}

/** The month names used in Iraq and the Levant. */
private val ARABIC_MONTHS = listOf(
    "كانون الثاني", "شباط", "آذار", "نيسان", "أيار", "حزيران",
    "تموز", "آب", "أيلول", "تشرين الأول", "تشرين الثاني", "كانون الأول",
)
private val ARABIC_WEEKDAYS = listOf("الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد")

internal object ArabicCalendarStrings : CalendarStrings {
    override val calendar = "التقويم"
    override fun calendarMonth(month: Int, year: Int) = "${monthName(month)} $year"
    override fun monthName(month: Int) = ARABIC_MONTHS[month - 1]
    override fun calendarDay(weekday: Int, day: Int, month: Int, year: Int?) =
        "${ARABIC_WEEKDAYS[weekday - 1]}، $day ${monthName(month)}" + if (year == null) "" else " $year"
    override fun calendarHolds(name: String, notes: String, today: Boolean) = if (today) "اليوم، $name، $notes" else "$name، $notes"
    override val previousMonth = "الشهر السابق"
    override val nextMonth = "الشهر التالي"
    override val previousYear = "السنة السابقة"
    override val nextYear = "السنة التالية"
    override val chooseMonth = "اختيار الشهر"
    override val backToDays = "العودة إلى الأيام"
    override val goToToday = "اليوم"
    override val newNoteOnDay = "ملاحظة جديدة في هذا اليوم"
    override val nothingThisMonth = "لا شيء في هذا الشهر"
    override fun notesToday(count: Int) = when (arabicPlural(count.toLong())) {
        ArabicPlural.Zero -> "لا شيء اليوم بعد"
        ArabicPlural.One -> "ملاحظة اليوم"
        ArabicPlural.Two -> "ملاحظتان اليوم"
        ArabicPlural.Few -> "$count ملاحظات اليوم"
        ArabicPlural.Many, ArabicPlural.Other -> "$count ملاحظة اليوم"
    }
    override val openCalendar = "فتح التقويم"
    override val todayAndNext = "اليوم وما بعده"
    override val lockedPreview = "مقفلة"
    override val unlockToExport = "افتح القفل لتصدير ملاحظاتك المقفلة"
    override fun exportedWithoutLocked(count: Int, locked: Int): String {
        val exported = when (arabicPlural(count.toLong())) {
            ArabicPlural.Zero -> "لم تُصدَّر أي ملاحظة"
            ArabicPlural.One -> "صُدّرت ملاحظة واحدة"
            ArabicPlural.Two -> "صُدّرت ملاحظتان"
            ArabicPlural.Few -> "صُدّرت $count ملاحظات"
            ArabicPlural.Many, ArabicPlural.Other -> "صُدّرت $count ملاحظة"
        }
        val left = when (arabicPlural(locked.toLong())) {
            ArabicPlural.Zero, ArabicPlural.One -> "واستُثنيت ملاحظة مقفلة"
            ArabicPlural.Two -> "واستُثنيت ملاحظتان مقفلتان"
            ArabicPlural.Few -> "واستُثنيت $locked ملاحظات مقفلة"
            ArabicPlural.Many, ArabicPlural.Other -> "واستُثنيت $locked ملاحظة مقفلة"
        }
        return "$exported، $left لأن الجهاز بلا قفل شاشة"
    }
    override fun tickedCount(count: Int) = when (arabicPlural(count.toLong())) {
        ArabicPlural.Zero, ArabicPlural.One -> "أُنجزت مهمة"
        ArabicPlural.Two -> "أُنجزت مهمتان"
        ArabicPlural.Few -> "أُنجزت $count مهام"
        ArabicPlural.Many, ArabicPlural.Other -> "أُنجزت $count مهمة"
    }
    override fun untickedCount(count: Int) = when (arabicPlural(count.toLong())) {
        ArabicPlural.Zero, ArabicPlural.One -> "أُعيدت مهمة"
        ArabicPlural.Two -> "أُعيدت مهمتان"
        ArabicPlural.Few -> "أُعيدت $count مهام"
        ArabicPlural.Many, ArabicPlural.Other -> "أُعيدت $count مهمة"
    }
}
