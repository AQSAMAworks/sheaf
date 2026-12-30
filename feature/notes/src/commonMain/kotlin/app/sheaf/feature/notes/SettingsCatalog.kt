// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes

import app.sheaf.core.designsystem.title
import app.sheaf.core.model.EditorTool
import app.sheaf.core.designsystem.ArabicStrings
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.designsystem.SheafStrings
import app.sheaf.core.model.AppLanguage
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.DockItem
import app.sheaf.core.model.DockLayout
import app.sheaf.core.model.Experiment
import app.sheaf.core.model.LibraryLayout
import app.sheaf.core.model.NoteFont
import app.sheaf.core.model.NoteSort
import app.sheaf.core.model.SaveTo
import app.sheaf.core.model.SidebarItem
import app.sheaf.core.model.ThemeMode
import app.sheaf.core.model.TimeFormat
import app.sheaf.core.model.WeekStart
import app.sheaf.core.designsystem.mixesFonts

/** A page of settings behind one row of the hub, in the hub's order. [synonyms] are other words people search it by. */
enum class SettingsPage(internal val synonyms: String) {
    Appearance("look style display customise personalize شكل مظهر عرض تخصيص"),
    Icon("launcher home screen logo customise personalize شعار الشاشة الرئيسية تخصيص"),
    Sidebar("drawer menu navigation customise personalize hide reorder order قائمة جانبية درج تخصيص إخفاء ترتيب"),
    Notes("write library كتابة محرر مكتبة"),
    Time("region locale general منطقة بلد عام"),
    Sync("cloud backup devices webdav nextcloud google drive syncthing account سحابة نسخ احتياطي أجهزة حساب درايف"),
    Saving("backup data files transfer نسخ احتياطي بيانات ملفات نقل"),
    Privacy("security protect safe أمان حماية"),
    Experiments("beta labs try new features trial تجريبي جديد ميزات مختبر"),
    Developer("smoothness developer options advanced storage memory cache battery power diagnostics log خيارات المطور متقدم تخزين ذاكرة بطارية طاقة تشخيص performance speed fps frames jank lag stutter debug refresh rate hertz 120 أداء سرعة إطارات تقطيع بطء تعليق سلاسة هرتز معدل التحديث"),
    Feedback("contact support help bug report problem suggest idea message shake تواصل دعم مساعدة بلاغ خلل مشكلة اقتراح فكرة رسالة هز"),
    About("info app contact معلومات تطبيق"),
    ;

    internal fun title(s: SheafStrings): String = when (this) {
        Appearance -> s.appearance
        Icon -> s.appIcon
        Sidebar -> s.sidebar
        Notes -> s.pageNotes
        Time -> s.pageTime
        Sync -> s.pageSync
        Saving -> s.pageSaving
        Privacy -> s.pagePrivacy
        Experiments -> s.pageExperiments
        Developer -> s.pageDeveloper
        Feedback -> s.pageFeedback
        About -> s.about
    }
}

/**
 * Every setting, in the order its page shows it. The pages and the search are both made from this list, so a setting
 * can't be on a page and missing from the search. [synonyms] are never shown; they hold both languages, because a word
 * may come to mind in either.
 */
internal enum class Setting(val page: SettingsPage, val synonyms: String) {
    Theme(SettingsPage.Appearance, "dark light night day mode black white داكن فاتح ليلي نهاري وضع غامق مظلم"),
    DynamicColor(SettingsPage.Appearance, "wallpaper material you monet خلفية لون"),
    Accent(SettingsPage.Appearance, "color seed tint primary green blue red لون أخضر أزرق أحمر"),
    PureBlack(SettingsPage.Appearance, "amoled oled dark battery color داكن بطارية لون"),
    Font(SettingsPage.Appearance, "font letters handwriting monospace naskh خطوط حرف كتابة نسخ"),
    ArabicFont(SettingsPage.Appearance, "font typeface letters naskh kufi خط خطوط حرف نسخ كوفي عربي"),
    LatinFont(SettingsPage.Appearance, "latin font typeface letters sans serif خط خطوط حرف لاتيني انجليزي"),
    FontEverywhere(SettingsPage.Appearance, "font interface ui menus خط خطوط واجهة قوائم"),
    TextSize(SettingsPage.Appearance, "font big bigger small zoom scale accessibility reading خط كبير صغير تكبير تصغير قراءة"),
    Paper(SettingsPage.Appearance, "background ruled lined squares dots خلفية سطور خطوط مسطر"),
    Haptics(SettingsPage.Appearance, "haptic feedback vibration buzz touch اهتزاز رجاج لمس"),
    FullRate(SettingsPage.Appearance, "refresh rate hertz 60 90 120 144 display screen fast smooth battery معدل التحديث هرتز شاشة سريع سلس بطارية"),
    LighterEffects(SettingsPage.Appearance, "battery power saver blur glass reduce transparency performance energy بطارية طاقة توفير ضبابي شفافية تقليل أداء"),

