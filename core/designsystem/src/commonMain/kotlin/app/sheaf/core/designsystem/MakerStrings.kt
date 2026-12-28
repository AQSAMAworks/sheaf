// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

import app.sheaf.core.model.Hint

/** What a hint says, and what its button does where it has one of its own. */
data class HintWords(val title: String, val text: String, val action: String? = null)

/**
 * What passes between a person and the people who make Sheaf: updates, feedback, what is sent and what isn't, support; and
 * the first and the worst moments with the app, the welcome and the rescue. Part of [SheafStrings].
 */
interface MakerStrings {
    // About
    val copyVersion: String
    fun builtOn(day: Int, month: Int, year: Int): String
    fun developerSteps(left: Int): String
    val developerFound: String
    val groupProject: String
    val sourceCode: String
    val sourceCodeHint: String
    val privacyPolicy: String
    val privacyPolicyHint: String
    val licencesUsed: String
    val licencesUsedHint: String

    // Support
    val groupSupport: String
    val sendThanks: String
    val sendThanksHint: String
    val starOnGitHub: String
    val starOnGitHubHint: String
    val donate: String
    val donateHint: String
    val supportTitle: String
    val supportText: String
    val supportAction: String

    // Updates
    val groupUpdates: String
    val updateNow: String
    val updateNewest: String
    val updateChecking: String
    fun updateOffered(version: String, bytes: Long): String
    fun updateComing(version: String, percent: Int): String
    fun updateReady(version: String): String
    val updateReadyHint: String
    val updateInstalling: String
    val updateOffline: String
    val updateDamaged: String
    val updateRefused: String
    val updateFromElsewhere: String
    val updateCheck: String
    val updateFetch: String
    val updateInstall: String
    val checkUpdates: String
    val checkUpdatesHint: String
    val tryBetas: String
    val tryBetasHint: String
    val updateByItself: String
    val updateByItselfHint: String
    val whatsNew: String
    fun updatedTo(version: String): String

    // What is sent
    val groupSharing: String
    val shareUsage: String
    val shareUsageHint: String
    val shareCrashes: String
    val shareCrashesHint: String
    val whatWasSent: String
    val whatWasSentHint: String
    val nothingSent: String
    val nothingLeaves: String
    val crashedTitle: String
    val crashedText: String
    val seeReport: String
    val sendReport: String
    val dontSend: String
    val reportSent: String
    val reportWaits: String

    // Feedback
    val pageFeedback: String
    val feedbackIntro: String
    val writeFeedback: String
    val writeFeedbackHint: String

    /** In the order of `FeedbackKind`: a problem, a request, an opinion, thanks. */
    val feedbackKinds: List<String>

    /** What the empty page says, for each of them. */
    val feedbackPrompts: List<String>

    /** In the order of `FeedbackStatus`: waiting, sent, seen, planned, done, declined. */
    val feedbackStatuses: List<String>
    fun feedbackAbout(what: String): String
    val feedbackAlongside: String
    val feedbackNoAccount: String
    val feedbackPicture: String
    val addPicture: String
    val coverParts: String
    val coverPartsHint: String
    val takePictureOut: String
    val send: String
    val sendingMessage: String
    val messageSent: String
    val messageWaits: String
    val throwMessageAway: String
    val noFeedbackYet: String
    val noFeedbackYetHint: String
    val yourMessage: String
    val fromSheaf: String
    val writeMore: String
    val couldNotSend: String
    val deleteMessage: String
    val deleteMessageHint: String
    val couldNotDelete: String
    val draftWaits: String
    val answerCame: String
    val open: String
    val shakeToWrite: String
    val shakeToWriteHint: String
    val whatDoYouThink: String

    // The first screen
    val welcomeLine: String
    val welcomeStart: String
    val welcomeRestore: String
    val welcomeSharing: String
    val welcomeSharingAsk: String
    val learnTitle: String

    /** The note that shows Sheaf by being used, as Markdown: [learnSteps] are its to-dos. */
    val learnIntro: String

    /** In the order of `LearnStep`. */
    val learnSteps: List<String>
    val learnEnd: String

    /** On the row that makes the note again. */
    val learnAgainHint: String

    // For the Developer page
    val breakIt: String
    val breakItHint: String

    // Hints
    fun hint(hint: Hint): HintWords
    val gotIt: String
    val notNow: String

