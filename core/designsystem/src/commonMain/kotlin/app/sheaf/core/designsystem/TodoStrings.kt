// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

/** To-dos: when they were done, and ticking them from a list. Part of [SheafStrings]. */
interface TodoStrings {
    /** Under a ticked to-do. [day] is null for today, and [yesterday] is a day of its own; [time] is as the clock is set. */
    fun doneOn(day: String?, yesterday: Boolean, time: String): String

    /** What a tap on that line does. */
    val changeDoneDate: String

    // Its menu
    val doneDateTitle: String

    /** Beside the date it was ticked first or last, when it was ticked more than once. */
    val firstTick: String
    val lastTick: String
    val anotherDate: String
    val noDoneDate: String

    /** The folded list of what is done, on a card of the To-dos page. */
    fun doneCount(count: Int): String

    // Settings
    val todosInLists: String
    val todosInListsHint: String
    val doneDates: String
    val doneDatesHint: String
}

internal object EnglishTodoStrings : TodoStrings {
    override fun doneOn(day: String?, yesterday: Boolean, time: String) = "Done " + (if (yesterday) "yesterday" else day ?: "today") + ", " + time
    override val changeDoneDate = "Change when it was done"
    override val doneDateTitle = "Done on"
    override val firstTick = "First tick"
    override val lastTick = "Last tick"
    override val anotherDate = "Another date…"
    override val noDoneDate = "No date"
    override fun doneCount(count: Int) = "$count done"
    override val todosInLists = "Tick to-dos in the list"
    override val todosInListsHint = "A note’s next to-dos show under its title, ready to tick"
    override val doneDates = "Show when a to-do was done"
    override val doneDatesHint = "The date stands under it. Tap it to choose another"
}

internal object ArabicTodoStrings : TodoStrings {
    override fun doneOn(day: String?, yesterday: Boolean, time: String) = "أُنجزت " + (if (yesterday) "أمس" else day ?: "اليوم") + "، " + time
    override val changeDoneDate = "تغيير وقت الإنجاز"
    override val doneDateTitle = "أُنجزت في"
    override val firstTick = "أول مرة"
    override val lastTick = "آخر مرة"
    override val anotherDate = "تاريخ آخر…"
    override val noDoneDate = "بلا تاريخ"
    override fun doneCount(count: Int) = when (arabicPlural(count.toLong())) {
        ArabicPlural.Zero -> "لا مهام منجزة"
        ArabicPlural.One -> "مهمة واحدة منجزة"
        ArabicPlural.Two -> "مهمتان منجزتان"
        ArabicPlural.Few -> "$count مهام منجزة"
        else -> "$count مهمة منجزة"
    }
    override val todosInLists = "إنجاز المهام من القائمة"
    override val todosInListsHint = "تظهر المهام التالية تحت عنوان الملاحظة جاهزة للإنجاز"
    override val doneDates = "إظهار تاريخ إنجاز المهمة"
    override val doneDatesHint = "يظهر التاريخ تحتها، والضغط عليه يتيح اختيار غيره"
}