    AppIcon(SettingsPage.Icon, "launcher logo shape themed squircle circle شعار شكل"),
    LaunchAnimation(SettingsPage.Icon, "splash motion open start animation حركة بداية فتح"),

    SidebarParts(SettingsPage.Sidebar, "week calendar folders tags pinned hide show move أسبوع تقويم مجلدات وسوم مثبتة إظهار نقل"),

    DefaultView(SettingsPage.Notes, "layout grid cards list gallery شبكة بطاقات قائمة تخطيط"),
    Sort(SettingsPage.Notes, "order arrange newest oldest title فرز رتب الأحدث الأقدم عنوان"),
    GroupByDate(SettingsPage.Notes, "sections headings today أقسام مجموعات اليوم"),
    Previews(SettingsPage.Notes, "snippet summary first lines compact مقتطف ملخص سطور"),
    NewNote(SettingsPage.Notes, "create begin first line heading إنشاء بداية سطر أول"),
    NoteDate(SettingsPage.Notes, "date day folder tags info metadata تاريخ يوم مجلد وسوم معلومات"),
    WritingBar(SettingsPage.Notes, "toolbar tools buttons customise personalize editor keyboard reorder undo bold شريط أدوات أزرار تخصيص محرر لوحة المفاتيح ترتيب تراجع"),
    GripSide(SettingsPage.Notes, "handle grip drag move line side left right مقبض سحب تحريك جهة يمين يسار"),
    HideBars(SettingsPage.Notes, "bars toolbar scroll hide full screen reading شريط أدوات تمرير إخفاء قراءة شاشة كاملة"),
    CheckedToBottom(SettingsPage.Notes, "checklist todo to-do done completed checkbox مهام قائمة منجز مكتمل مربع"),
    TodosInLists(SettingsPage.Notes, "checklist todo to-do tick check card list مهام قائمة إنجاز بطاقة علامة صح"),
    DoneDates(SettingsPage.Notes, "checklist todo to-do completed date when تاريخ مهام منجز"),
    Sums(SettingsPage.Notes, "calculator math calculate equals حاسبة حساب رياضيات جمع يساوي"),
    TrashDays(SettingsPage.Notes, "trash bin recycle deleted retention empty سلة مهملات محذوفات حذف تفريغ"),
    ConfirmDelete(SettingsPage.Notes, "trash warning confirm delete forever سلة تأكيد تحذير حذف نهائي"),
    RemindersOff(SettingsPage.Notes, "notification alert alarm remind إشعار تنبيه منبه ذكرني"),

    Language(SettingsPage.Time, "arabic english translation locale عربي انجليزي ترجمة لغات"),
    WeekStart(SettingsPage.Time, "calendar first day saturday sunday monday تقويم أول يوم السبت الأحد الاثنين"),
    TimeFormat(SettingsPage.Time, "time hour am pm 12 24 hours military وقت ساعات صباح مساء توقيت"),