    // When the app can't open
    val rescueTitle: String
    val rescueText: String
    val rescueSave: String
    val rescueSaving: String
    val rescueSaved: String
    val rescueNotSaved: String
    val rescuePlain: String
    val rescueRetry: String

    // From other apps
    val importKeep: String
    val importKeepHint: String
    val notFromKeep: String
    val keepArchive: String

    // On the home screen
    val widgetEmpty: String
    val widgetHidden: String
}

internal object EnglishMakerStrings : MakerStrings {
    override val copyVersion = "Tap to copy"
    override fun builtOn(day: Int, month: Int, year: Int) = "Built on ${EnglishMonths[month - 1]} $day, $year"
    override fun developerSteps(left: Int) = if (left == 1) "One more tap for the Developer page" else "$left more taps for the Developer page"
    override val developerFound = "The Developer page is in settings now"
    override val groupProject = "The project"
    override val sourceCode = "Source code"
    override val sourceCodeHint = "All of Sheaf is open, to read and to change"
    override val privacyPolicy = "Privacy policy"
    override val privacyPolicyHint = "What Sheaf sends, what it never does, and where it is kept"
    override val licencesUsed = "Fonts and libraries"
    override val licencesUsedHint = "The work of others that Sheaf is made with, and its licences"

    override val groupSupport = "Support Sheaf"
    override val sendThanks = "Send thanks"
    override val sendThanksHint = "With a few words if you like. They are read."
    override val starOnGitHub = "Star it on GitHub"
    override val starOnGitHubHint = "So that others can find it"
    override val donate = "Donate"
    override val donateHint = "It pays for the work. Nothing in Sheaf is locked behind it."
    override val supportTitle = "A month with Sheaf"
    override val supportText = "If it has been of use, there are small ways to help it along. This won’t be asked again."
    override val supportAction = "Have a look"

    override val groupUpdates = "Updates"
    override val updateNow = "Sheaf’s updates"
    override val updateNewest = "You have the newest version"
    override val updateChecking = "Looking…"
    override fun updateOffered(version: String, bytes: Long) = "Version $version is out, ${size(bytes, "KB", "MB")}"
    override fun updateComing(version: String, percent: Int) = "Downloading $version, $percent%"
    override fun updateReady(version: String) = "Version $version is ready"
    override val updateReadyHint = "It takes a few seconds. Your notes stay as they are."
    override val updateInstalling = "Installing…"
    override val updateOffline = "Couldn’t reach GitHub. Try again with a connection."
    override val updateDamaged = "What was downloaded isn’t what was announced, so it was thrown away."
    override val updateRefused = "Android didn’t install it. It may need more free space, or your permission."
    override val updateFromElsewhere = "Updates come from where you installed Sheaf"
    override val updateCheck = "Check now"
    override val updateFetch = "Download"
    override val updateInstall = "Install"
    override val checkUpdates = "Look for updates"
    override val checkUpdatesHint = "About once a day, downloaded over Wi-Fi"
    override val tryBetas = "Get betas"
    override val tryBetasHint = "New versions sooner, with a few rough edges"
    override val updateByItself = "Install by itself"
    override val updateByItselfHint = "While Sheaf is out of sight, where Android allows it"
    override val whatsNew = "What’s new"
    override fun updatedTo(version: String) = "Sheaf is now $version"

    override val groupSharing = "What Sheaf sends"
    override val shareUsage = "Anonymous usage numbers"
    override val shareUsageHint = "What is used, how often and how fast. Never your notes, their titles, tags or pictures."
    override val shareCrashes = "Crash reports"
    override val shareCrashesHint = "Where Sheaf broke, so that it can be mended"
    override val whatWasSent = "What was sent"
    override val whatWasSentHint = "Everything this device sent, word for word"
    override val nothingSent = "Nothing was sent from here yet."
    override val nothingLeaves = "Your notes leave this device only when you share them or turn on sync."
    override val crashedTitle = "Sheaf closed by itself"
    override val crashedText = "A report of where it broke would help. It holds nothing from your notes."
    override val seeReport = "See it"
    override val sendReport = "Send report"
    override val dontSend = "Don’t send"
    override val reportSent = "Sent. Thank you."
    override val reportWaits = "Couldn’t be sent now"

