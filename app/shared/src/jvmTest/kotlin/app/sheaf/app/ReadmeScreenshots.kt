// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.BlockId
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.CoverLook
import app.sheaf.core.model.DockItem
import app.sheaf.core.model.DockLayout
import app.sheaf.core.model.InkColor
import app.sheaf.core.model.InkTool
import app.sheaf.core.model.LibraryLayout
import app.sheaf.core.model.NoteDetails
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.Stroke
import app.sheaf.core.model.ThemeMode
import app.sheaf.feature.editor.NoteMedia
import app.sheaf.feature.editor.Playing
import app.sheaf.feature.editor.SoundPlayer
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking

/**
 * The pictures of the README and of the stores, over an invented person's notes. Drawn only when asked for:
 * `gh workflow run design-shots.yml -f ref=<branch> -f shots=readme-`; `docs/pictures/frame.py` then puts them in phones.
 */
internal abstract class ReadmeScreenshots(private val arabic: Boolean, private val dark: Boolean) : NoteMapShots() {
    private val look = (if (arabic) "ar" else "en") + if (dark) "-dark" else "-light"

    private fun name(shot: String) = "readme-$shot-$look"

    private fun AppSettings.seen() = (if (arabic) arabic() else this).copy(theme = if (dark) ThemeMode.Dark else ThemeMode.Light)

    private fun phone(shot: String, start: ShellStart, settings: AppSettings.() -> AppSettings = { this }, act: ComposeUiTest.() -> Unit = {}) {
        if (!asked(name(shot))) return
        val app = library.app
        runBlocking { app.settings.update { AppSettings(defaultView = LibraryLayout.List).seen().settings() } }
        app.run(density = 3f, start = start) {
            rest()
            act()
            keepShot(name(shot))
        }
    }

    private val library by lazy { ShownLibrary.of(arabic) { seen() } }

    @Test
    fun screens() {
        if (!asked("readme-")) return
        phone("list", ShellStart())
        phone("note", ShellStart(ShellRoute().open(library.trip)))
        phone("media", ShellStart(ShellRoute().open(library.trip))) {
            val page = onAllNodes(hasScrollToIndexAction()).onLast()
            // From the end back up a little, to the whole of the recording.
            page.performScrollToIndex(12)
            page.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -330f) }
            rest()
        }
        phone("work", ShellStart(ShellRoute().open(library.launch)))
        phone("gallery", ShellStart(), { copy(defaultView = LibraryLayout.Gallery) })
        phone("todos", ShellStart(ShellRoute(ViewKey.Todos)))
        phone("calendar", ShellStart(ShellRoute(ViewKey.Calendar)), { copy(dock = DockLayout.Default.show(DockItem.Calendar, true)) })
        phone("drawer", ShellStart(drawerOpen = true))
        if (asked(name("desktop"))) {
            runBlocking { library.app.settings.update { AppSettings(defaultView = LibraryLayout.List).seen() } }
            library.app.run(1360, 860, density = 2f, start = ShellStart(ShellRoute().open(library.trip))) {
                rest()
                keepShot(name("desktop"))
            }
        }
    }

    @Test
    fun map() {
        if (!asked(name("map"))) return
        val map = MapLibrary.of(arabic = arabic, months = 14) { seen() }
        map.app.run(density = 3f) {
            openMap()
            keepShot(name("map"))
            choose(map, 7)
            keepShot(name("map-chosen"))
        }
    }
}

internal class ReadmeScreenshotsEnglish : ReadmeScreenshots(arabic = false, dark = false)

internal class ReadmeScreenshotsEnglishDark : ReadmeScreenshots(arabic = false, dark = true)

internal class ReadmeScreenshotsArabic : ReadmeScreenshots(arabic = true, dark = false)

internal class ReadmeScreenshotsArabicDark : ReadmeScreenshots(arabic = true, dark = true)

