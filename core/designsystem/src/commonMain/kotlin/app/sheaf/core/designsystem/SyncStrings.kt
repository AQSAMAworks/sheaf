// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

/** Syncing notes between devices. Part of [SheafStrings]. */
interface SyncStrings {
    val sync: String

    /** Under "Sync" in settings while it is off. */
    val syncOff: String

    // Choosing a place
    val syncIntroTitle: String
    val syncIntro: String

    /** What happens when both sides already have notes. */
    val syncMerges: String
    val syncWhere: String
    val syncWebDav: String
    val syncWebDavHint: String
    val syncDrive: String
    val syncDriveHint: String
    val syncDriveNotSetUp: String
    val syncFolder: String
    val syncFolderHint: String
    val syncWaitingForBrowser: String

    /** What the browser shows once the sign-in is done. */
    val syncSignedIn: String

    // The WebDAV form
    val syncServerAddress: String
    val syncServerAddressExample: String
    val syncServerAddressHint: String
    val syncUser: String
    val syncPassword: String
    val syncPasswordHint: String
    val syncShowPassword: String
    val syncHidePassword: String
    val syncConnect: String
    val syncConnecting: String

    // How it goes
    val syncDone: String

    /** The headline when a sync finished and left some files alone. */
    val syncDonePartly: String
    val syncNotYet: String
    val syncLooking: String
    fun syncReceiving(done: Int, total: Int): String
    fun syncSending(done: Int, total: Int): String

    fun syncLast(elapsed: Elapsed): String
    fun syncSkipped(files: Int): String
    fun syncNewer(files: Int): String
    fun syncRefused(files: Int): String
    val syncNow: String
    val syncStop: String
    val syncSignInAgain: String
    val syncChooseFolder: String

    // Options
    val syncAutomatic: String
    val syncAutomaticHint: String
    val syncUnmetered: String
    val syncUnmeteredHint: String

    /** Who is signed in, under the server's name. */
    fun syncSignedInAs(user: String): String
    val syncChangePlace: String
    val syncDisconnect: String
    val syncDisconnectTitle: String
    val syncDisconnectBody: String

    // What went wrong: a few words for a heading, then what to do about it
    val syncOfflineTitle: String
    val syncOffline: String
    val syncWrongPasswordTitle: String
    val syncWrongPassword: String
    val syncSignInNeededTitle: String
    val syncSignInNeeded: String
    val syncNoPermissionTitle: String
    val syncNoPermission: String
    val syncStorageFullTitle: String
    val syncStorageFull: String
    val syncServerTroubleTitle: String
    val syncServerTrouble: String
    val syncNotWebDavTitle: String
    val syncNotWebDav: String
    val syncBadAddressTitle: String
    val syncBadAddress: String
    val syncNotSecureTitle: String
    val syncNotSecure: String
    val syncBadCertificateTitle: String
    val syncBadCertificate: String
    val syncMovedTitle: String
    fun syncMoved(host: String): String
    val syncSignInUnsupportedTitle: String
    val syncSignInUnsupported: String
    val syncFolderMissingTitle: String
    val syncFolderMissing: String
    val syncProtect: String
    val syncProtectOn: String
    val syncProtectOff: String
    val syncProtectTitle: String
    val syncProtectBody: String
    val syncProtectLost: String
    val syncUnlockTitle: String
    val syncUnlockBody: String
    val syncNewPasswordBody: String
    val syncProtectPassword: String
    val syncProtectAgain: String
    val syncProtectDiffers: String
    val syncProtectShort: String
    val syncProtectSuggest: String
    val syncProtectDo: String
    val syncUnlock: String
    val syncProtectChange: String
    val syncProtecting: String
    val syncKeyNeededTitle: String
    val syncKeyNeeded: String
    val syncWrongKeyTitle: String
    val syncWrongKey: String
    val syncThisDeviceTitle: String
    val syncThisDevice: String
}