    SaveTo(SettingsPage.Saving, "location download path storage where pdf image folder مسار تنزيل تخزين أين مجلد"),
    SaveFolder(SettingsPage.Saving, "directory location path مسار دليل"),
    FileNaming(SettingsPage.Saving, "name title date number rename pdf image picture export اسم تسمية عنوان رقم تاريخ ملف صورة تسلسل"),
    AskFileName(SettingsPage.Saving, "rename name title ask prompt اسم تسمية سؤال"),
    BackUp(SettingsPage.Saving, "backup zip archive export copy save everything all folder نسخة احتياطية نسخ تصدير ملف مضغوط أرشيف حفظ مجلد"),
    Restore(SettingsPage.Saving, "backup zip archive import bring back recover استرجاع استرداد استيراد نسخة احتياطية ملف مضغوط"),
    BackupEvery(SettingsPage.Saving, "auto automatic backup schedule daily weekly monthly timer تلقائي نسخ احتياطي جدولة يومي أسبوعي شهري موعد توقيت"),
    BackupAt(SettingsPage.Saving, "backup schedule hour clock when موعد وقت ساعة نسخ احتياطي"),
    BackupAfter(SettingsPage.Saving, "auto automatic backup count limit changes number edited تلقائي عدد حد تغييرات نسخ احتياطي"),
    BackupFolder(SettingsPage.Saving, "backup location path directory مكان مسار مجلد نسخ احتياطي"),
    BackupKeep(SettingsPage.Saving, "backup retention old delete how many عدد القديمة حذف نسخ احتياطي"),
    Import(SettingsPage.Saving, "md files bring move ملفات جلب نقل"),
    Export(SettingsPage.Saving, "zip md download all ملف مضغوط تنزيل"),
    ImportKeep(SettingsPage.Saving, "google keep takeout import move bring notes جوجل كيب استيراد نقل جلب"),
    SpaceUsed(SettingsPage.Saving, "storage size disk memory ram database تخزين حجم مساحة ذاكرة قرص"),
    ClearCache(SettingsPage.Saving, "cache free space delete temp storage map ذاكرة مؤقتة تفريغ مساحة حذف خريطة"),

    AppLock(SettingsPage.Privacy, "fingerprint face biometric pin password security hide protect بصمة وجه رمز كلمة مرور سر حماية إخفاء أمان"),
    ShareUsage(SettingsPage.Privacy, "analytics statistics telemetry tracking data collect إحصائيات تحليلات تتبع بيانات جمع"),
    ShareCrashes(SettingsPage.Privacy, "crash bug report diagnostics telemetry عطل انهيار تقرير خلل تشخيص"),
    WhatWasSent(SettingsPage.Privacy, "log history transparency data analytics سجل شفافية بيانات إحصائيات"),

    DockParts(SettingsPage.Experiments, "dock bottom navigation tab customise personalize edit add remove hide reorder order calendar pinned شريط سفلي تنقل تخصيص تعديل إضافة إزالة ترتيب تقويم مثبتة"),
    LiquidGlass(SettingsPage.Experiments, "glass transparent translucent blur material shine light experiment زجاج شفاف شفافية ضبابي لمعان تجربة"),
    GlassKind(SettingsPage.Experiments, "glass transparent blur opacity زجاج شفافية ضبابي"),
    ColorFromPicture(SettingsPage.Experiments, "image photo cover palette صورة غلاف ألوان"),
    PaintTicks(SettingsPage.Experiments, "swipe checklist todo several gesture قائمة مهام عدة إيماءة تحديد"),
    NoteMap(SettingsPage.Experiments, "graph links connections network mind zoom overview island رسم بياني روابط شبكة علاقات خريطة ذهنية جزر"),

    MotionPace(SettingsPage.Developer, "animation speed duration scale transitions slow fast off reduce motion حركة رسوم متحركة انتقالات سرعة بطيء تقليل"),
    TestSmoothness(SettingsPage.Developer, "performance benchmark fps frames jank lag stutter slow report debug أداء قياس إطارات تقطيع بطء تقرير"),
    FrameMeter(SettingsPage.Developer, "fps frames counter overlay performance jank debug عداد إطارات أداء تقطيع"),
    OpeningTime(SettingsPage.Developer, "startup start launch cold open time slow speed بدء تشغيل إقلاع وقت سرعة"),
    RebuildSearch(SettingsPage.Developer, "search index repair fix missing results بحث إصلاح نتائج ناقصة"),
    LastHold(SettingsPage.Developer, "touch gesture long press drag carry debug لمس ضغط مطول سحب نقل إيماءة"),
    CopyDetails(SettingsPage.Developer, "diagnostics report bug log support device info تشخيص تقرير خطأ دعم جهاز معلومات"),
    BreakIt(SettingsPage.Developer, "crash test exception تجربة عطل انهيار"),

    WriteFeedback(SettingsPage.Feedback, "message contact bug problem idea suggestion support رسالة تواصل خلل مشكلة فكرة اقتراح دعم"),
    Shake(SettingsPage.Feedback, "shake gesture screenshot report bug هز إيماءة لقطة شاشة بلاغ"),

