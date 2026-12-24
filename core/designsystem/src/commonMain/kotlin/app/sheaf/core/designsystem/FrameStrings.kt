// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import app.sheaf.core.designsystem.frames.FramePart
import app.sheaf.core.designsystem.frames.FramePlace

/** How smoothly the app moves: the gauge, the test and what it found. Part of [SheafStrings]. */
interface FrameStrings {
    val pageSmoothness: String
    val groupMeasure: String
    val fullRate: String

    /** [fastest] is how many times a second the display can change. */
    fun fullRateHint(fastest: Int): String
    val frameMeter: String
    val frameMeterHint: String
    val testSmoothness: String
    val testSmoothnessHint: String

    // While the test runs
    val testingSmoothness: String
    val tapToStop: String

    // What it found
    val lastTest: String

    /** Beside the large number: "of 120 frames a second". */
    fun ofFrames(fastest: Int): String
    val movesSmoothly: String
    val movesSmoothlyHint: String
    val movesHeldBack: String
    val movesHeldBackHint: String
    val movesUnevenly: String
    val movesUnevenlyHint: String
    val movedTooLittle: String
    val movedTooLittleHint: String

    /** What a late frame spent its time on, as the end of the verdict. */
    fun causeOf(part: FramePart): String
    fun framePlace(place: FramePlace): String

    /** "3% late". */
    fun framesLate(percent: Int): String

    /** "slowest 24 ms". */
    fun slowestFrame(milliseconds: Int): String

    /** The test before this one, to compare with. */
    fun testBefore(rate: Int, percentLate: Int): String
    val copyReport: String
    val shareReport: String
    val reportHint: String
}

internal object EnglishFrameStrings : FrameStrings {
    override val pageSmoothness = "Smoothness"
    override val groupMeasure = "Measure"
    override val fullRate = "Full display speed"
    override fun fullRateHint(fastest: Int) = "Asks for all $fastest frames a second your display can show. Uses a little more battery."
    override val frameMeter = "Frame gauge"
    override val frameMeterHint = "Floats over the app and shows how smoothly it moves as you use it. Drag it anywhere."
    override val testSmoothness = "Test smoothness"
    override val testSmoothnessHint = "Scrolls, opens and closes things by itself for about 15 seconds, then says how it went. Your notes stay as they are."

    override val testingSmoothness = "Testing smoothness"
    override val tapToStop = "Tap to stop"

    override val lastTest = "Last test"
    override fun ofFrames(fastest: Int) = "of $fastest frames a second"
    override val movesSmoothly = "Moves smoothly"
    override val movesSmoothlyHint = "Nearly every frame was ready in time."
    override val movesHeldBack = "Ready in time, shown slowly"
    override val movesHeldBackHint = "The app was quick enough, but the display showed fewer frames than it can. Battery saver or the phone’s own refresh rate setting may be holding it back."
    override val movesUnevenly = "Some frames came late"
    override val movesUnevenlyHint = "Enough of them to see it stutter."
    override val movedTooLittle = "Not enough to go on"
    override val movedTooLittleHint = "Too little moved to measure. A few more notes, then try again."
    override fun causeOf(part: FramePart) = when (part) {
        FramePart.App -> "Most of the lost time went on the app’s own work."
        FramePart.Draw -> "Most of the lost time went on preparing the drawing."
        FramePart.Gpu -> "Most of the lost time went on the graphics chip. Glass is the heaviest thing it draws, so try the test with glass off."
    }
    override fun framePlace(place: FramePlace) = when (place) {
        FramePlace.Library -> "Scrolling notes"
        FramePlace.Search -> "Search"
        FramePlace.Calendar -> "Calendar"
        FramePlace.Note -> "Opening a note"
        FramePlace.Sidebar -> "Sidebar"
        FramePlace.Settings -> "Settings"
    }
    override fun framesLate(percent: Int) = "$percent% late"
    override fun slowestFrame(milliseconds: Int) = "slowest $milliseconds ms"
    override fun testBefore(rate: Int, percentLate: Int) = "The test before: $rate a second, $percentLate% late"
    override val copyReport = "Copy report"
    override val shareReport = "Share report"
    override val reportHint = "The report has your device’s model, the app’s settings and these figures. Nothing from your notes."
}

internal object ArabicFrameStrings : FrameStrings {
    override val pageSmoothness = "السلاسة"
    override val groupMeasure = "قياس"
    override val fullRate = "سرعة الشاشة الكاملة"
    override fun fullRateHint(fastest: Int) = "تطلب من الشاشة أقصى ما تعرضه، وهو $fastest إطارًا في الثانية. تستهلك البطارية أكثر بقليل."
    override val frameMeter = "مقياس الإطارات"
    override val frameMeterHint = "يطفو فوق التطبيق ويريك سلاسة الحركة وأنت تستخدمه. اسحبه إلى أي مكان."
    override val testSmoothness = "اختبار السلاسة"
    override val testSmoothnessHint = "يمرّر القوائم ويفتح الأشياء ويغلقها وحده نحو 15 ثانية، ثم يخبرك بالنتيجة. تبقى ملاحظاتك كما هي."

    override val testingSmoothness = "يجري اختبار السلاسة"
    override val tapToStop = "المس للإيقاف"

    override val lastTest = "آخر اختبار"
    override fun ofFrames(fastest: Int) = "من $fastest إطارًا في الثانية"
    override val movesSmoothly = "الحركة سلسة"
    override val movesSmoothlyHint = "كانت الإطارات كلها تقريبًا جاهزة في وقتها."
    override val movesHeldBack = "جاهزة في وقتها، وعرضها أبطأ"
    override val movesHeldBackHint = "كان التطبيق سريعًا بما يكفي، لكن الشاشة عرضت إطارات أقل مما تستطيع. قد يكون السبب موفّر البطارية أو إعداد معدّل التحديث في الهاتف."
    override val movesUnevenly = "تأخرت بعض الإطارات"
    override val movesUnevenlyHint = "عددها يكفي ليظهر التقطيع."
    override val movedTooLittle = "لا يكفي للحكم"
    override val movedTooLittleHint = "لم يتحرك ما يكفي للقياس. أضف بضع ملاحظات ثم أعد الاختبار."
    override fun causeOf(part: FramePart) = when (part) {
        FramePart.App -> "ذهب معظم الوقت الضائع في عمل التطبيق نفسه."
        FramePart.Draw -> "ذهب معظم الوقت الضائع في تجهيز الرسم."
        FramePart.Gpu -> "ذهب معظم الوقت الضائع في معالج الرسوميات. الزجاج أثقل ما يرسمه، فجرّب الاختبار والزجاج متوقف."
    }
    override fun framePlace(place: FramePlace) = when (place) {
        FramePlace.Library -> "تمرير الملاحظات"
        FramePlace.Search -> "البحث"
        FramePlace.Calendar -> "التقويم"
        FramePlace.Note -> "فتح ملاحظة"
        FramePlace.Sidebar -> "الشريط الجانبي"
        FramePlace.Settings -> "الإعدادات"
    }
    override fun framesLate(percent: Int) = "تأخر $percent%"
    override fun slowestFrame(milliseconds: Int) = "أبطأها $milliseconds م.ث"
    override fun testBefore(rate: Int, percentLate: Int) = "الاختبار السابق: $rate في الثانية، وتأخر $percentLate%"
    override val copyReport = "نسخ التقرير"
    override val shareReport = "مشاركة التقرير"
    override val reportHint = "في التقرير طراز جهازك وإعدادات التطبيق وهذه الأرقام. لا شيء من ملاحظاتك."
}