internal object EnglishSyncStrings : SyncStrings {
    override val sync = "Sync"
    override val syncOff = "Off. Notes stay on this device only."

    override val syncIntroTitle = "The same notes on every device"
    override val syncIntro = "Choose a place you already have, and Sheaf keeps your notes, folders and pictures there. " +
        "Change a note on two devices at once and both changes are kept."
    override val syncMerges = "If there are already notes in that place, they join the ones here. Nothing is replaced."
    override val syncWhere = "Where to sync"
    override val syncWebDav = "Nextcloud or WebDAV"
    override val syncWebDavHint = "Your own server, ownCloud, or a NAS"
    override val syncDrive = "Google Drive"
    override val syncDriveHint = "In a hidden folder of its own. Sheaf can’t see your other files."
    override val syncDriveNotSetUp = "Not set up in this copy of Sheaf. Whoever builds the app has to register it with Google first."
    override val syncFolder = "A folder"
    override val syncFolderHint = "One that Syncthing or another program keeps the same on your devices"
    override val syncWaitingForBrowser = "Sign in with your browser, then come back here."
    override val syncSignedIn = "You can close this page and go back to Sheaf."

    override val syncServerAddress = "Server address"
    override val syncServerAddressExample = "cloud.example.com"
    override val syncServerAddressHint = "For Nextcloud and ownCloud, the site’s address is enough."
    override val syncUser = "User name"
    override val syncPassword = "Password"
    override val syncPasswordHint = "With Nextcloud, use an app password: it makes one under Settings, Security. Sheaf then never needs your main one."
    override val syncShowPassword = "Show password"
    override val syncHidePassword = "Hide password"
    override val syncConnect = "Connect"
    override val syncConnecting = "Connecting…"

    override val syncDone = "Everything is in sync"
    override val syncDonePartly = "In sync, except some files"
    override val syncNotYet = "Ready to sync"
    override val syncLooking = "Looking for changes…"
    override fun syncReceiving(done: Int, total: Int) = if (total == 0) "Receiving…" else "Receiving $done of $total"
    override fun syncSending(done: Int, total: Int) = if (total == 0) "Sending…" else "Sending $done of $total"
    override fun syncLast(elapsed: Elapsed) = when (elapsed) {
        Elapsed.JustNow -> "Last synced just now"
        Elapsed.Yesterday -> "Last synced yesterday"
        else -> "Last synced ${EnglishStrings.ago(elapsed)} ago"
    }
    override fun syncSkipped(files: Int) =
        if (files == 1) "One file couldn’t be read and was left alone." else "$files files couldn’t be read and were left alone."
    override fun syncNewer(files: Int) = "Some notes come from a newer Sheaf. Update the app here to see them."
    override fun syncRefused(files: Int) =
        if (files == 1) "One file is bigger than the server takes, so it stays only here." else "$files files are bigger than the server takes, so they stay only here."
    override val syncNow = "Sync now"
    override val syncStop = "Stop"
    override val syncSignInAgain = "Sign in again"
    override val syncChooseFolder = "Choose the folder"

    override val syncAutomatic = "Sync by itself"
    override val syncAutomaticHint = "When you open Sheaf, and shortly after you write"
    override val syncUnmetered = "Only on Wi-Fi"
    override val syncUnmeteredHint = "Sync now still works on mobile data"
    override fun syncSignedInAs(user: String) = "Signed in as $user"
    override val syncChangePlace = "Use another place"
    override val syncDisconnect = "Disconnect"
    override val syncDisconnectTitle = "Stop syncing here?"
    override val syncDisconnectBody = "Your notes stay on this device, and the copies in the other place stay there too. " +
        "Changes just stop travelling. You can connect again whenever you like."