    Version(SettingsPage.About, "version update release number إصدار تحديث رقم"),
    UpdateNow(SettingsPage.About, "upgrade new version download install ترقية إصدار جديد تنزيل تثبيت"),
    CheckUpdates(SettingsPage.About, "automatic upgrade new version daily تلقائي ترقية إصدار جديد يومي"),
    UpdateByItself(SettingsPage.About, "automatic silent install upgrade تلقائي صامت ترقية"),
    TryBetas(SettingsPage.About, "beta early access preview test تجريبي مبكر اختبار"),
    SendThanks(SettingsPage.About, "thank you gratitude kudos شكر امتنان"),
    Star(SettingsPage.About, "github star repository like نجمة إعجاب مستودع"),
    Donate(SettingsPage.About, "sponsor money pay coffee support تبرع مال دعم رعاية"),
    WhatsNew(SettingsPage.About, "changelog release notes changes سجل تغييرات إصدار جديد"),
    Learn(SettingsPage.About, "tour guide help how to intro tutorial جولة دليل مساعدة شرح كيف"),
    SourceCode(SettingsPage.About, "github repository open source مستودع مفتوح المصدر كود"),
    PrivacyPolicy(SettingsPage.About, "gdpr data policy legal بيانات سياسة قانوني"),
    Works(SettingsPage.About, "third party open source licenses credits fonts attributions خطوط مكتبات رخص شكر"),
    Licence(SettingsPage.About, "license open source free gpl legal رخصة مصدر مفتوح مجاني قانوني"),
    ;

    fun title(s: SheafStrings): String = when (this) {
        Theme -> s.theme
        DynamicColor -> s.dynamicColor
        Accent -> s.accentColor
        PureBlack -> s.pureBlack
        Font -> s.fontSetting
        ArabicFont -> s.arabicFont
        LatinFont -> s.latinFont
        FontEverywhere -> s.fontEverywhere
        TextSize -> s.textSize
        Paper -> s.paper
        Haptics -> s.haptics
        AppIcon -> s.appIcon
        LaunchAnimation -> s.appIconLaunchAnimation
        SidebarParts -> s.editSidebar
        DefaultView -> s.defaultView
        Sort -> s.sortBy
        GroupByDate -> s.groupByDate
        Previews -> s.showPreviews
        NewNote -> s.newNotesStartWith
        NoteDate -> s.showNoteDate
        WritingBar -> s.writingBar
        GripSide -> s.gripSide
        HideBars -> s.hideBars
        CheckedToBottom -> s.checkedToBottom
        TodosInLists -> s.todosInLists
        DoneDates -> s.doneDates
        Sums -> s.workOutSums
        TrashDays -> s.keepDeletedFor
        ConfirmDelete -> s.confirmDelete
        RemindersOff -> s.reminderChannel
        Language -> s.languageSetting
        WeekStart -> s.weekStart
        TimeFormat -> s.timeFormat
        SaveTo -> s.saveTo
        SaveFolder -> s.saveFolder
        FileNaming -> s.fileNaming
        AskFileName -> s.askFileName
        BackUp -> s.backUpEllipsis
        Restore -> s.restoreBackupEllipsis
        BackupEvery -> s.backupEvery
        BackupAt -> s.backupAt
        BackupAfter -> s.backupAfter
        BackupFolder -> s.backupFolder
        BackupKeep -> s.backupKeep
        Import -> s.importMarkdownEllipsis
        Export -> s.exportAllEllipsis
        AppLock -> s.appLock
        LiquidGlass -> s.liquidGlass
        GlassKind -> s.glassLook
        DockParts -> s.dockBar
        ColorFromPicture -> s.experimentColor.name
        PaintTicks -> s.experimentPaint.name
        NoteMap -> s.experimentMap.name
        FullRate -> s.fullRate
        MotionPace -> s.motionPace
        LighterEffects -> s.lighterEffects
        OpeningTime -> s.openingTime
        SpaceUsed -> s.spaceUsed
        RebuildSearch -> s.rebuildSearch
        ClearCache -> s.clearCache
        LastHold -> s.lastHold
        CopyDetails -> s.copyDetails
        TestSmoothness -> s.testSmoothness
        FrameMeter -> s.frameMeter
        ImportKeep -> s.importKeep
        ShareUsage -> s.shareUsage
        ShareCrashes -> s.shareCrashes
        WhatWasSent -> s.whatWasSent
        BreakIt -> s.breakIt
        WriteFeedback -> s.writeFeedback
        Shake -> s.shakeToWrite
        UpdateNow -> s.updateNow
        CheckUpdates -> s.checkUpdates
        UpdateByItself -> s.updateByItself
        TryBetas -> s.tryBetas
        SendThanks -> s.sendThanks
        Star -> s.starOnGitHub
        Donate -> s.donate
        WhatsNew -> s.whatsNew
        Learn -> s.learnTitle
        SourceCode -> s.sourceCode
        PrivacyPolicy -> s.privacyPolicy
        Works -> s.licencesUsed
        Version -> s.appName
        Licence -> s.licence
    }