    override val pageFeedback = "Feedback"
    override val feedbackIntro = "Whatever you write here reaches the people who make Sheaf, and their answer comes back here."
    override val writeFeedback = "Write to us"
    override val writeFeedbackHint = "A problem, a wish or a thought"
    override val feedbackKinds = listOf("Problem", "Wish", "Opinion", "Thanks")
    override val feedbackPrompts = listOf(
        "What happened, and what did you expect?",
        "What would you like to be able to do?",
        "What do you think? Say it as it is.",
        "A few words, or none at all.",
    )
    override val feedbackStatuses = listOf("Waiting for a connection", "Sent", "Read", "Planned", "Done", "Won’t be done")
    override fun feedbackAbout(what: String) = "About: $what"
    override val feedbackAlongside = "What goes along with it"
    override val feedbackNoAccount = "No account and no email. Only the people who make Sheaf read this."
    override val feedbackPicture = "A picture of the screen, which goes along with the message"
    override val addPicture = "Add a picture"
    override val coverParts = "Cover parts"
    override val coverPartsHint = "Draw over what nobody should see"
    override val takePictureOut = "Take the picture out"
    override val send = "Send"
    override val sendingMessage = "Sending…"
    override val messageSent = "Sent. The answer will come here."
    override val messageWaits = "Kept. It goes as soon as there is a connection."
    override val throwMessageAway = "Throw it away"
    override val noFeedbackYet = "Nothing written yet"
    override val noFeedbackYetHint = "What you write stays here, with the answers to it."
    override val yourMessage = "You"
    override val fromSheaf = "Sheaf"
    override val writeMore = "Say something more"
    override val couldNotSend = "Couldn’t be sent. Try again with a connection."
    override val deleteMessage = "Delete this message?"
    override val deleteMessageHint = "It is deleted here and where it was sent."
    override val couldNotDelete = "Couldn’t be deleted there. Try again with a connection."
    override val draftWaits = "A message you haven’t sent"
    override val answerCame = "Sheaf has answered you"
    override val open = "Open"
    override val shakeToWrite = "Shake to write to us"
    override val shakeToWriteHint = "Takes a picture of the screen along, which you see first"
    override val whatDoYouThink = "What do you think of it?"

    override val welcomeLine = "Write it down now. Find it later."
    override val welcomeStart = "Start writing"
    override val welcomeRestore = "Bring back my notes"
    override val welcomeSharing = "Sheaf sends anonymous usage numbers and crash reports to get better. It never sends your notes."
    override val welcomeSharingAsk = "Help Sheaf get better with anonymous usage numbers and crash reports. It never sends your notes."
    override val learnTitle = "Get to know Sheaf"
    override val learnIntro = "This is an ordinary note. Each line ticks itself once you have done it."
    override val learnSteps = listOf(
        "Write a note of your own with the round button",
        "Tick this one yourself",
        "Pin a note: swipe its row, or hold it",
        "Put a picture into a note with the paper clip",
        "Find a note by a word in it",
        "Put a note into a folder",
    )
    override val learnEnd = "Done? Delete it, or keep it. You will find it again in the settings under About."
    override val learnAgainHint = "A note that shows what Sheaf can do, by doing it"
    override val breakIt = "Break the app"
    override val breakItHint = "It closes at once, and the report shows whether crashes arrive"

    override fun hint(hint: Hint) = when (hint) {
        Hint.Swipe -> HintWords("Rows can be swiped", "One way pins a note, the other puts it in the trash.")
        Hint.Templates -> HintWords("Hold the round button", "For a checklist, a drawing or a template instead of an empty note.")
        Hint.SelectMany -> HintWords("Several at once", "Hold a note to pick it, then slide over the others.")
        Hint.Sums -> HintWords("Sheaf can work it out", "End a line such as 12 × 4 with = and the answer comes.")
        Hint.NoteLook -> HintWords("A note can have a look of its own", "Its colour, its paper and its writing are behind the palette at the top.")
        Hint.Backup -> HintWords("Your notes are only here", "A backup takes a moment, or Sheaf can make one by itself.", action = "Backups")
        Hint.Shake -> HintWords("Something wrong?", "Shake the phone and tell us. A picture of the screen goes along if you like.")
    }
    override val gotIt = "Got it"
    override val notNow = "Not now"

