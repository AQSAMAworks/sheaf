// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import app.sheaf.core.designsystem.frames.FramePart
import app.sheaf.core.designsystem.frames.FramePlace

/** The Developer page: how quickly the app moves and opens, the gauge and the test, and what it stores. Part of [SheafStrings]. */
interface FrameStrings {
    val pageDeveloper: String

    // Speed and power
    val groupSpeed: String
    val motionPace: String
    val motionPaceHint: String

    /** In the order of `MotionPace`: slow, usual, quick, none. */
    val motionPaceNames: List<String>
    val lighterEffects: String
    val lighterEffectsHint: String

    /** Beside the switch for glass, while battery saver has it resting. */
    val glassResting: String

    // How the app opened, in milliseconds since its process began
    val openingTime: String
    fun openingTimes(notes: Long, screen: Long): String

    // What it stores
    val groupStorage: String
    val spaceUsed: String

    /** In bytes, like every size here. */
    fun spaceParts(notes: Long, media: Long, cache: Long): String
    fun memoryUsed(used: Long, most: Long): String
    val rebuildSearch: String
    val rebuildSearchHint: String
    val rebuildingSearch: String
    fun searchRebuilt(notes: Int, milliseconds: Long): String
    val clearCache: String
    val clearCacheHint: String
    fun cacheCleared(bytes: Long): String

    // For whoever looks into a problem
    val groupReport: String
    val copyDetails: String
    val copyDetailsHint: String

    /** The last press on a note in a list: whether it carried the note, and what ended it if not. */
    val lastHold: String
    val lastHoldNone: String

    /** In the order of `HoldEnd`. */
    val holdEnds: List<String>

    /** How long it took to become a hold, or lasted without becoming one, and how far the finger went. */
    fun holdFigures(milliseconds: Long, distance: Int): String

    /** The phone took it as a hold before its time, as it does for a firm press. */
    val holdEarly: String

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
    override val pageDeveloper = "Developer"
    override val groupSpeed = "Speed and power"
    override val motionPace = "Speed of movement"
    override val motionPaceHint = "How quickly pages, menus and cards move. Slow lets you watch a movement closely."
    override val motionPaceNames = listOf("Slow", "Usual", "Quick", "None")
    override val lighterEffects = "Lighter effects"
    override val lighterEffectsHint = "Plain surfaces instead of glass, and no opening animation. Sheaf does this by itself while battery saver is on."
    override val glassResting = "Resting while effects are light or battery saver is on"

    override val openingTime = "Last time it opened"
    override fun openingTimes(notes: Long, screen: Long) = "First screen after $screen ms. Your notes were ready after $notes ms."

    override val groupStorage = "Storage"
    override val spaceUsed = "Space used"
    override fun spaceParts(notes: Long, media: Long, cache: Long) = "Notes ${space(notes)}, pictures and recordings ${space(media)}, temporary files ${space(cache)}"
    override fun memoryUsed(used: Long, most: Long) = "Memory in use: ${space(used)} of ${space(most)}"
    override val rebuildSearch = "Rebuild the search index"
    override val rebuildSearchHint = "Reads every note again, if search doesn’t find what it should"
    override val rebuildingSearch = "Reading your notes…"
    override fun searchRebuilt(notes: Int, milliseconds: Long) = if (notes == 1) "1 note read in $milliseconds ms" else "$notes notes read in $milliseconds ms"
    override val clearCache = "Clear temporary files"
    override val clearCacheHint = "Map pieces, shared exports and photos already in a note. Your notes stay as they are."
    override fun cacheCleared(bytes: Long) = "${space(bytes)} freed"
    private fun space(bytes: Long) = if (bytes == 0L) "0 KB" else size(bytes, "KB", "MB")

    override val groupReport = "For a report"
    override val copyDetails = "Copy the app’s details"
    override val copyDetailsHint = "Your device’s model, its display, these figures and the app’s settings. Nothing from your notes."