    /** One line that explains the setting, where its name leaves something to say. */
    fun hint(s: SheafStrings): String? = when (this) {
        DynamicColor -> s.dynamicColorHint
        PureBlack -> s.pureBlackHint
        Font -> s.fontSettingHint
        LatinFont -> if (mixesFonts) s.latinFontHint else s.oneFontHint
        FontEverywhere -> s.fontEverywhereHint
        Haptics -> s.hapticsHint
        LaunchAnimation -> s.appIconLaunchAnimationHint
        GroupByDate -> s.groupByDateHint
        Previews -> s.showPreviewsHint
        NoteDate -> s.showNoteDateHint
        WritingBar -> s.writingBarHint
        GripSide -> s.gripSideHint
        HideBars -> s.hideBarsHint
        CheckedToBottom -> s.checkedToBottomHint
        TodosInLists -> s.todosInListsHint
        DoneDates -> s.doneDatesHint
        AskFileName -> s.askFileNameHint
        Sums -> s.workOutSumsHint
        ConfirmDelete -> s.confirmDeleteHint
        RemindersOff -> s.remindersOffHint
        Restore -> s.restoreBackupHint
        Import -> s.importHint
        Export -> s.exportHint
        AppLock -> s.appLockHint
        LiquidGlass -> s.liquidGlassHint
        GlassKind -> s.glassLookHint
        ColorFromPicture -> s.experimentColor.change
        PaintTicks -> s.experimentPaint.change
        NoteMap -> s.experimentMap.change
        MotionPace -> s.motionPaceHint
        LighterEffects -> s.lighterEffectsHint
        RebuildSearch -> s.rebuildSearchHint
        ClearCache -> s.clearCacheHint
        LastHold -> s.lastHoldNone
        CopyDetails -> s.copyDetailsHint
        TestSmoothness -> s.testSmoothnessHint
        FrameMeter -> s.frameMeterHint
        ImportKeep -> s.importKeepHint
        ShareUsage -> s.shareUsageHint
        ShareCrashes -> s.shareCrashesHint
        WhatWasSent -> s.whatWasSentHint
        BreakIt -> s.breakItHint
        WriteFeedback -> s.writeFeedbackHint
        Shake -> s.shakeToWriteHint
        CheckUpdates -> s.checkUpdatesHint
        UpdateByItself -> s.updateByItselfHint
        TryBetas -> s.tryBetasHint
        SendThanks -> s.sendThanksHint
        Star -> s.starOnGitHubHint
        Donate -> s.donateHint
        Learn -> s.learnAgainHint
        SourceCode -> s.sourceCodeHint
        PrivacyPolicy -> s.privacyPolicyHint
        Works -> s.licencesUsedHint
        Version -> s.aboutTagline
        else -> null
    }

