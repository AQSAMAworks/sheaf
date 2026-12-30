// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

/** The writing bar and what is chosen for it, and moving lines about. Part of [SheafStrings]. */
interface EditorToolStrings {
    // The bar over the keyboard
    val writingBar: String
    val writingBarAbout: String
    val customiseBar: String
    val writingBarHint: String
    val addToBar: String
    fun removeFromBar(tool: String): String
    val moveLineTool: String

    /** Brings back the bar at the top, which went out of the way of what is being written. */
    val showTopBar: String

    // The grip beside a line
    val gripSide: String
    val gripSideHint: String
    val gripLineEnd: String
    val gripRight: String
    val gripLeft: String

    // Several lines at once
    val selectBlock: String
    fun andMoreLines(count: Int): String
    val moveSelection: String
}

internal object EnglishEditorToolStrings : EditorToolStrings {
    override val writingBar = "Writing toolbar"
    override val writingBarAbout = "The buttons over the keyboard, and their order"
    override val customiseBar = "Customise the toolbar"
    override val writingBarHint = "The tools above the keyboard. Drag them into the order you like, and slide the bar to see the rest."
    override val addToBar = "Add to the toolbar"
    override fun removeFromBar(tool: String) = "Remove $tool"
    override val moveLineTool = "Move the line"
    override val showTopBar = "Show the top bar"
    override val gripSide = "Handle for moving a line"
    override val gripSideHint = "Hold it and drag the line up or down. Automatic puts it where the line ends."
    override val gripLineEnd = "Automatic"
    override val gripRight = "Right"
    override val gripLeft = "Left"
    override val selectBlock = "Select"
    override fun andMoreLines(count: Int) = "+$count more"
    override val moveSelection = "Move the selection"
}

internal object ArabicEditorToolStrings : EditorToolStrings {
    override val writingBar = "شريط أدوات الكتابة"
    override val writingBarAbout = "الأزرار فوق لوحة المفاتيح وترتيبها"
    override val customiseBar = "تخصيص شريط الأدوات"
    override val writingBarHint = "الأدوات فوق لوحة المفاتيح. اسحبها لترتيبها كما تحب، ومرّر الشريط لرؤية الباقي."
    override val addToBar = "أضف إلى الشريط"
    override fun removeFromBar(tool: String) = "إزالة $tool"
    override val moveLineTool = "تحريك السطر"
    override val showTopBar = "إظهار الشريط العلوي"
    override val gripSide = "مقبض نقل السطر"
    override val gripSideHint = "اضغط عليه واسحب السطر إلى أعلى أو أسفل. التلقائي يضعه حيث ينتهي السطر."
    override val gripLineEnd = "تلقائي"
    override val gripRight = "اليمين"
    override val gripLeft = "اليسار"
    override val selectBlock = "تحديد"
    override fun andMoreLines(count: Int) = when (arabicPlural(count.toLong())) {
        ArabicPlural.One -> "وسطر آخر"
        ArabicPlural.Two -> "وسطران آخران"
        ArabicPlural.Few -> "و$count أسطر أخرى"
        ArabicPlural.Other -> "و$count سطر آخر"
        else -> "و$count سطرًا آخر"
    }
    override val moveSelection = "تحريك المحدد"
}
