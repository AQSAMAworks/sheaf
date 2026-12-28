// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

/** The writing bar and what is chosen for it, and moving lines about. Part of [SheafStrings]. */
interface EditorToolStrings {
    // The bar over the keyboard
    val writingBar: String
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
    override val customiseBar = "Customise the toolbar"
    override val writingBarHint = "Put your tools in the order you like. When they don’t all fit, the bar slides."
    override val addToBar = "Add to the toolbar"
    override fun removeFromBar(tool: String) = "Remove $tool"
    override val moveLineTool = "Move the line"
    override val showTopBar = "Show the top bar"
    override val gripSide = "Line handle"
    override val gripSideHint = "The grip that moves a line. At its end, it’s on the left of Arabic and on the right of English"
    override val gripLineEnd = "Line’s end"
    override val gripRight = "Right"
    override val gripLeft = "Left"
    override val selectBlock = "Select"
    override fun andMoreLines(count: Int) = "+$count more"
    override val moveSelection = "Move the selection"
}

internal object ArabicEditorToolStrings : EditorToolStrings {
    override val writingBar = "شريط أدوات الكتابة"
    override val customiseBar = "تخصيص شريط الأدوات"
    override val writingBarHint = "اسحب الأدوات لترتيبها. إذا لم تتسع كلها، مرّر الشريط لرؤية الباقي."
    override val addToBar = "أضف إلى الشريط"
    override fun removeFromBar(tool: String) = "إزالة $tool"
    override val moveLineTool = "تحريك السطر"
    override val showTopBar = "إظهار الشريط العلوي"
    override val gripSide = "مقبض السطر"
    override val gripSideHint = "اسحبه لنقل السطر. عند اختيار «نهاية السطر» يظهر يسار النص العربي ويمين النص الإنجليزي."
    override val gripLineEnd = "نهاية السطر"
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