    /** The names of its choices, so "sepia" or "verdigris" finds the setting that has it. */
    fun choices(s: SheafStrings): List<String> = when (this) {
        Theme -> listOf(s.themeSystem, s.themeLight, s.themeDark)
        Accent -> s.accentNames
        Font -> s.fontSettingNames
        ArabicFont -> app.sheaf.core.model.ArabicFont.entries.map { it.title }
        LatinFont -> app.sheaf.core.model.LatinFont.entries.map { it.title }
        TextSize -> s.textSizeNames
        Paper -> listOf(s.paperPlain, s.paperLines, s.paperGrid)
        AppIcon -> s.appIconNames
        SidebarParts -> SidebarItem.entries.map { it.title(s) }
        DockParts -> DockItem.entries.map { it.title(s) }
        WritingBar -> EditorTool.entries.map { it.title(s) }
        GripSide -> gripOptions(s).map { it.second }
        MotionPace -> s.motionPaceNames
        DefaultView -> listOf(s.layoutList, s.layoutGallery)
        Sort -> listOf(s.sortEdited, s.sortCreated, s.sortTitle)
        SaveTo -> listOf(s.saveToDownloads, s.saveToFolder, s.saveToAsk)
        FileNaming -> s.fileNamings.map { it.first }
        BackupEvery -> listOf(s.backupDaily, s.backupWeekly, s.backupMonthly)
        TimeFormat -> listOf(s.time12, s.time24)
        GlassKind -> listOf(s.glassClear, s.glassFrosted)
        else -> emptyList()
    }
}

/** What this device and this moment have to offer, so a page shows no setting that would do nothing. */
internal data class SettingsOffer(
    val dynamicColor: Boolean = false,
    /** A lock can exist on this kind of device, whether or not a screen lock is set up. */
    val lock: Boolean = false,
    val sync: Boolean = false,
    val export: Boolean = true,
    val backups: Boolean = true,
    /** Sheaf can make backups by itself here. */
    val autoBackups: Boolean = false,
    /** It does, so where they go and how many stay are worth asking. */
    val autoBackupsOn: Boolean = false,
    /** It does by the clock, which has a time of day. */
    val backupClock: Boolean = false,
    /** Files go to a folder of the person's own, which can be changed. */
    val saveFolder: Boolean = false,
    /** Reminders exist here and the system is hiding them. */
    val remindersOff: Boolean = false,
    /** This device can draw glass. */
    val glass: Boolean = false,
    /** Glass is on, so which one is worth asking. */
    val glassOn: Boolean = false,
    /** A font that comes with Sheaf is chosen, so where to use it is worth asking. */
    val fontChosen: Boolean = false,
    /** The platform says how its frames go, so they can be measured. */
    val frames: Boolean = false,
    /** The display can show more than it does unasked. */
    val fullRate: Boolean = false,
    /** It is known how long the app took to open. */
    val opening: Boolean = false,
    /** The platform says what the app takes up. */
    val space: Boolean = false,
    /** What can be made again can be deleted from here. */
    val cache: Boolean = false,
    /** The search index can be made anew from here. */
    val searchIndex: Boolean = false,
    /** The Developer page was asked for, or this is a build on trial. */
    val developer: Boolean = false,
    /** The app can be broken on purpose. */
    val breaking: Boolean = false,
    /** Reports have somewhere to go. */
    val reports: Boolean = false,
    /** Messages to the makers do. */
    val feedback: Boolean = false,
    val shake: Boolean = false,
    /** This copy can update itself. */
    val updates: Boolean = false,
    /** There are betas to choose. A preview only ever takes nightlies. */
    val betas: Boolean = true,
    /** It is known what is new in it. */
    val news: Boolean = false,
    val source: Boolean = false,
    val policy: Boolean = false,
    val donate: Boolean = false,
    val works: Boolean = false,
    val learn: Boolean = false,
    val keep: Boolean = false,
) {
    fun has(setting: Setting): Boolean = when (setting) {
        Setting.DynamicColor -> dynamicColor
        Setting.AppLock -> lock
        Setting.Export -> export
        Setting.BackUp, Setting.Restore -> backups
        Setting.BackupEvery, Setting.BackupAfter -> autoBackups
        Setting.BackupFolder, Setting.BackupKeep -> autoBackups && autoBackupsOn
        Setting.BackupAt -> autoBackups && backupClock
        Setting.SaveFolder -> saveFolder
        Setting.RemindersOff -> remindersOff
        Setting.LiquidGlass -> glass
        Setting.GlassKind -> glass && glassOn
        Setting.FontEverywhere -> fontChosen
        Setting.FullRate -> fullRate
        Setting.TestSmoothness, Setting.FrameMeter -> frames
        Setting.OpeningTime -> opening
        Setting.SpaceUsed -> space
        Setting.ClearCache -> cache
        Setting.RebuildSearch -> searchIndex
        Setting.BreakIt -> breaking
        Setting.ShareUsage, Setting.ShareCrashes, Setting.WhatWasSent -> reports
        Setting.WriteFeedback, Setting.SendThanks -> feedback
        Setting.Shake -> feedback && shake
        Setting.UpdateNow, Setting.CheckUpdates, Setting.UpdateByItself -> updates
        Setting.TryBetas -> updates && betas
        Setting.WhatsNew -> news
        Setting.SourceCode, Setting.Star -> source
        Setting.PrivacyPolicy -> policy
        Setting.Donate -> donate
        Setting.Works -> works
        Setting.Learn -> learn
        Setting.ImportKeep -> keep
        else -> true
    }

    /** A page with nothing to show is left out of the hub: Privacy on a computer, Sync before there is any. */
    fun has(page: SettingsPage): Boolean = when (page) {
        SettingsPage.Sync -> sync
        SettingsPage.Developer -> developer && Setting.entries.any { it.page == page && has(it) }
        else -> Setting.entries.any { it.page == page && has(it) }
    }
}

