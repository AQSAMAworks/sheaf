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

    /** The parts of a picture's editor: cutting it, its light, drawing on it. */
    fun pictureTab(tab: Int): String
    val straighten: String
    val turnPicture: String
    val flipPicture: String
    val cropFree: String
    val cropAsItWas: String
    val cropFrame: String
    fun keptPart(width: Int, height: Int): String

    /** Moving the frame left, right, up or down, and making it larger or smaller, from 0. */
    fun cropStep(which: Int): String

    /** Brightness, contrast, colour and warmth, from 0. */
    fun pictureLight(which: Int): String
    fun resetTo(what: String): String

    /** The picture as it first came, on a button. */
    val originalPicture: String
    val originalPictureBack: String
    val leavePictureQuestion: String
    val discardChanges: String
    val keepEditing: String
    val pictureNotEditable: String
    val pictureEditFailed: String
    val coverEdited: String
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
    override fun pictureTab(tab: Int) = listOf("Crop", "Adjust", "Draw")[tab]
    override val straighten = "Straighten"
    override val turnPicture = "Turn right"
    override val flipPicture = "Mirror"
    override val cropFree = "Free"
    override val cropAsItWas = "Original"
    override val cropFrame = "Crop frame"
    override fun keptPart(width: Int, height: Int) = "$width% of the width, $height% of the height"
    override fun cropStep(which: Int) = listOf("Move the frame left", "Move the frame right", "Move the frame up", "Move the frame down", "Larger frame", "Smaller frame")[which]
    override fun pictureLight(which: Int) = listOf("Brightness", "Contrast", "Colour", "Warmth")[which]
    override fun resetTo(what: String) = "Reset: $what"
    override val originalPicture = "Original"
    override val originalPictureBack = "Back to the original"
    override val leavePictureQuestion = "Discard your changes to this picture?"
    override val discardChanges = "Discard"
    override val keepEditing = "Keep editing"
    override val pictureNotEditable = "This picture can't be opened"
    override val pictureEditFailed = "The changes couldn't be saved"
    override val coverEdited = "Cover changed"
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
    override fun pictureTab(tab: Int) = listOf("قص", "تعديل", "رسم")[tab]
    override val straighten = "تعديل الميل"
    override val turnPicture = "تدوير لليمين"
    override val flipPicture = "عكس"
    override val cropFree = "حر"
    override val cropAsItWas = "الأصلي"
    override val cropFrame = "إطار القص"
    override fun keptPart(width: Int, height: Int) = "$width% من العرض و$height% من الارتفاع"
    override fun cropStep(which: Int) = listOf("نقل الإطار لليسار", "نقل الإطار لليمين", "نقل الإطار لأعلى", "نقل الإطار لأسفل", "تكبير الإطار", "تصغير الإطار")[which]
    override fun pictureLight(which: Int) = listOf("السطوع", "التباين", "تشبّع الألوان", "الدفء")[which]
    override fun resetTo(what: String) = "إعادة ضبط: $what"
    override val originalPicture = "الأصل"
    override val originalPictureBack = "الرجوع إلى الصورة الأصلية"
    override val leavePictureQuestion = "تجاهل تعديلاتك على هذه الصورة؟"
    override val discardChanges = "تجاهل"
    override val keepEditing = "متابعة التعديل"
    override val pictureNotEditable = "تعذر فتح هذه الصورة"
    override val pictureEditFailed = "تعذر حفظ التعديلات"
    override val coverEdited = "تم تعديل الغلاف"
}