    override val syncOfflineTitle = "Couldn’t reach it"
    override val syncOffline = "Check the connection. Sheaf will try again by itself, and your notes are safe here meanwhile."
    override val syncWrongPasswordTitle = "Name or password not accepted"
    override val syncWrongPassword = "Check both for typing mistakes. If your account uses two-step sign-in, only an app password works."
    override val syncSignInNeededTitle = "Sign in again"
    override val syncSignInNeeded = "This device no longer has access. Your notes are safe here, and sync goes on once you sign in."
    override val syncNoPermissionTitle = "Not allowed to write there"
    override val syncNoPermission = "The sign-in works, but Sheaf can’t save files in that place. Choose another folder, or allow it there."
    override val syncStorageFullTitle = "No space left there"
    override val syncStorageFull = "Free some space in that place. New changes wait here until then."
    override val syncServerTroubleTitle = "The server has a problem"
    override val syncServerTrouble = "It answered with an error of its own. Sheaf will try again in a while."
    override val syncNotWebDavTitle = "No WebDAV folder at that address"
    override val syncNotWebDav = "Something answers there, but it isn’t a folder Sheaf can use. " +
        "In Nextcloud, the exact address is in Files, under Files settings, WebDAV."
    override val syncBadAddressTitle = "That address doesn’t work"
    override val syncBadAddress = "It should look like cloud.example.com or https://example.com/dav."
    override val syncNotSecureTitle = "That connection isn’t private"
    override val syncNotSecure = "Over http, anyone along the way could read your password. Use an https address. Plain http works only inside your home network."
    override val syncBadCertificateTitle = "Can’t be sure it’s your server"
    override val syncBadCertificate = "This device doesn’t trust the server’s certificate, so nothing was sent. " +
        "It may have expired, or the server made its own."
    override val syncMovedTitle = "The server sends elsewhere"
    override fun syncMoved(host: String) = "It points to $host. Your password wasn’t sent there. If that is your server too, enter that address."
    override val syncSignInUnsupportedTitle = "Sheaf can’t sign in there"
    override val syncSignInUnsupported = "The server or this device needs a way to sign in that Sheaf doesn’t have."
    override val syncFolderMissingTitle = "The folder isn’t there"
    override val syncFolderMissing = "It may have been moved or renamed, or its drive isn’t connected. Bring it back, or choose the folder again."
    override val syncProtect = "End-to-end encryption"
    override val syncProtectOn = "On. Only your devices can read what is there"
    override val syncProtectOff = "Off. Whoever runs the other place could read your notes"
    override val syncProtectTitle = "Lock your notes before they leave"
    override val syncProtectBody = "Notes and pictures are encrypted on this device with a password only you know. The other place keeps them without being able to read them. Your other devices will ask for the password once."
    override val syncProtectLost = "Nobody can give you this password back. Write it down somewhere safe: with a lost device and a forgotten password, the notes there can’t be opened."
    override val syncUnlockTitle = "These notes are encrypted"
    override val syncUnlockBody = "Type the password you chose on your other device. This device remembers it from then on."
    override val syncNewPasswordBody = "Your devices go on as they are. Only a new one will need the new password."
    override val syncProtectPassword = "Encryption password"
    override val syncProtectAgain = "The same password again"
    override val syncProtectDiffers = "The two aren’t the same"
    override val syncProtectShort = "At least 10 characters"
    override val syncProtectSuggest = "Make one for me"
    override val syncProtectDo = "Encrypt"
    override val syncUnlock = "Unlock"
    override val syncProtectChange = "Change password"
    override val syncProtecting = "Working…"
    override val syncKeyNeededTitle = "This place is encrypted"
    override val syncKeyNeeded = "Type its password and this device goes on syncing."
    override val syncWrongKeyTitle = "That password doesn’t open it"
    override val syncWrongKey = "Check the letters and try again. It is the encryption password, not the one for the server."
    override val syncThisDeviceTitle = "Something went wrong on this device"
    override val syncThisDevice = "Sheaf couldn’t read or store its own files. Check that there is free space here."
}

internal object ArabicSyncStrings : SyncStrings {
    override val sync = "المزامنة"
    override val syncOff = "متوقفة. ملاحظاتك على هذا الجهاز فقط."

