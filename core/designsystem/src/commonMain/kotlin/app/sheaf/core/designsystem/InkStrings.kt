// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import app.sheaf.core.model.InkFill

/** The words of the canvas's tools, and of what can be done with a picture itself. */
interface InkStrings {
    /** The tool that chooses what is drawn, to move and change it. */
    val inkSelect: String
    val inkText: String
    val shapes: String
    val shapeRectangle: String
    val shapeEllipse: String
    val shapeDiamond: String
    val shapeArrow: String
    val shapeLine: String

    /** The button that shows and hides the colours and widths. */
    val inkStyle: String
    val dashedLine: String
    fun inkFill(fill: InkFill): String
    val toFront: String
    val toBack: String
}

object EnglishInkStrings : InkStrings {
    override val inkSelect = "Select and move"
    override val inkText = "Text"
    override val shapes = "Shapes"
    override val shapeRectangle = "Rectangle"
    override val shapeEllipse = "Ellipse"
    override val shapeDiamond = "Diamond"
    override val shapeArrow = "Arrow"
    override val shapeLine = "Line"
    override val inkStyle = "Colour and width"
    override val dashedLine = "Dashed line"
    override fun inkFill(fill: InkFill) = when (fill) {
        InkFill.None -> "No fill"
        InkFill.Tint -> "Light fill"
        InkFill.Paper -> "Paper fill"
        InkFill.Solid -> "Solid fill"
    }
    override val toFront = "Bring to front"
    override val toBack = "Send to back"
}

object ArabicInkStrings : InkStrings {
    override val inkSelect = "تحديد وتحريك"
    override val inkText = "نص"
    override val shapes = "أشكال"
    override val shapeRectangle = "مستطيل"
    override val shapeEllipse = "دائرة"
    override val shapeDiamond = "معين"
    override val shapeArrow = "سهم"
    override val shapeLine = "خط"
    override val inkStyle = "اللون والسماكة"
    override val dashedLine = "خط متقطع"
    override fun inkFill(fill: InkFill) = when (fill) {
        InkFill.None -> "بلا تعبئة"
        InkFill.Tint -> "تعبئة خفيفة"
        InkFill.Paper -> "تعبئة بلون الورقة"
        InkFill.Solid -> "تعبئة كاملة"
    }
    override val toFront = "إلى الأمام"
    override val toBack = "إلى الخلف"
}