/** One answer of the search: a setting on its page, or a page itself. */
internal data class SettingHit(val page: SettingsPage, val setting: Setting?)

/**
 * The settings that [query] means, best first. Every word must be found: in the setting's name in [s], then its name in
 * the other language, its synonyms and choices, what it explains, and its page's name.
 */
internal fun searchSettings(query: String, s: SheafStrings, offer: SettingsOffer): List<SettingHit> {
    val asked = searchWords(query)
    if (asked.isEmpty()) return emptyList()
    val both = listOf(EnglishStrings, ArabicStrings)

    fun score(places: List<List<String>>): Int? = asked.sumOf { word -> places.indexOfFirst { place -> place.any { wordMatches(word, it) } }.also { if (it < 0) return null } }

    val pages = SettingsPage.entries.filter(offer::has).mapNotNull { page ->
        score(listOf(searchWords(page.title(s)), both.flatMap { searchWords(page.title(it)) }, searchWords(page.synonyms)))
            ?.let { SettingHit(page, null) to it }
    }
    val settings = Setting.entries.filter { offer.has(it) && offer.has(it.page) }.mapNotNull { setting ->
        score(
            listOf(
                searchWords(setting.title(s)),
                both.flatMap { searchWords(setting.title(it)) },
                searchWords(setting.synonyms) + both.flatMap { c -> setting.choices(c).flatMap(::searchWords) },
                both.flatMap { searchWords(setting.hint(it).orEmpty()) },
                both.flatMap { searchWords(setting.page.title(it)) },
            ),
        )?.let { SettingHit(setting.page, setting) to it }
    }
    // A page before its own settings when both fit equally well; the sort keeps the pages' order otherwise.
    return (pages + settings).sortedBy { it.second }.map { it.first }
}

/** [text] as words to compare: lower case, without accents, Arabic marks or the spellings of alef, hamza and ya. */
internal fun searchWords(text: String): List<String> = foldForSearch(text).split(' ').filter { it.isNotEmpty() }

private fun foldForSearch(text: String): String = buildString(text.length) {
    for (c in text.lowercase()) {
        when (c) {
            // Marks over and under Arabic letters, the lengthening stroke, and a hamza on its own.
            in '\u064B'..'\u065F', '\u0670', '\u0640', 'ء' -> Unit
            'أ', 'إ', 'آ', 'ٱ' -> append('ا')
            'ؤ' -> append('و')
            'ئ', 'ى' -> append('ي')
            'ة' -> append('ه')
            in '٠'..'٩' -> append('0' + (c - '٠'))
            'é', 'è', 'ê', 'ë' -> append('e')
            'à', 'á', 'â', 'ä' -> append('a')
            'ö', 'ô', 'ó' -> append('o')
            'ü', 'û', 'ú' -> append('u')
            'ï', 'î', 'í' -> append('i')
            'ç' -> append('c')
            // "to-do" and "todo" are one word; so are "don’t" and "dont".
            '-', '\'', '’' -> Unit
            else -> append(if (c.isLetterOrDigit()) c else ' ')
        }
    }
}.replace("colour", "color").replace("licence", "license")

/** Whether a typed word finds [word]: at its start, or anywhere inside once it is long enough to mean something. */
private fun wordMatches(asked: String, word: String): Boolean =
    forms(asked).any { a -> forms(word).any { it.startsWith(a) || (a.length >= 3 && a in it) } }