    override val lastHold = "Last hold on a note"
    override val lastHoldNone = "Hold a note in a list, then come back here to see what became of it"
    override val holdEnds = listOf(
        "Let go in place: it picked the note",
        "Carried within the list",
        "Carried out of the list",
        "The phone didn’t begin the drag",
        "The page or the row took it before it was a hold",
        "The finger left the note before it was a hold",
        "A second finger came down",
        "The phone took the touch away",
    )
    override fun holdFigures(milliseconds: Long, distance: Int) = "$milliseconds ms, moved $distance dp"
    override val holdEarly = "early, by a firm press"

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
    override val pageDeveloper = "المطوّر"
    override val groupSpeed = "السرعة والطاقة"
    override val motionPace = "سرعة الحركة"
    override val motionPaceHint = "كم تسرع الصفحات والقوائم والبطاقات في حركتها. البطيئة تتيح لك تأمل الحركة عن قرب."
    override val motionPaceNames = listOf("بطيئة", "المعتادة", "سريعة", "بلا حركة")
    override val lighterEffects = "مؤثرات أخف"
    override val lighterEffectsHint = "أسطح عادية بدل الزجاج، ومن دون حركة الافتتاح. يفعل التطبيق ذلك وحده عند تشغيل موفّر البطارية."
    override val glassResting = "متوقف مؤقتًا ما دامت المؤثرات خفيفة أو موفّر البطارية مشغّلًا"

    override val openingTime = "آخر مرة فُتح فيها"
    override fun openingTimes(notes: Long, screen: Long) = "ظهرت أول شاشة بعد $screen م.ث، وكانت ملاحظاتك جاهزة بعد $notes م.ث."

    override val groupStorage = "التخزين"
    override val spaceUsed = "المساحة المستخدمة"
    override fun spaceParts(notes: Long, media: Long, cache: Long) = "الملاحظات ${space(notes)}، الصور والتسجيلات ${space(media)}، الملفات المؤقتة ${space(cache)}"
    override fun memoryUsed(used: Long, most: Long) = "الذاكرة المستخدمة: ${space(used)} من ${space(most)}"
    override val rebuildSearch = "إعادة بناء فهرس البحث"
    override val rebuildSearchHint = "يقرأ كل الملاحظات من جديد، إن لم يجد البحث ما ينبغي أن يجده"
    override val rebuildingSearch = "تجري قراءة ملاحظاتك…"
    override fun searchRebuilt(notes: Int, milliseconds: Long) = when (arabicPlural(notes.toLong())) {
        ArabicPlural.Zero -> "لا ملاحظات لقراءتها"
        ArabicPlural.One -> "قُرئت ملاحظة واحدة في $milliseconds م.ث"
        ArabicPlural.Two -> "قُرئت ملاحظتان في $milliseconds م.ث"
        ArabicPlural.Few -> "قُرئت $notes ملاحظات في $milliseconds م.ث"
        ArabicPlural.Many -> "قُرئت $notes ملاحظة في $milliseconds م.ث"
        else -> "قُرئت $notes ملاحظة في $milliseconds م.ث"
    }
    override val clearCache = "مسح الملفات المؤقتة"
    override val clearCacheHint = "قطع الخريطة والملفات التي شاركتها والصور التي صارت في ملاحظة. تبقى ملاحظاتك كما هي."
    override fun cacheCleared(bytes: Long) = "تحرّر ${space(bytes)}"
    private fun space(bytes: Long) = if (bytes == 0L) "0 ك.ب" else size(bytes, "ك.ب", "م.ب")

    override val groupReport = "للتقرير"
    override val copyDetails = "نسخ تفاصيل التطبيق"
    override val copyDetailsHint = "طراز جهازك وشاشته وهذه الأرقام وإعدادات التطبيق. لا شيء من ملاحظاتك."

    override val lastHold = "آخر ضغط مطوّل على ملاحظة"
    override val lastHoldNone = "اضغط مطولًا على ملاحظة في القائمة ثم عد إلى هنا لترى ما حدث"
    override val holdEnds = listOf(
        "رُفع الإصبع في مكانه فحُدّدت الملاحظة",
        "نُقلت داخل القائمة",
        "خرجت من القائمة مع الإصبع",
        "لم يبدأ الهاتف السحب",
        "أخذته الصفحة أو الصف قبل أن يصير ضغطًا مطوّلًا",
        "خرج الإصبع عن الملاحظة قبل أن يصير ضغطًا مطوّلًا",
        "نزل إصبع ثانٍ",
        "أوقف الهاتف اللمسة",
    )
    override fun holdFigures(milliseconds: Long, distance: Int) = "$milliseconds م.ث، وتحرّك $distance dp"
    override val holdEarly = "مبكرًا، بضغطة قوية"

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
