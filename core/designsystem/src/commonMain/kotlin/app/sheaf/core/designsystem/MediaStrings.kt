// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

/** The words of what a note holds besides text: pictures, recordings and places. */
interface MediaStrings {
    // Attaching
    val attach: String
    val choosePictures: String
    val takePicture: String
    val recordVoice: String
    val addPlace: String

    // Pictures
    fun pictureNumber(at: Int, count: Int): String
    val previousPicture: String
    val nextPicture: String
    val addCaption: String
    val editCaption: String
    /** Among the pictures it stands with. */
    val moveEarlier: String
    val moveLater: String
    /** Changing how wide a picture is and which side of the page it stands on. */
    val pictureSize: String
    /** The app decides again, by the picture's shape. */
    val pictureSizeAuto: String
    val pictureLeft: String
    val pictureCenter: String
    val pictureRight: String
    fun percent(value: Int): String
    fun pictureWidth(percent: Int): String
    val savePicture: String
    /** The pictures a note opens with. */
    val cover: String
    val addCover: String
    val addToCover: String
    val makeCover: String
    val coverFirst: String
    val removeFromCover: String
    /** The first picture large and the others small beside it. */
    val coverCollage: String
    /** One whole picture at a time. */
    val coverPages: String
    fun coverPicture(at: Int, count: Int): String
    fun moreCovers(count: Int): String
    val pictureDeleted: String
    val sharePicture: String
    /** "4032 × 3024, 3.1 MB". */
    fun pictureFacts(width: Int, height: Int, bytes: Long): String

    // Recordings
    val recording: String
    val recordingPaused: String
    val pauseRecording: String
    val resumeRecording: String
    val finishRecording: String
    val discardRecording: String
    val discardRecordingQuestion: String
    val discard: String
    val microphoneDenied: String
    val recordingFailed: String

    /** Something brought into the note couldn't be stored. */
    val notStored: String
    val tryAgain: String
    val recordingMissing: String
    val recordingUnplayable: String
    val play: String
    val pausePlaying: String
    fun playingSpeed(speed: String): String
    /** Where a recording is, for a screen reader. */
    fun playedOf(at: String, length: String): String
    val saveRecording: String
    val shareRecording: String

    // Places
    val place: String
    val searchPlaces: String
    val whereIAm: String
    val findingYou: String
    val usePlace: String
    val movePlace: String
    val changePlace: String
    val noPlaceFound: String
    val placesOffline: String
    val placeKeptAnyway: String
    val locationDenied: String
    val locationUnknown: String
    val openInMaps: String
    val copyAddress: String
    val zoomIn: String
    val zoomOut: String

    /** Whose map it is and what they see of it: said before the first map, and again where one searches. */
    val mapTitle: String
    val placePrivacy: String
    val showMap: String
}

internal object EnglishMediaStrings : MediaStrings {
    override val attach = "Attach"
    override val choosePictures = "Pictures"
    override val takePicture = "Take a photo"
    override val recordVoice = "Record voice"
    override val addPlace = "Place"

    override fun pictureNumber(at: Int, count: Int) = "$at of $count"
    override val previousPicture = "Previous picture"
    override val nextPicture = "Next picture"
    override val addCaption = "Add a caption"
    override val editCaption = "Edit caption"
    override val moveEarlier = "Move earlier"
    override val cover = "Cover"
    override val addCover = "Add a cover"
    override val addToCover = "Add to the cover"
    override val makeCover = "Make it the cover"
    override val coverFirst = "Make it the large one"
    override val removeFromCover = "Remove from the cover"
    override val coverCollage = "All together"
    override val coverPages = "One at a time"
    override fun coverPicture(at: Int, count: Int) = if (count == 1) "Cover" else "Cover, $at of $count"
    override fun moreCovers(count: Int) = "+$count"
    override val pictureSize = "Size and place"
    override val pictureSizeAuto = "Automatic size"
    override val pictureLeft = "On the left"
    override val pictureCenter = "In the middle"
    override val pictureRight = "On the right"
    override fun percent(value: Int) = "$value%"
    override fun pictureWidth(percent: Int) = "$percent% of the page"
    override val moveLater = "Move later"
    override val savePicture = "Save picture"
    override val pictureDeleted = "Picture deleted"
    override val sharePicture = "Share picture"
    override fun pictureFacts(width: Int, height: Int, bytes: Long) = "$width × $height, ${size(bytes, "KB", "MB")}"

    override val recording = "Recording"
    override val recordingPaused = "Paused"
    override val pauseRecording = "Pause"
    override val resumeRecording = "Continue recording"
    override val finishRecording = "Add to note"
    override val discardRecording = "Discard recording"
    override val discardRecordingQuestion = "Discard this recording?"
    override val discard = "Discard"
    override val notStored = "Couldn’t save it. The device may be out of space."
    override val tryAgain = "Try again"
    override val microphoneDenied = "Sheaf can’t use the microphone. Allow it in the system’s settings to record."
    override val recordingFailed = "Couldn’t record. Another app may be using the microphone."
    override val recordingMissing = "This recording isn’t on this device yet"
    override val recordingUnplayable = "This recording can’t be played here"
    override val play = "Play"
    override val pausePlaying = "Pause"
    override fun playingSpeed(speed: String) = "Speed $speed"
    override fun playedOf(at: String, length: String) = "$at of $length"
    override val saveRecording = "Save recording"
    override val shareRecording = "Share recording"