    override val rescueTitle = "Sheaf keeps closing"
    override val rescueText = "Your notes are still on this phone. You can save a copy of them now, and then try one of these."
    override val rescueSave = "Save my notes"
    override val rescueSaving = "Saving…"
    override val rescueSaved = "Saved. The copy is where you put it."
    override val rescueNotSaved = "They couldn’t be saved"
    override val rescuePlain = "Open without experiments"
    override val rescueRetry = "Open Sheaf"

    override val importKeep = "From Google Keep…"
    override val importKeepHint = "The ZIP that takeout.google.com makes of your Keep notes"
    override val notFromKeep = "There are no Keep notes in this file"
    override val keepArchive = "Archive"

    override val widgetEmpty = "Nothing here yet. Tap + to write."
    override val widgetHidden = "Sheaf is locked"
}

internal val EnglishMonths = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

internal object ArabicMakerStrings : MakerStrings {
    override val copyVersion = "المس للنسخ"
    override fun builtOn(day: Int, month: Int, year: Int) = "بُني في \u2066$year/$month/$day\u2069"
    override fun developerSteps(left: Int) = when (arabicPlural(left.toLong())) {
        ArabicPlural.Zero, ArabicPlural.One -> "بقيت لمسة واحدة لصفحة المطور"
        ArabicPlural.Two -> "بقيت لمستان لصفحة المطور"
        ArabicPlural.Few -> "بقيت $left لمسات لصفحة المطور"
        ArabicPlural.Many, ArabicPlural.Other -> "بقيت $left لمسة لصفحة المطور"
    }
    override val developerFound = "صارت صفحة المطور في الإعدادات"
    override val groupProject = "المشروع"
    override val sourceCode = "الشيفرة المصدرية"
    override val sourceCodeHint = "Sheaf مفتوح كله، للقراءة والتعديل"
    override val privacyPolicy = "سياسة الخصوصية"
    override val privacyPolicyHint = "ما يرسله Sheaf، وما لا يرسله أبدًا، وأين يُحفظ"
    override val licencesUsed = "الخطوط والمكتبات"
    override val licencesUsedHint = "عمل الآخرين الذي صُنع Sheaf به، ورخصه"

    override val groupSupport = "ادعم Sheaf"
    override val sendThanks = "أرسل شكرًا"
    override val sendThanksHint = "مع كلمات قليلة إن شئت، فهي تُقرأ."
    override val starOnGitHub = "ضع له نجمة على GitHub"
    override val starOnGitHubHint = "ليجده غيرك"
    override val donate = "تبرّع"
    override val donateHint = "يعين على العمل، ولا شيء في Sheaf مقفل خلفه."
    override val supportTitle = "شهر مع Sheaf"
    override val supportText = "إن كان قد نفعك فهناك طرق صغيرة لدعمه. لن يُطلب هذا مرة أخرى."
    override val supportAction = "أرني"

    override val groupUpdates = "التحديثات"
    override val updateNow = "تحديثات Sheaf"
    override val updateNewest = "لديك أحدث إصدار"
    override val updateChecking = "جارٍ البحث…"
    override fun updateOffered(version: String, bytes: Long) = "صدر الإصدار \u2066$version\u2069، ${size(bytes, "ك.ب", "م.ب")}"
    override fun updateComing(version: String, percent: Int) = "جارٍ تنزيل \u2066$version\u2069، \u2066$percent%\u2069"
    override fun updateReady(version: String) = "الإصدار \u2066$version\u2069 جاهز"
    override val updateReadyHint = "يستغرق ثواني، وتبقى ملاحظاتك كما هي."
    override val updateInstalling = "جارٍ التثبيت…"
    override val updateOffline = "تعذّر الوصول إلى GitHub. حاول مجددًا عند توفر اتصال."
    override val updateDamaged = "ما نُزّل يختلف عما أُعلن، لذلك حُذف."
    override val updateRefused = "لم يثبّته أندرويد. ربما يحتاج إلى مساحة أكبر أو إلى إذنك."
    override val updateFromElsewhere = "تأتي التحديثات من حيث ثبّتَّ Sheaf"
    override val updateCheck = "ابحث الآن"
    override val updateFetch = "نزّل"
    override val updateInstall = "ثبّت"
    override val checkUpdates = "البحث عن تحديثات"
    override val checkUpdatesHint = "مرة في اليوم تقريبًا، والتنزيل عبر Wi-Fi"
    override val tryBetas = "النسخ التجريبية"
    override val tryBetasHint = "إصدارات جديدة أبكر، وفيها بعض النواقص"
    override val updateByItself = "التثبيت تلقائيًا"
    override val updateByItselfHint = "حين لا يكون Sheaf أمامك، وحيث يسمح أندرويد"
    override val whatsNew = "ما الجديد"
    override fun updatedTo(version: String) = "صار Sheaf بالإصدار \u2066$version\u2069"

