// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import app.sheaf.core.designsystem.frames.FramePart
import app.sheaf.core.designsystem.frames.FramePlace

/** How smoothly the app moves and developer tools: performance, diagnostics, storage and cache. Part of [SheafStrings]. */
interface FrameStrings {
    val pageSmoothness: String
    val groupPerformance: String
    val groupMeasure: String
    val groupDiagnostics: String
    val fullRate: String

    /** [fastest] is how many times a second the display can change. */
    fun fullRateHint(fastest: Int): String
    val animationPace: String
    val animationPaceHint: String
    val animationPaceNames: List<String>
    val powerSaver: String
    val powerSaverHint: String
    val frameMeter: String
    val frameMeterHint: String
    val testSmoothness: String
    val testSmoothnessHint: String
    val startupTiming: String
    fun startupTimingValue(totalMs: Long, storeMs: Long, preloadMs: Long, frameMs: Long): String
    val startupTimingUnavailable: String
    val storageDiagnostics: String
    fun storageSummary(db: String, media: String, cache: String, heapUsed: String, heapMax: String): String
    val rebuildSearchIndex: String
    val rebuildSearchIndexHint: String
    fun searchIndexDone(updated: Int, ms: Long): String
    val clearCache: String
    val clearCacheHint: String
    fun cacheCleared(formattedSize: String): String
    val copyDiagnostics: String
    val copyDiagnosticsHint: String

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
    override val pageSmoothness = "Developer"
    override val groupPerformance = "Performance & power"
    override val groupMeasure = "Measure"
    override val groupDiagnostics = "Diagnostics & storage"
    override val fullRate = "Full display speed"
    override fun fullRateHint(fastest: Int) = "Locks up to $fastest frames a second and disables frame-rate throttling."
    override val animationPace = "Animation speed"
    override val animationPaceHint = "Controls the speed of every transition and spring in Sheaf."
    override val animationPaceNames = listOf("Relaxed (0.75×)", "Normal (1×)", "Default (1.2×)", "Snappy (1.8×)", "Instant (Off)")
    override val powerSaver = "Low-power visual mode"
    override val powerSaverHint = "Disables overscroll stretch, press tilt, gravity glint and launch splash to minimise battery use at 120 Hz."
    override val frameMeter = "Frame gauge"
    override val frameMeterHint = "Floats over the app and shows how smoothly it moves as you use it. Drag it anywhere."
    override val testSmoothness = "Test smoothness"
    override val testSmoothnessHint = "Scrolls, opens and closes things by itself for about 15 seconds, then says how it went. Your notes stay as they are."
    override val startupTiming = "Cold-start timing"
    override fun startupTimingValue(totalMs: Long, storeMs: Long, preloadMs: Long, frameMs: Long): String = buildString {
        if (frameMs >= 0) append("First frame ${frameMs} ms")
        if (totalMs >= 0) {
            if (isNotEmpty()) append(" · ")
            append("Ready ${totalMs} ms")
        }
        if (storeMs >= 0) {
            if (isNotEmpty()) append(" · ")
            append("Store ${storeMs} ms")
        }
        if (preloadMs >= 0) {
            if (isNotEmpty()) append(" · ")
            append("Preload ${preloadMs} ms")
        }
    }
    override val startupTimingUnavailable = "Measured on cold Android launches"
    override val storageDiagnostics = "Storage & memory"
    override fun storageSummary(db: String, media: String, cache: String, heapUsed: String, heapMax: String) =
        "DB $db · Media $media · Cache $cache · RAM $heapUsed / $heapMax"
    override val rebuildSearchIndex = "Rebuild search index"
    override val rebuildSearchIndexHint = "Catches up the FTS5 trigram search index and reports elapsed time."
    override fun searchIndexDone(updated: Int, ms: Long) = "Indexed $updated notes in ${ms} ms"
    override val clearCache = "Clear temporary cache"
    override val clearCacheHint = "Removes cached exports, map tiles and temporary files. Your notes stay safe."
    override fun cacheCleared(formattedSize: String) = "Freed $formattedSize"
    override val copyDiagnostics = "Copy diagnostics report"
    override val copyDiagnosticsHint = "Device, display speed, startup timing, storage, memory and settings. Nothing from your notes."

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
    override val pageSmoothness = "المطوّر"
    override val groupPerformance = "الأداء والطاقة"
    override val groupMeasure = "قياس"
    override val groupDiagnostics = "التشخيص والتخزين"
    override val fullRate = "سرعة الشاشة الكاملة"
    override fun fullRateHint(fastest: Int) = "تثبت التحديث حتى $fastest إطارًا في الثانية وتوقف التقييد التلقائي."
    override val animationPace = "سرعة الحركات"
    override val animationPaceHint = "تتحكم بسرعة كل الانتقالات والحركات داخل التطبيق."
    override val animationPaceNames = listOf("هادئة (0.75×)", "عادية (1×)", "افتراضية (1.2×)", "سريعة (1.8×)", "فورية (إيقاف)")
    override val powerSaver = "وضع توفير الطاقة البصري"
    override val powerSaverHint = "يوقف تمدد التمرير وميلان الضغط وحساس اللمعان وشاشة البداية لتقليل استهلاك البطارية عند 120 إطارًا."
    override val frameMeter = "مقياس الإطارات"
    override val frameMeterHint = "يطفو فوق التطبيق ويريك سلاسة الحركة وأنت تستخدمه. اسحبه إلى أي مكان."
    override val testSmoothness = "اختبار السلاسة"
    override val testSmoothnessHint = "يمرّر القوائم ويفتح الأشياء ويغلقها وحده نحو 15 ثانية، ثم يخبرك بالنتيجة. تبقى ملاحظاتك كما هي."
    override val startupTiming = "سرعة فتح التطبيق"
    override fun startupTimingValue(totalMs: Long, storeMs: Long, preloadMs: Long, frameMs: Long): String = buildString {
        if (frameMs >= 0) append("أول إطار $frameMs م.ث")
        if (totalMs >= 0) {
            if (isNotEmpty()) append(" · ")
            append("الجاهزية $totalMs م.ث")
        }
        if (storeMs >= 0) {
            if (isNotEmpty()) append(" · ")
            append("المخزن $storeMs م.ث")
        }
        if (preloadMs >= 0) {
            if (isNotEmpty()) append(" · ")
            append("التحميل $preloadMs م.ث")
        }
    }
    override val startupTimingUnavailable = "تُقاس عند التشغيل البارد على Android"
    override val storageDiagnostics = "التخزين والذاكرة"
    override fun storageSummary(db: String, media: String, cache: String, heapUsed: String, heapMax: String) =
        "قاعدة البيانات $db · الوسائط $media · المؤقتة $cache · الذاكرة $heapUsed / $heapMax"
    override val rebuildSearchIndex = "تحديث فهرس البحث"
    override val rebuildSearchIndexHint = "يحدّث فهرس البحث FTS5 ويعرض الزمن المستغرق."
    override fun searchIndexDone(updated: Int, ms: Long) = "تمت فهرسة $updated ملاحظة خلال $ms م.ث"
    override val clearCache = "مسح الذاكرة المؤقتة"
    override val clearCacheHint = "يمسح ملفات التصدير المؤقتة وبلاطات الخرائط والملفات المؤقتة. ملاحظاتك آمنة."
    override fun cacheCleared(formattedSize: String) = "تم تحرير $formattedSize"
    override val copyDiagnostics = "نسخ تقرير التشخيص"
    override val copyDiagnosticsHint = "الجهاز ومعدل التحديث وزمن الفتح والتخزين والذاكرة والإعدادات. لا شيء من ملاحظاتك."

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