    override val place = "Place"
    override val searchPlaces = "Search for a place"
    override val whereIAm = "Where I am"
    override val findingYou = "Finding where you are…"
    override val usePlace = "Add this place"
    override val movePlace = "Move it here"
    override val changePlace = "Change place"
    override val noPlaceFound = "No place by that name"
    override val placesOffline = "The map needs a connection"
    override val placeKeptAnyway = "You can still add the place; its map comes later."
    override val locationDenied = "Sheaf can’t see where you are. Allow it in the system’s settings, or move the map yourself."
    override val locationUnknown = "Couldn’t find where you are. Is location turned on?"
    override val openInMaps = "Open in Maps"
    override val copyAddress = "Copy address"
    override val zoomIn = "Zoom in"
    override val zoomOut = "Zoom out"
    override val mapTitle = "The map comes from the internet"
    override val placePrivacy = "OpenStreetMap sends it, and sees the part you look at, so also where you are if you go there, and what you search for. Never your notes."
    override val showMap = "Show the map"
}

internal object ArabicMediaStrings : MediaStrings {
    override val attach = "إرفاق"
    override val choosePictures = "صور"
    override val takePicture = "التقاط صورة"
    override val recordVoice = "تسجيل صوتي"
    override val addPlace = "مكان"

    override fun pictureNumber(at: Int, count: Int) = "$at من $count"
    override val previousPicture = "الصورة السابقة"
    override val nextPicture = "الصورة التالية"
    override val addCaption = "أضف تعليقًا"
    override val editCaption = "تعديل التعليق"
    override val moveEarlier = "تقديم"
    override val cover = "الغلاف"
    override val addCover = "أضف غلافًا"
    override val addToCover = "أضف إلى الغلاف"
    override val makeCover = "اجعلها غلافًا"
    override val coverFirst = "اجعلها الكبيرة"
    override val removeFromCover = "أزل من الغلاف"
    override val coverCollage = "كلها معًا"
    override val coverPages = "واحدة تلو الأخرى"
    override fun coverPicture(at: Int, count: Int) = if (count == 1) "الغلاف" else "الغلاف، $at من $count"
    override fun moreCovers(count: Int) = "\u200E+$count"
    override val pictureSize = "الحجم والموضع"
    override val pictureSizeAuto = "حجم تلقائي"
    override val pictureLeft = "إلى اليسار"
    override val pictureCenter = "في الوسط"
    override val pictureRight = "إلى اليمين"
    override fun percent(value: Int) = "$value%"
    override fun pictureWidth(percent: Int) = "$percent% من الصفحة"
    override val moveLater = "تأخير"
    override val savePicture = "حفظ الصورة"
    override val pictureDeleted = "حُذفت الصورة"
    override val sharePicture = "مشاركة الصورة"
    override fun pictureFacts(width: Int, height: Int, bytes: Long) = "\u2066$width × $height\u2069، ${size(bytes, "كيلوبايت", "ميجابايت")}"

    override val recording = "تسجيل"
    override val recordingPaused = "متوقف مؤقتًا"
    override val pauseRecording = "إيقاف مؤقت"
    override val resumeRecording = "متابعة التسجيل"
    override val finishRecording = "إضافة إلى الملاحظة"
    override val discardRecording = "تجاهل التسجيل"
    override val discardRecordingQuestion = "هل تريد تجاهل هذا التسجيل؟"
    override val discard = "تجاهل"
    override val microphoneDenied = "لا يستطيع التطبيق استخدام الميكروفون. اسمح له من إعدادات النظام لتتمكن من التسجيل."
    override val notStored = "تعذّر الحفظ. قد تكون مساحة الجهاز ممتلئة."
    override val tryAgain = "حاول مجددًا"
    override val recordingFailed = "تعذّر التسجيل. ربما يستخدم تطبيق آخر الميكروفون."
    override val recordingMissing = "هذا التسجيل ليس على هذا الجهاز بعد"
    override val recordingUnplayable = "تعذّر تشغيل هذا التسجيل هنا"
    override val play = "تشغيل"
    override val pausePlaying = "إيقاف مؤقت"
    override fun playingSpeed(speed: String) = "السرعة $speed"
    override fun playedOf(at: String, length: String) = "$at من $length"
    override val saveRecording = "حفظ التسجيل"
    override val shareRecording = "مشاركة التسجيل"

    override val place = "مكان"
    override val searchPlaces = "ابحث عن مكان"
    override val whereIAm = "مكاني الآن"
    override val findingYou = "جارٍ تحديد مكانك…"
    override val usePlace = "إضافة هذا المكان"
    override val movePlace = "نقله إلى هنا"
    override val changePlace = "تغيير المكان"
    override val noPlaceFound = "لا يوجد مكان بهذا الاسم"
    override val placesOffline = "تحتاج الخريطة إلى اتصال بالإنترنت"
    override val placeKeptAnyway = "يمكنك إضافة المكان رغم ذلك، وتظهر خريطته لاحقًا."
    override val locationDenied = "لا يستطيع التطبيق معرفة مكانك. اسمح له من إعدادات النظام، أو حرّك الخريطة بنفسك."
    override val locationUnknown = "تعذّر تحديد مكانك. هل خدمة الموقع مفعّلة؟"
    override val openInMaps = "فتح في الخرائط"
    override val copyAddress = "نسخ العنوان"
    override val zoomIn = "تكبير"
    override val zoomOut = "تصغير"
    override val mapTitle = "الخريطة تأتي من الإنترنت"
    override val placePrivacy = "ترسلها خدمة OpenStreetMap، فتعرف الجزء الذي تنظر إليه، ومنه مكانك إن عرضته، وما تبحث عنه. ولا يصلها شيء من ملاحظاتك."
    override val showMap = "عرض الخريطة"
}