/** What an invented person keeps in Sheaf. */
private class ShownLibrary(val app: AppHarness, val trip: NoteId, val launch: NoteId) {
    private object Silent : SoundPlayer {
        override val now = MutableStateFlow<Playing?>(null)

        override fun play(key: String, path: String, fromMs: Long) = Unit

        override fun pause() = Unit

        override fun resume() = Unit

        override fun seek(ms: Long) = Unit

        override fun setSpeed(speed: Float) = Unit

        override fun stop() = Unit

        override fun positionMs(): Long = 0
    }

    companion object {
        private const val MINUTE = 60_000L
        private const val DAY = 24 * 60 * MINUTE

        private val levels = buildString {
            for (i in 0 until 160) {
                val phrase = sin(i / 160.0 * PI * 6).coerceAtLeast(0.0)
                append((2 + phrase * (12 + 21 * ((i * 37) % 11) / 11.0)).toInt().coerceIn(0, 35).toString(36))
            }
        }

        private fun shelf(): List<Stroke> {
            fun line(color: InkColor, width: Int, vararg points: Int) = Stroke("", InkTool.Pen, color, width, points)
            fun box(color: InkColor, x: Int, y: Int, w: Int, h: Int) = line(color, 9, x, y, x + w, y + 4, x + w - 3, y + h, x + 2, y + h - 3, x, y)
            return listOf(
                line(InkColor.Ink, 12, 200, 420, 1800, 412), line(InkColor.Ink, 12, 200, 780, 1800, 786),
                line(InkColor.Ink, 10, 260, 300, 262, 960), line(InkColor.Ink, 10, 1740, 300, 1738, 960),
                box(InkColor.Red, 340, 190, 90, 226), box(InkColor.Blue, 436, 150, 70, 266), box(InkColor.Green, 512, 210, 100, 206),
                box(InkColor.Orange, 1280, 560, 300, 220), box(InkColor.Purple, 420, 620, 90, 160), box(InkColor.Blue, 516, 590, 80, 190),
                line(InkColor.Green, 10, 1100, 410, 1080, 300, 1010, 240), line(InkColor.Green, 10, 1100, 410, 1130, 280, 1200, 220), line(InkColor.Green, 10, 1100, 410, 1104, 200),
                box(InkColor.Orange, 1050, 350, 110, 64),
                Stroke("", InkTool.Marker, InkColor.Yellow, 40, intArrayOf(900, 900, 1300, 896)),
            )
        }

        /** The library in one language; its notes were written over the last two months. */
        fun of(arabic: Boolean, change: AppSettings.() -> AppSettings): ShownLibrary = runBlocking {
            fun t(en: String, ar: String) = if (arabic) ar else en
            val made = AppHarness()
            val notes = made.notes
            val shown = AppHarness(media = NoteMedia(player = Silent)) { change() }
            suspend fun keep(bytes: ByteArray, type: String = "image/png") = notes.putAttachment(bytes, type).also { shown.notes.putAttachment(bytes, type) }
            val (coast, street, hills, pan, plants, night, town) = Scenes(ShownPictures.scenes.map { keep(it) })
            val said = keep(ByteArray(64) { it.toByte() }, "audio/mp4")

            val trips = notes.createFolder(t("Trips", "الرحلات"))
            val home = notes.createFolder(t("Home", "البيت"))
            val work = notes.createFolder(t("Work", "العمل"))
            val reading = notes.createFolder(t("Reading", "القراءة"))
            notes.setFolderLook(trips, "tangerine", "travel")
            notes.setFolderLook(home, "green", "home")
            notes.setFolderLook(work, "indigo", "work")
            notes.setFolderLook(reading, "berry", "book")

            val ages = LinkedHashMap<NoteId, Long>()
            suspend fun write(age: Long, markdown: String, details: NoteDetails = NoteDetails(), pinned: Boolean = false, more: List<Pair<BlockKind, String>> = emptyList()): NoteId {
                val id = notes.importMarkdown(markdown)
                if (more.isNotEmpty()) {
                    val session = notes.open(id)
                    session.edit {
                        var at = blocks().count { it.parent == null }
                        more.forEach { (kind, text) ->
                            val block: BlockId = insertBlock(null, at++, if (kind is BlockKind.Drawing) BlockKind.Drawing() else kind, text)
                            if (kind is BlockKind.Drawing) kind.strokes.forEach { addStroke(block, it) }
                        }
                    }
                    session.close()
                }
                if (details != NoteDetails()) notes.changeDetails(id) { details }
                if (pinned) notes.setPinned(id, true)
                ages[id] = age
                return id
            }

            val packing = write(
                2 * DAY + 200 * MINUTE,
                t(
                    "# Packing for Lisbon\n\n- [x] Passport\n- [x] Plug adapter\n- [ ] Walking shoes\n- [ ] Film for the camera\n- [ ] A light jacket\n\n#travel",
                    "# حقيبة لشبونة\n\n- [x] جواز السفر\n- [x] محوّل الكهرباء\n- [ ] حذاء للمشي\n- [ ] فيلم للكاميرا\n- [ ] سترة خفيفة\n\n#سفر",
                ),
                NoteDetails(emoji = "🧳"),
            ).also { notes.moveNote(it, trips) }
            val books = write(
                9 * DAY,
                t(
                    "# Books for the winter\n\n- [x] Invisible Cities\n- [x] Season of Migration to the North\n- [ ] The Left Hand of Darkness\n- [ ] Independent People\n\nOne page of notes for each. #reading",
                    "# كتب الشتاء\n\n- [x] مدن لا مرئية\n- [x] موسم الهجرة إلى الشمال\n- [ ] ثلاثية غرناطة\n- [ ] عزازيل\n\nصفحة ملاحظات لكل كتاب. #قراءة",
                ),
                NoteDetails(color = "berry", emoji = "📚"),
            ).also { notes.moveNote(it, reading) }
            val trip = write(
                12 * MINUTE,
                t(
                    "# A week in Lisbon\n\nTram 28 at dawn, before anyone else is up. Then **pastries in Belém**, still warm, and the long way back along the river.\n\n" +
                        "> [!NOTE]\n> The museum is closed on Mondays. Go on Tuesday, it is free after five.\n\n" +
                        "## Before we go\n\n- [x] Book the flat in Alfama\n- [x] Tell the neighbours\n- [ ] Finish the [packing list](sheaf://note/${packing.value})\n- [ ] Choose [a book](sheaf://note/${books.value}) for the train\n\n## Found on the way",
                    "# أسبوع في لشبونة\n\nالترام 28 عند الفجر، قبل أن يستيقظ أحد. ثم **حلوى بيليم** وهي ساخنة، والعودة من الطريق الطويل بمحاذاة النهر.\n\n" +
                        "> [!NOTE]\n> المتحف مغلق يوم الاثنين. نذهب الثلاثاء، والدخول مجاني بعد الخامسة.\n\n" +
                        "## قبل السفر\n\n- [x] حجز الشقة في ألفاما\n- [x] إخبار الجيران\n- [ ] إكمال [قائمة الحقيبة](sheaf://note/${packing.value})\n- [ ] اختيار [كتاب](sheaf://note/${books.value}) للقطار\n\n## وجدناه في الطريق",
                ),
                NoteDetails(color = "teal", emoji = "🌊", covers = listOf(coast, street, hills), coverLook = CoverLook.Collage.name),
                pinned = true,
                more = listOf(
                    BlockKind.Audio(said, 94_000, levels) to t("The singer under the arch", "المغنّي تحت القوس"),
                    BlockKind.Place(38_711_900, -9_130_400, 16, t("Largo das Portas do Sol, Alfama", "ساحة بورتاس دو سول، ألفاما"), town) to t("The view we liked", "الإطلالة التي أحببناها"),
                    BlockKind.Image(street) to t("Up the hill, slowly", "صعودًا، على مهل"),
                    BlockKind.Image(coast) to "",
                    BlockKind.Paragraph to t("Come back in the autumn. #travel", "نعود في الخريف. #سفر"),
                ),
            ).also { notes.moveNote(it, trips) }
            val launch = write(
                52 * MINUTE,
                t(
                    "# Launch week\n\nOne thing a day, and nothing new after Thursday.\n\n| Day | What | Who |\n| --- | --- | --- |\n| Monday | Freeze the words | Lina |\n| Tuesday | Pictures | Omar |\n| Wednesday | Try it on old phones | Sara |\n| Thursday | Ship | Everyone |\n\n" +
                        "## Left to do\n\n- [x] Answer the last three letters\n- [ ] Read the release notes aloud\n- [ ] Thank the testers\n\n> Slow is smooth, and smooth is fast.\n\n#work",
                    "# أسبوع الإطلاق\n\nأمر واحد كل يوم، ولا جديد بعد الخميس.\n\n| اليوم | المهمة | من |\n| --- | --- | --- |\n| الاثنين | تثبيت النصوص | لينا |\n| الثلاثاء | الصور | عمر |\n| الأربعاء | التجربة على هواتف قديمة | سارة |\n| الخميس | الإطلاق | الجميع |\n\n" +
                        "## ما بقي\n\n- [x] الرد على آخر ثلاث رسائل\n- [ ] قراءة ملاحظات الإصدار بصوت عالٍ\n- [ ] شكر المختبِرين\n\n> على مهل تصل أسرع.\n\n#عمل",
                ),
                NoteDetails(color = "indigo", emoji = "🚀"),
                pinned = true,
            ).also { notes.moveNote(it, work) }
            write(
                3 * 60 * MINUTE,
                t(
                    "# Shakshuka for four\n\nRipe tomatoes matter more than spices. Ten minutes on a low heat, then the eggs.\n\n- [x] Tomatoes\n- [ ] Eggs\n- [ ] Parsley\n\n#recipes",
                    "# شكشوكة لأربعة\n\nالطماطم الناضجة أهم من البهارات. عشر دقائق على نار هادئة، ثم البيض.\n\n- [x] طماطم\n- [ ] بيض\n- [ ] بقدونس\n\n#وصفات",
                ),
                NoteDetails(color = "tangerine", emoji = "🍳", covers = listOf(pan)),
            ).also { notes.moveNote(it, home) }
            write(
                5 * 60 * MINUTE,
                t("# An idea on the tram\n\nA map of the city made only of its sounds.", "# فكرة في الترام\n\nخريطة للمدينة مصنوعة من أصواتها فقط."),
                more = listOf(BlockKind.Audio(said, 41_000, levels.reversed()) to ""),
            )
            write(
                DAY + 90 * MINUTE,
                t("# The balcony\n\nThe one in the middle wants less water and more sun. New soil in March. #home", "# الشرفة\n\nالتي في الوسط تريد ماءً أقل وشمسًا أكثر. تربة جديدة في مارس. #بيت"),
                NoteDetails(color = "green", emoji = "🌿", covers = listOf(plants)),
            ).also { notes.moveNote(it, home) }
            write(
                DAY + 300 * MINUTE,
                t("# Shelf for the hallway\n\n160 cm wide, two boards, room for the plant.", "# رف للممر\n\nعرضه 160 سم، لوحان، ومكان للنبتة."),
                more = listOf(BlockKind.Drawing(shelf()) to ""),
            ).also { notes.moveNote(it, home) }
            write(
                3 * DAY,
                t("# Two nights in the hills\n\nThe sky was so clear that nobody spoke for an hour. #travel", "# ليلتان في الجبال\n\nكانت السماء صافية حتى إن أحدًا لم يتكلم ساعة كاملة. #سفر"),
                NoteDetails(color = "violet", emoji = "🏕️", covers = listOf(night)),
            ).also { notes.moveNote(it, trips) }
            write(5 * DAY, t("# Passports and papers\n\nNumbers", "# الجوازات والأوراق\n\nأرقام"), NoteDetails(locked = true))
            write(
                6 * DAY,
                t("# Questions for the landlord\n\n- [ ] Who mends the boiler?\n- [ ] May we paint the kitchen?\n\n#home", "# أسئلة لصاحب البيت\n\n- [ ] من يصلح السخان؟\n- [ ] هل ندهن المطبخ؟\n\n#بيت"),
            ).also { notes.moveNote(it, home) }
            write(12 * DAY, t("# Said at dinner\n\n“You don’t find time, you leave some.”", "# قيل على العشاء\n\n«الوقت لا نجده، بل نتركه».")).also { notes.moveNote(it, reading) }
            write(16 * DAY, t("# Interview with Mona\n\nShe asked better questions than we did. #work", "# مقابلة منى\n\nسألت أسئلة أفضل من أسئلتنا. #عمل"), NoteDetails(emoji = "☕")).also { notes.moveNote(it, work) }
            // Something small on most days, as the calendar of somebody who writes looks.
            val small = if (arabic) {
                listOf(
                    "مشي على النهر" to "ثلاثة كيلومترات، وبجعة لم تهتم بنا.", "درس العود" to "الأسبوع القادم: المقطع نفسه، أبطأ.",
                    "رسالة إلى جدتي" to "تسأل عن الشرفة، فأرسلت لها صورة.", "سوق السبت" to "التين انتهى موسمه، والبرتقال بدأ.",
                    "فيلم الجمعة" to "نهاية أهدأ مما توقعنا.", "حلم غريب" to "مكتبة رفوفها من ماء.",
                    "أغانٍ للطريق" to "خمس أغنيات، وكلها أقدم مني.", "كلمة جديدة" to "سَمَر: حديث الليل بين الأصحاب.",
                )
            } else {
                listOf(
                    "A walk by the river" to "Three kilometres, and a swan that did not mind us.", "Oud lesson" to "Next week: the same passage, slower.",
                    "A letter to grandma" to "She asked about the balcony, so I sent a picture.", "Saturday market" to "The figs are over and the oranges have begun.",
                    "Friday’s film" to "A quieter ending than we expected.", "A strange dream" to "A library whose shelves were water.",
                    "Songs for the road" to "Five of them, all older than I am.", "A new word" to "Samar: staying up late to talk with friends.",
                )
            }
            val marks = listOf(null to null, "sky" to "🎧", null to null, "amber" to "🍊", null to "🎬", "rose" to null, null to null, "lime" to "🌱")
            val today = LocalDate.now().dayOfMonth
            for (i in 0 until 24) {
                val (color, emoji) = marks[i % marks.size]
                val (title, line) = small[i % small.size]
                // The last few days a little fuller than those before them.
                val age = if (i < 7) 1 + i / 2L else 1 + (i * 5L) % (today + 10)
                write(age * DAY + (100 + i * 37L) * MINUTE, "# $title\n\n$line", NoteDetails(color = color, emoji = emoji))
            }

            // Only another device's notes come with dates of their own.
            shown.notes.mergeLibrary(notes.syncing { it.libraryState() })
            shown.notes.knowNoteMap()
            val now = System.currentTimeMillis()
            for ((id, age) in ages) shown.notes.receiveNote("elsewhere", id, notes.syncing { it.exportNote(id) }, now - age - DAY / 3, now - age)
            ShownLibrary(shown, trip, launch)
        }
    }

    private class Scenes(private val kept: List<String>) {
        operator fun component1() = kept[0]
        operator fun component2() = kept[1]
        operator fun component3() = kept[2]
        operator fun component4() = kept[3]
        operator fun component5() = kept[4]
        operator fun component6() = kept[5]
        operator fun component7() = kept[6]
    }
}