    override val syncIntroTitle = "ملاحظاتك نفسها على كل أجهزتك"
    override val syncIntro = "اختر مكانًا تملكه، ويحفظ Sheaf ملاحظاتك ومجلداتك وصورك فيه. " +
        "وإن عدّلت الملاحظة على جهازين في الوقت نفسه، يبقى التعديلان معًا."
    override val syncMerges = "إن كانت في ذلك المكان ملاحظات من قبل، تنضم إلى الموجودة هنا ولا يُستبدل شيء."
    override val syncWhere = "مكان المزامنة"
    override val syncWebDav = "Nextcloud أو WebDAV"
    override val syncWebDavHint = "خادمك الخاص أو ownCloud أو قرص الشبكة المنزلي"
    override val syncDrive = "Google Drive"
    override val syncDriveHint = "في مجلد مخفي خاص به، ولا يرى Sheaf ملفاتك الأخرى."
    override val syncDriveNotSetUp = "غير مهيأ في هذه النسخة من Sheaf. على من يبني التطبيق أن يسجله لدى Google أولًا."
    override val syncFolder = "مجلد"
    override val syncFolderHint = "مجلد يبقيه Syncthing أو برنامج آخر متطابقًا على أجهزتك"
    override val syncWaitingForBrowser = "سجّل الدخول في المتصفح ثم ارجع إلى هنا."
    override val syncSignedIn = "يمكنك إغلاق هذه الصفحة والرجوع إلى Sheaf."

    override val syncServerAddress = "عنوان الخادم"
    override val syncServerAddressExample = "cloud.example.com"
    override val syncServerAddressHint = "مع Nextcloud و ownCloud يكفي عنوان الموقع."
    override val syncUser = "اسم المستخدم"
    override val syncPassword = "كلمة المرور"
    override val syncPasswordHint = "مع Nextcloud استخدم كلمة مرور للتطبيق، ينشئها لك من الإعدادات ثم الأمان، فلا يحتاج Sheaf إلى كلمة مرورك الأساسية."
    override val syncShowPassword = "إظهار كلمة المرور"
    override val syncHidePassword = "إخفاء كلمة المرور"
    override val syncConnect = "اتصال"
    override val syncConnecting = "جارٍ الاتصال…"

    override val syncDone = "كل شيء متزامن"
    override val syncDonePartly = "تمت المزامنة إلا بعض الملفات"
    override val syncNotYet = "جاهز للمزامنة"
    override val syncLooking = "يبحث عن تغييرات…"
    override fun syncReceiving(done: Int, total: Int) = if (total == 0) "يستلم…" else "يستلم $done من $total"
    override fun syncSending(done: Int, total: Int) = if (total == 0) "يرسل…" else "يرسل $done من $total"
    override fun syncLast(elapsed: Elapsed) = "آخر مزامنة " + when (elapsed) {
        Elapsed.JustNow -> "الآن"
        Elapsed.Yesterday -> "أمس"
        else -> ArabicStrings.ago(elapsed)
    }
    override fun syncSkipped(files: Int) = when (arabicPlural(files.toLong())) {
        ArabicPlural.Zero, ArabicPlural.One -> "تعذرت قراءة ملف واحد فتُرك كما هو."
        ArabicPlural.Two -> "تعذرت قراءة ملفين فتُركا كما هما."
        ArabicPlural.Few -> "تعذرت قراءة $files ملفات فتُركت كما هي."
        ArabicPlural.Many -> "تعذرت قراءة $files ملفًا فتُركت كما هي."
        ArabicPlural.Other -> "تعذرت قراءة $files ملف فتُركت كما هي."
    }
    override fun syncNewer(files: Int) = "بعض الملاحظات كُتبت بإصدار أحدث من Sheaf. حدّث التطبيق هنا لتراها."
    override fun syncRefused(files: Int) = when (arabicPlural(files.toLong())) {
        ArabicPlural.Zero, ArabicPlural.One -> "ملف واحد أكبر مما يقبله الخادم، فبقي على هذا الجهاز فقط."
        ArabicPlural.Two -> "ملفان أكبر مما يقبله الخادم، فبقيا على هذا الجهاز فقط."
        ArabicPlural.Few -> "$files ملفات أكبر مما يقبله الخادم، فبقيت على هذا الجهاز فقط."
        ArabicPlural.Many -> "$files ملفًا أكبر مما يقبله الخادم، فبقيت على هذا الجهاز فقط."
        ArabicPlural.Other -> "$files ملف أكبر مما يقبله الخادم، فبقيت على هذا الجهاز فقط."
    }
    override val syncNow = "زامن الآن"
    override val syncStop = "إيقاف"
    override val syncSignInAgain = "سجّل الدخول من جديد"
    override val syncChooseFolder = "اختر المجلد"