/** An Arabic word with and without its "the", so either finds the other. */
private fun forms(word: String): List<String> = if (word.startsWith("ال") && word.length >= 4) listOf(word, word.drop(2)) else listOf(word)

/** A page's state in a few words, for its row in the hub; null when there is nothing to say. */
internal fun pageSummary(
    page: SettingsPage,
    settings: AppSettings,
    s: SheafStrings,
    dynamicColorAvailable: Boolean,
    systemWeekStart: Int,
    version: String,
    folderName: (String) -> String,
    syncSummary: String?,
    /** Whether the notes are kept anywhere but here; where files go is said only when there is nothing to say of that. */
    kept: String? = null,
): String? = when (page) {
    SettingsPage.Appearance -> s.listed(
        listOfNotNull(
            when (settings.theme) {
                ThemeMode.System -> s.themeSystem
                ThemeMode.Light -> s.themeLight
                ThemeMode.Dark -> s.themeDark
            },
            if (dynamicColorAvailable && settings.dynamicColor) s.wallpaperColors else s.accentNames[settings.accent.ordinal],
            // Only a typeface someone chose is news.
            s.fontSettingNames[settings.font.ordinal].takeIf { settings.font != NoteFont.Default },
        ),
    )
    SettingsPage.Icon -> s.appIconNames[settings.appIcon.ordinal]
    SettingsPage.Sidebar -> settings.sidebar.entries.count { !it.shown }.let { if (it == 0) s.nothingHidden else s.hiddenParts(it) }
    SettingsPage.Notes -> s.listed(
        listOf(
            if (settings.defaultView == LibraryLayout.List) s.layoutList else s.layoutGallery,
            when (settings.sort) {
                NoteSort.Edited -> s.byEdited
                NoteSort.Created -> s.byCreated
                NoteSort.Title -> s.byTitle
                NoteSort.Manual -> s.byHand
            },
        ),
    )
    SettingsPage.Time -> s.listed(
        listOfNotNull(
            when (settings.language) {
                AppLanguage.System -> s.languageSystem
                AppLanguage.English -> ENGLISH
                AppLanguage.Arabic -> ARABIC
            },
            s.weekStarts(s.weekStartDay(settings.weekStart.day(systemWeekStart))),
            when (settings.timeFormat) {
                TimeFormat.System -> null
                TimeFormat.Hours12 -> s.time12
                TimeFormat.Hours24 -> s.time24
            },
        ),
    )
    SettingsPage.Sync -> syncSummary
    SettingsPage.Saving -> kept ?: when (settings.saveTo) {
        SaveTo.Downloads -> s.saveToDownloads
        SaveTo.Folder -> settings.saveFolder?.let(folderName) ?: s.saveToFolder
        SaveTo.Ask -> s.saveToAsk
    }
    SettingsPage.Privacy -> if (settings.appLock) s.lockOn else s.lockOff
    SettingsPage.Experiments -> s.experimentsOn(settings.experiments.size + if (settings.dock.show(DockItem.Map, false) != DockLayout.Default.show(DockItem.Map, false)) 1 else 0)
    // Mostly measured, not set; the page says it.
    SettingsPage.Developer -> null
    SettingsPage.Feedback -> s.writeFeedbackHint
    SettingsPage.About -> if (version.isBlank()) null else s.version(version)
}

/** The day this choice means, 1 (Monday) to 7. */
internal fun WeekStart.day(system: Int): Int = when (this) {
    WeekStart.System -> system
    WeekStart.Saturday -> 6
    WeekStart.Sunday -> 7
    WeekStart.Monday -> 1
}

internal val Setting.experiment: Experiment?
    get() = when (this) {
        Setting.LiquidGlass -> Experiment.LiquidGlass
        Setting.ColorFromPicture -> Experiment.ColorFromPicture
        Setting.PaintTicks -> Experiment.PaintTicks
        Setting.NoteMap -> Experiment.NoteMap
        else -> null
    }

/** Each language by its own name, so it can be found whatever the app is showing now. */
internal const val ENGLISH = "English"
internal const val ARABIC = "العربية"

/** A folder's own name out of a path, for a platform that has no better way to say it. */
internal fun lastFolder(path: String): String = path.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\').ifEmpty { path }