    override val groupSharing = "ما يرسله Sheaf"
    override val shareUsage = "أرقام استخدام مجهولة"
    override val shareUsageHint = "ما يُستخدم وكم مرة وبأي سرعة. لا تُرسل ملاحظاتك ولا عناوينها ولا وسومها ولا صورها أبدًا."
    override val shareCrashes = "تقارير الأعطال"
    override val shareCrashesHint = "الموضع الذي تعطل فيه Sheaf، ليُصلَح"
    override val whatWasSent = "ما أُرسل"
    override val whatWasSentHint = "كل ما أرسله هذا الجهاز حرفيًا"
    override val nothingSent = "لم يُرسل شيء من هنا بعد."
    override val nothingLeaves = "لا تغادر ملاحظاتك هذا الجهاز إلا إذا شاركتها أو فعّلت المزامنة."
    override val crashedTitle = "أُغلق Sheaf من تلقاء نفسه"
    override val crashedText = "يفيدنا تقرير عن موضع العطل، وليس فيه شيء من ملاحظاتك."
    override val seeReport = "اعرضه"
    override val sendReport = "أرسل التقرير"
    override val dontSend = "لا ترسله"
    override val reportSent = "أُرسل. شكرًا لك."
    override val reportWaits = "تعذّر الإرسال الآن"

    override val pageFeedback = "الملاحظات والآراء"
    override val feedbackIntro = "ما تكتبه هنا يصل إلى من يصنعون Sheaf، ويعود ردهم إليك هنا."
    override val writeFeedback = "اكتب لنا"
    override val writeFeedbackHint = "مشكلة أو طلب أو رأي"
    override val feedbackKinds = listOf("مشكلة", "طلب", "رأي", "شكر")
    override val feedbackPrompts = listOf(
        "ماذا حدث؟ وماذا كنت تتوقع؟",
        "ما الذي تود أن تستطيع فعله؟",
        "ما رأيك؟ قله كما هو.",
        "كلمات قليلة، أو بلا كلمات.",
    )
    override val feedbackStatuses = listOf("بانتظار اتصال", "أُرسلت", "قُرئت", "ستُنفَّذ", "تمّت", "لن تُنفَّذ")
    override fun feedbackAbout(what: String) = "عن: $what"
    override val feedbackAlongside = "ما يُرسل معها"
    override val feedbackNoAccount = "بلا حساب ولا بريد. لا يقرأ هذا إلا من يصنعون Sheaf."
    override val feedbackPicture = "صورة للشاشة تُرسل مع الرسالة"
    override val addPicture = "أضف صورة"
    override val coverParts = "أخفِ أجزاء"
    override val coverPartsHint = "ارسم فوق ما لا ينبغي أن يُرى"
    override val takePictureOut = "أزل الصورة"
    override val send = "أرسل"
    override val sendingMessage = "جارٍ الإرسال…"
    override val messageSent = "أُرسلت. سيصل الرد إلى هنا."
    override val messageWaits = "حُفظت، وستُرسل عند توفر اتصال."
    override val throwMessageAway = "تخلّص منها"
    override val noFeedbackYet = "لم تكتب شيئًا بعد"
    override val noFeedbackYetHint = "يبقى ما تكتبه هنا مع الردود عليه."
    override val yourMessage = "أنت"
    override val fromSheaf = "Sheaf"
    override val writeMore = "أضف شيئًا"
    override val couldNotSend = "تعذّر الإرسال. حاول مجددًا عند توفر اتصال."
    override val deleteMessage = "أتحذف هذه الرسالة؟"
    override val deleteMessageHint = "تُحذف من هنا ومن حيث أُرسلت."
    override val couldNotDelete = "تعذّر حذفها هناك. حاول مجددًا عند توفر اتصال."
    override val draftWaits = "رسالة لم ترسلها بعد"
    override val answerCame = "رد عليك Sheaf"
    override val open = "افتح"
    override val shakeToWrite = "هز الهاتف لتكتب لنا"
    override val shakeToWriteHint = "تُرفق صورة للشاشة، وتراها أنت أولًا"
    override val whatDoYouThink = "ما رأيك فيها؟"