    override val syncAutomatic = "مزامنة تلقائية"
    override val syncAutomaticHint = "عند فتح Sheaf، وبعد الكتابة بقليل"
    override val syncUnmetered = "عبر Wi-Fi فقط"
    override val syncUnmeteredHint = "يبقى زر «زامن الآن» يعمل على بيانات الهاتف"
    override fun syncSignedInAs(user: String) = "مسجّل باسم \u2068$user\u2069"
    override val syncChangePlace = "استخدام مكان آخر"
    override val syncDisconnect = "قطع الاتصال"
    override val syncDisconnectTitle = "إيقاف المزامنة على هذا الجهاز؟"
    override val syncDisconnectBody = "تبقى ملاحظاتك على هذا الجهاز، وتبقى نسخها في المكان الآخر أيضًا. " +
        "تتوقف التغييرات عن الانتقال فقط، ويمكنك الاتصال من جديد متى شئت."

    override val syncOfflineTitle = "تعذر الوصول إليه"
    override val syncOffline = "تحقق من الاتصال. سيحاول Sheaf من جديد وحده، وملاحظاتك محفوظة هنا في هذه الأثناء."
    override val syncWrongPasswordTitle = "لم يُقبل الاسم أو كلمة المرور"
    override val syncWrongPassword = "تأكد من كتابتهما. وإن كان حسابك يستخدم التحقق بخطوتين فلا تعمل إلا كلمة مرور التطبيق."
    override val syncSignInNeededTitle = "سجّل الدخول من جديد"
    override val syncSignInNeeded = "لم يعد لهذا الجهاز إذن بالوصول. ملاحظاتك محفوظة هنا، وتستمر المزامنة بعد تسجيل الدخول."
    override val syncNoPermissionTitle = "الكتابة هناك غير مسموحة"
    override val syncNoPermission = "تسجيل الدخول صحيح، لكن Sheaf لا يستطيع حفظ الملفات في ذلك المكان. اختر مجلدًا آخر أو اسمح له هناك."
    override val syncStorageFullTitle = "لا مساحة كافية هناك"
    override val syncStorageFull = "أفرغ بعض المساحة في ذلك المكان. تنتظر التغييرات الجديدة هنا حتى ذلك الحين."
    override val syncServerTroubleTitle = "في الخادم مشكلة"
    override val syncServerTrouble = "ردّ الخادم بخطأ من عنده. سيحاول Sheaf من جديد بعد قليل."
    override val syncNotWebDavTitle = "لا يوجد مجلد WebDAV في هذا العنوان"
    override val syncNotWebDav = "هناك من يرد في هذا العنوان، لكنه ليس مجلدًا يستطيع Sheaf استخدامه. " +
        "في Nextcloud تجد العنوان الدقيق في الملفات، ضمن إعدادات الملفات، عند WebDAV."
    override val syncBadAddressTitle = "هذا العنوان غير صالح"
    override val syncBadAddress = "ينبغي أن يشبه \u2066cloud.example.com\u2069 أو \u2066https://example.com/dav\u2069."
    override val syncNotSecureTitle = "هذا الاتصال مكشوف"
    override val syncNotSecure = "عبر http يستطيع أي أحد في الطريق قراءة كلمة مرورك. استخدم عنوان https. يعمل http داخل شبكتك المنزلية فقط."
    override val syncBadCertificateTitle = "لا يمكن التأكد من أنه خادمك"
    override val syncBadCertificate = "هذا الجهاز لا يثق بشهادة الخادم، لذلك لم يُرسل شيء. " +
        "قد تكون الشهادة منتهية، أو أصدرها الخادم لنفسه."
    override val syncMovedTitle = "الخادم يحوّل إلى مكان آخر"
    override fun syncMoved(host: String) = "يحوّل إلى \u2066$host\u2069، ولم تُرسل كلمة مرورك إلى هناك. إن كان خادمك أيضًا فأدخل ذلك العنوان."
    override val syncSignInUnsupportedTitle = "لا يستطيع Sheaf تسجيل الدخول هناك"
    override val syncSignInUnsupported = "يحتاج الخادم أو هذا الجهاز إلى طريقة لتسجيل الدخول لا يدعمها Sheaf."
    override val syncFolderMissingTitle = "المجلد غير موجود"
    override val syncFolderMissing = "ربما نُقل أو تغيّر اسمه، أو أن قرصه غير موصول. أعده إلى مكانه أو اختر المجلد من جديد."
    override val syncProtect = "التشفير بين أجهزتك"
    override val syncProtectOn = "مفعّل. لا يقرأ ما هناك إلا أجهزتك"
    override val syncProtectOff = "متوقف. قد يستطيع من يدير المكان الآخر قراءة ملاحظاتك"
    override val syncProtectTitle = "أقفل ملاحظاتك قبل أن تغادر"
    override val syncProtectBody = "تُشفَّر الملاحظات والصور على هذا الجهاز بكلمة مرور لا يعرفها غيرك، ويحفظها المكان الآخر من دون أن يقدر على قراءتها. ستطلب أجهزتك الأخرى كلمة المرور مرة واحدة."
    override val syncProtectLost = "لا يستطيع أحد أن يعيد إليك كلمة المرور هذه. اكتبها في مكان آمن: إن ضاع الجهاز ونُسيت كلمة المرور فلن تُفتح الملاحظات المحفوظة هناك."
    override val syncUnlockTitle = "هذه الملاحظات مشفّرة"
    override val syncUnlockBody = "اكتب كلمة المرور التي اخترتها على جهازك الآخر. يتذكرها هذا الجهاز بعد ذلك."
    override val syncNewPasswordBody = "تستمر أجهزتك كما هي، ولن يحتاج إلى كلمة المرور الجديدة إلا جهاز جديد."
    override val syncProtectPassword = "كلمة مرور التشفير"
    override val syncProtectAgain = "كلمة المرور نفسها مرة أخرى"
    override val syncProtectDiffers = "الكلمتان غير متطابقتين"
    override val syncProtectShort = "10 أحرف على الأقل"
    override val syncProtectSuggest = "اقترح لي واحدة"
    override val syncProtectDo = "تشفير"
    override val syncUnlock = "فتح"
    override val syncProtectChange = "تغيير كلمة المرور"
    override val syncProtecting = "جارٍ العمل…"
    override val syncKeyNeededTitle = "هذا المكان مشفّر"
    override val syncKeyNeeded = "اكتب كلمة مروره لتستمر المزامنة على هذا الجهاز."
    override val syncWrongKeyTitle = "كلمة المرور لا تفتحه"
    override val syncWrongKey = "راجع الأحرف وحاول مرة أخرى. المطلوب كلمة مرور التشفير، لا كلمة مرور الخادم."
    override val syncThisDeviceTitle = "حدثت مشكلة في هذا الجهاز"
    override val syncThisDevice = "تعذر على Sheaf قراءة ملفاته أو حفظها. تأكد من وجود مساحة فارغة هنا."
}
