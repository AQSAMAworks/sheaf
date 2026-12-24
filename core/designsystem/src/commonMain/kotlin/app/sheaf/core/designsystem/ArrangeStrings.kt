// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import app.sheaf.core.model.SidebarItem

/** Putting things where someone wants them: the parts of the drawer, and the notes of a list. Part of [SheafStrings]. */
interface ArrangeStrings {
    // The drawer
    val editSidebar: String
    val sidebar: String
    val sidebarHint: String

    /** Beside the one part that can't be hidden. */
    val alwaysShown: String

    /** Undoes every change to the drawer's order. */
    val putBack: String

    /** What is on one part's line besides its name, where there is something to say. */
    fun sidebarItemHint(item: SidebarItem): String?
    fun hiddenParts(count: Int): String
    val nothingHidden: String

    /** Closes the day opened in the drawer's week. */
    val foldDay: String

    // Notes in someone's own order
    val sortManual: String
    val byHand: String
    val arrangeNotes: String
    val arrangeNotesHint: String
    val moveToTop: String
    val moveToBottom: String

    /** Said once the list is in someone's own order. */
    val arranged: String

    /** Said once a note carried to another place put a list in someone's own order that was in another one. */
    val nowInYourOrder: String

    /** Said once a note was carried to another place in a list that was in someone's own order already. */
    val noteMoved: String
}

internal object EnglishArrangeStrings : ArrangeStrings {
    override val editSidebar = "Edit sidebar"
    override val sidebar = "Sidebar"
    override val sidebarHint = "Drag to reorder, and turn off what you don’t need. Nothing is deleted. Settings and Trash stay at the bottom."
    override val alwaysShown = "Always shown"
    override val putBack = "Back to the original"
    override fun sidebarItemHint(item: SidebarItem) = when (item) {
        SidebarItem.Folders -> "Hold one to move it"
        SidebarItem.Pictures -> "With the first picture"
        SidebarItem.Unfiled -> "With the first folder"
        else -> null
    }
    override fun hiddenParts(count: Int) = "$count hidden"
    override val nothingHidden = "Everything shown"
    override val foldDay = "Fold the day away"

    override val sortManual = "My order"
    override val byHand = "in your order"
    override val arrangeNotes = "Arrange"
    override val arrangeNotesHint = "Drag a note to where you want it"
    override val moveToTop = "Move to the top"
    override val moveToBottom = "Move to the bottom"
    override val arranged = "Your order is kept on this device"
    override val nowInYourOrder = "Now in your own order"
    override val noteMoved = "Note moved"
}

internal object ArabicArrangeStrings : ArrangeStrings {
    override val editSidebar = "تعديل الشريط الجانبي"
    override val sidebar = "الشريط الجانبي"
    override val sidebarHint = "اسحب لتغيير الترتيب، وأوقف ما لا تحتاجه. لا يُحذف شيء. تبقى الإعدادات والمحذوفات في الأسفل."
    override val alwaysShown = "ظاهر دائمًا"
    override val putBack = "إعادة الترتيب الأصلي"
    override fun sidebarItemHint(item: SidebarItem) = when (item) {
        SidebarItem.Folders -> "يُرتّب بالضغط المطوّل"
        SidebarItem.Pictures -> "تظهر مع أول صورة"
        SidebarItem.Unfiled -> "تظهر مع أول مجلد"
        else -> null
    }
    override fun hiddenParts(count: Int) = when (arabicPlural(count.toLong())) {
        ArabicPlural.Zero -> nothingHidden
        ArabicPlural.One -> "عنصر واحد مخفي"
        ArabicPlural.Two -> "عنصران مخفيان"
        ArabicPlural.Few -> "$count عناصر مخفية"
        else -> "$count عنصرًا مخفيًا"
    }
    override val nothingHidden = "كل العناصر ظاهرة"
    override val foldDay = "طي اليوم"

    override val sortManual = "ترتيبي"
    override val byHand = "بترتيبك"
    override val arrangeNotes = "ترتيب"
    override val arrangeNotesHint = "اسحب الملاحظة إلى المكان الذي تريده"
    override val moveToTop = "نقل إلى الأعلى"
    override val moveToBottom = "نقل إلى الأسفل"
    override val arranged = "يُحفظ ترتيبك على هذا الجهاز"
    override val nowInYourOrder = "صارت القائمة بترتيبك"
    override val noteMoved = "نُقلت الملاحظة"
}