    override val welcomeLine = "اكتبها الآن، وجِدها لاحقًا."
    override val welcomeStart = "ابدأ الكتابة"
    override val welcomeRestore = "استعد ملاحظاتي"
    override val welcomeSharing = "يرسل Sheaf أرقام استخدام مجهولة وتقارير أعطال لتحسينه، ولا يرسل ملاحظاتك أبدًا."
    override val welcomeSharingAsk = "ساعد على تحسين Sheaf بأرقام استخدام مجهولة وتقارير أعطال. لا يرسل ملاحظاتك أبدًا."
    override val learnTitle = "تعرّف على Sheaf"
    override val learnIntro = "هذه ملاحظة عادية، ويُعلَّم كل سطر فيها من تلقاء نفسه حين تفعل ما فيه."
    override val learnSteps = listOf(
        "اكتب ملاحظة لك من الزر المستدير",
        "علّم هذا السطر بنفسك",
        "ثبّت ملاحظة: اسحب سطرها، أو اضغط عليها مطولًا",
        "ضع صورة في ملاحظة من مشبك الورق",
        "جِد ملاحظة بكلمة فيها",
        "ضع ملاحظة في مجلد",
    )
    override val learnEnd = "انتهيت؟ احذفها أو أبقها. تجدها مجددًا في الإعدادات ضمن «حول التطبيق»."
    override val learnAgainHint = "ملاحظة تريك ما يفعله Sheaf، بأن تفعله"
    override val breakIt = "عطّل التطبيق"
    override val breakItHint = "يُغلق فورًا، ويُعرف من التقرير إن كانت الأعطال تصل"

    override fun hint(hint: Hint) = when (hint) {
        Hint.Swipe -> HintWords("يمكن سحب السطور", "في اتجاه تُثبَّت الملاحظة، وفي الآخر تذهب إلى المحذوفات.")
        Hint.Templates -> HintWords("اضغط مطولًا على الزر المستدير", "لقائمة مهام أو رسمة أو قالب بدل ملاحظة فارغة.")
        Hint.SelectMany -> HintWords("عدة ملاحظات معًا", "اضغط مطولًا على ملاحظة لتحديدها، ثم مرّر على غيرها.")
        Hint.Sums -> HintWords("يحسب Sheaf عنك", "أنهِ سطرًا مثل \u206612 × 4\u2069 بعلامة = فيأتي الجواب.")
        Hint.NoteLook -> HintWords("للملاحظة مظهر خاص بها", "لونها وورقها وخطها خلف لوحة الألوان في الأعلى.")
        Hint.Backup -> HintWords("ملاحظاتك هنا فقط", "النسخ الاحتياطي لحظة، ويستطيع Sheaf أن يفعله تلقائيًا.", action = "النسخ الاحتياطي")
        Hint.Shake -> HintWords("هل من خلل؟", "هز الهاتف وأخبرنا، ومعه صورة للشاشة إن شئت.")
    }
    override val gotIt = "فهمت"
    override val notNow = "ليس الآن"

    override val rescueTitle = "يُغلق Sheaf باستمرار"
    override val rescueText = "ما زالت ملاحظاتك على هذا الهاتف. احفظ نسخة منها الآن، ثم جرّب أحد هذه الخيارات."
    override val rescueSave = "احفظ ملاحظاتي"
    override val rescueSaving = "جارٍ الحفظ…"
    override val rescueSaved = "حُفظت النسخة حيث وضعتها."
    override val rescueNotSaved = "تعذّر حفظها"
    override val rescuePlain = "افتح بلا تجارب"
    override val rescueRetry = "افتح Sheaf"

    override val importKeep = "من Google Keep…"
    override val importKeepHint = "ملف ZIP الذي يصنعه takeout.google.com من ملاحظات Keep"
    override val notFromKeep = "لا توجد ملاحظات Keep في هذا الملف"
    override val keepArchive = "الأرشيف"

    override val widgetEmpty = "لا شيء هنا بعد. المس + لتكتب."
    override val widgetHidden = "Sheaf مقفل"
}
