// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.Experiment
import app.sheaf.core.model.LibraryLayout
import app.sheaf.core.model.NoteId
import kotlinx.coroutines.runBlocking

/** An invented library that is linked as a real one is, for tests and pictures of the map of the notes. */
internal class MapLibrary(val app: AppHarness, val ids: List<NoteId>, private val arabic: Boolean) {
    fun title(note: Int): String = SEEDS[note].let { if (arabic) it.titleAr else it.title }

    companion object {
        /**
         * [fill] more notes than the 37 that are written out, spread over the six folders and outside them. With [months] they
         * were written over that long and not just now. Of the six only the first [made] are there, and the others' notes are in none.
         */
        fun of(arabic: Boolean = false, fill: Int = 60, folders: Boolean = true, made: Int = if (folders) FOLDERS.size else 0, links: Boolean = true, months: Int = 0, known: Boolean = true, change: AppSettings.() -> AppSettings = { this }): MapLibrary {
            val app = AppHarness { copy(defaultView = LibraryLayout.List).trying(Experiment.NoteMap, true).change() }
            val notes = app.notes
            if (known) runBlocking { notes.knowNoteMap() }
            val ids = arrayOfNulls<NoteId>(SEEDS.size)
            runBlocking {
                val places = FOLDERS.take(made).map { (en, ar, color) -> notes.createFolder(if (arabic) ar else en).also { notes.setFolderLook(it, color, null) } }
                // A note is written after the ones it links to, so that its links have somewhere to lead.
                suspend fun write(i: Int): NoteId = ids[i] ?: run {
                    val seed = SEEDS[i]
                    val said = LINKS.filter { links && it.from == i }.map { link ->
                        val to = write(link.to)
                        val name = SEEDS[link.to].let { if (arabic) it.titleAr else it.title }
                        (if (arabic) link.ar else link.en).replace(Regex("""\[\[\d+]]"""), Regex.escapeReplacement("[$name](sheaf://note/${to.value})"))
                    }
                    val todos = List(seed.todos) { "- [ ] " + (if (arabic) "خطوة " else "Step ") + (it + 1) }
                    val tags = (if (arabic) seed.tagsAr else seed.tags).joinToString(" ") { "#$it" }
                    val text = listOf("# " + if (arabic) seed.titleAr else seed.title, if (arabic) seed.textAr else seed.text, said.joinToString("\n\n"), todos.joinToString("\n"), tags)
                    notes.importMarkdown(text.filter { it.isNotEmpty() }.joinToString("\n\n")).also { id ->
                        ids[i] = id
                        places.getOrNull(seed.folder)?.let { notes.moveNote(id, it) }
                        if (seed.pinned) notes.setPinned(id, true)
                    }
                }
                repeat(fill) { i ->
                    val at = i % (FOLDERS.size + 1)
                    val (en, enText, ar, arText) = FILL[at]
                    val id = notes.importMarkdown("# ${(if (arabic) ar else en).replace("%", (i / 7 + 1).toString())}\n\n${if (arabic) arText else enText}")
                    places.getOrNull(at)?.let { notes.moveNote(id, it) }
                }
                SEEDS.indices.reversed().forEach { write(it) }
            }
            if (months == 0) return MapLibrary(app, ids.map { it!! }, arabic)
            // Only another device's notes come with dates of their own.
            val dated = AppHarness { copy(defaultView = LibraryLayout.List).trying(Experiment.NoteMap, true).change() }
            runBlocking {
                dated.notes.mergeLibrary(notes.syncing { it.libraryState() })
                if (known) dated.notes.knowNoteMap()
                val now = System.currentTimeMillis()
                val every = app.all().map { it.id }.let { all -> all.sortedBy { note -> (note.value.hashCode() * 31).mod(all.size) } }
                every.forEachIndexed { i, id ->
                    val created = now - (months * 30L * DAY * (every.size - i) / every.size) + DAY / 3
                    val edited = created + (now - created) * (i * 7 % 10) / 11
                    dated.notes.receiveNote("elsewhere", id, notes.syncing { it.exportNote(id) }, created, edited)
                }
            }
            return MapLibrary(dated, ids.map { it!! }, arabic)
        }

        private const val DAY = 86_400_000L

        private val FOLDERS = listOf(
            Triple("Work", "العمل", "indigo"),
            Triple("Flat", "الشقة", "tangerine"),
            Triple("Travel", "السفر", "sky"),
            Triple("Books", "كتب", "berry"),
            Triple("Ideas", "أفكار", "green"),
            Triple("Health", "الصحة", "rose"),
        )

        private class Seed(val folder: Int, val title: String, val text: String, val tags: List<String>, val titleAr: String, val textAr: String, val tagsAr: List<String>, val pinned: Boolean, val todos: Int)

        private val SEEDS = listOf(
            Seed(0, "Q1 plan", "Three goals only: ship the new version, answer customers faster, and hire a designer.", listOf("plan"), "خطة الربع الأول", "ثلاثة أهداف فقط: إطلاق النسخة الجديدة، تقليل زمن الرد على العملاء، وتوظيف مصمم.", listOf("خطة"), pinned = true, todos = 3),
            Seed(1, "Flat lease", "The lease ends on 30 June. Two months' notice, and the deposit comes back within two weeks.", listOf("important"), "عقد الشقة", "ينتهي العقد في 30 يونيو. الإشعار قبل شهرين، والتأمين يُعاد خلال أسبوعين من التسليم.", listOf("مهم"), pinned = true, todos = 1),
            Seed(1, "Marcus the builder", "Starts on Saturday. Paint first, then the floor. The second payment once the kitchen is done.", listOf("paint"), "المقاول أبو خالد", "يبدأ يوم السبت. الدهان أولًا ثم الأرضية. الدفعة الثانية بعد انتهاء المطبخ.", listOf("دهان"), pinned = false, todos = 2),
            Seed(1, "Paint colours", "Warm white in the living room, grey green in the bedroom. Try a sample on the north wall before buying.", listOf("paint"), "ألوان الدهان", "الصالة أبيض دافئ، غرفة النوم أخضر رمادي. تجربة عينة على الجدار الشمالي قبل الشراء.", listOf("دهان"), pinned = false, todos = 1),
            Seed(2, "Istanbul trip", "Four nights in April. A hotel near the tram, and one night on the Asian side.", listOf("travel"), "رحلة إسطنبول", "أربع ليالٍ في أبريل. الفندق قريب من الترام، وليلة واحدة في الجانب الآسيوي.", listOf("سفر"), pinned = true, todos = 4),
            Seed(4, "Quick ideas", "A note that grows out of its card. A map like a desk with papers on it, not a sky full of stars.", listOf("design"), "أفكار سريعة", "ملاحظة تنمو من بطاقتها. خريطة تشبه مكتبًا عليه أوراق، لا سماء فيها نجوم.", listOf("تصميم"), pinned = false, todos = 0),
            Seed(3, "Atomic Habits", "Small changes add up. Make the habit obvious, attractive, easy and satisfying.", listOf("book"), "العادات الذرية", "التغيير الصغير يتراكم. اجعل العادة واضحة وجذابة وسهلة ومُرضية.", listOf("كتاب"), pinned = false, todos = 0),
            Seed(4, "The app project", "What does someone open every day? Start from that question and not from the list of features.", listOf("design"), "مشروع التطبيق", "ما الذي يفتحه المستخدم كل يوم؟ البداية من هذا السؤال وليس من قائمة الميزات.", listOf("تصميم"), pinned = true, todos = 5),
            Seed(5, "Morning routine", "Water, a twenty minute walk, then the first hour of work without the phone.", listOf("habit"), "روتين الصباح", "ماء، مشي عشرين دقيقة، ثم أول ساعة عمل بلا هاتف.", listOf("عادة"), pinned = false, todos = 2),
            Seed(6, "The plumber's number", "Comes in the evening after five. Good for small repairs, and sends a price before the visit.", emptyList(), "رقم السباك", "يأتي مساءً بعد الخامسة. جيد في الأعطال الصغيرة، ويرسل السعر قبل الزيارة.", emptyList(), pinned = false, todos = 0),
            Seed(2, "Packing list", "Passport, charger, a plug adapter, a light jacket and the allergy tablets.", listOf("travel"), "قائمة الحقيبة", "الجواز، الشاحن، محول الكهرباء، جاكيت خفيف، ودواء الحساسية.", listOf("سفر"), pinned = false, todos = 6),
            Seed(6, "A thought I had", "Places help you remember more than order does.", emptyList(), "كلمة خطرت لي", "المكان يساعد على التذكر أكثر من الترتيب.", emptyList(), pinned = false, todos = 0),
            Seed(0, "Design team meeting", "We go over the first three screens. Still open: where the create button lives.", listOf("meeting"), "اجتماع فريق التصميم", "نراجع الشاشات الثلاث الأولى. سؤال مفتوح عن مكان زر الإنشاء.", listOf("اجتماع"), pinned = false, todos = 2),
            Seed(0, "Questions for the designer", "Tell me about a decision you regret. What did you last take out of a design?", listOf("hiring"), "أسئلة مقابلة المصمم", "احكِ لي عن قرار ندمت عليه. ما آخر شيء حذفته من تصميم؟", listOf("توظيف"), pinned = false, todos = 0),
            Seed(0, "Release checklist", "Bump the version, run the smoke test on a real phone, write the notes, then ship.", listOf("plan"), "Release checklist", "Bump the version, run the smoke test on a real phone, write the notes, then ship.", listOf("خطة"), pinned = false, todos = 4),
            Seed(0, "Customer notes", "Heard most: search misses words with accents, and people want an automatic backup.", listOf("customers"), "ملاحظات العملاء", "الأكثر تكرارًا: البحث لا يجد الكلمات بالهمزة، والرغبة في نسخة احتياطية تلقائية.", listOf("عملاء"), pinned = false, todos = 1),
            Seed(0, "Budget for the year", "Servers cost less than we thought, translation more. Look again every quarter.", listOf("money"), "ميزانية السنة", "الخوادم أقل مما توقعنا، والترجمة أعلى. مراجعة كل ربع.", listOf("مال"), pinned = false, todos = 1),
            Seed(1, "Kitchen measurements", "The long wall is 3.40 m, the window 1.10 m high, and 90 cm between the hob and the sink.", listOf("sizes"), "قياسات المطبخ", "الحائط الطويل 3.40م، ارتفاع النافذة 1.10م، والمسافة بين الموقد والمغسلة 90سم.", listOf("قياس"), pinned = false, todos = 0),
            Seed(1, "Living room furniture", "A three-seat sofa, a light wooden table, and lamps at the side instead of the ceiling.", listOf("buy"), "أثاث الصالة", "كنبة ثلاثية، طاولة خشب فاتح، وإضاءة جانبية بدل السقف.", listOf("شراء"), pinned = false, todos = 3),
            Seed(1, "Electricity bill", "Up in August because of the old air conditioner. Compare once it is replaced.", listOf("money"), "فاتورة الكهرباء", "ارتفعت في أغسطس بسبب المكيف القديم. مقارنة بعد التغيير.", listOf("مال"), pinned = false, todos = 0),
            Seed(2, "Istanbul budget", "Flights are a third of it. We leave a fifth of the budget without a plan.", listOf("money"), "ميزانية إسطنبول", "الطيران ثلث المبلغ. نترك خُمس الميزانية بلا خطة.", listOf("مال"), pinned = false, todos = 1),
            Seed(2, "Restaurants we tried", "Breakfast is better and quieter on the Asian side. No need to book midweek.", listOf("food"), "مطاعم مجربة", "الإفطار التركي في الجانب الآسيوي أفضل وأهدأ. الحجز غير ضروري وسط الأسبوع.", listOf("طعام"), pinned = false, todos = 0),
            Seed(2, "Trabzon in summer", "Mild weather and green hills. A car is a must, and it could come right after the Istanbul trip.", listOf("travel"), "طرابزون في الصيف", "الجو معتدل والمرتفعات خضراء. السيارة ضرورية، وقد نذهب بعد رحلة إسطنبول مباشرة.", listOf("سفر"), pinned = false, todos = 0),
            Seed(2, "Schengen visa", "The appointment at least six weeks before travelling. Bank statements for three months.", listOf("important"), "تأشيرة شنغن", "الموعد قبل السفر بستة أسابيع على الأقل. كشف حساب ثلاثة أشهر.", listOf("مهم"), pinned = false, todos = 2),
            Seed(3, "The Design of Everyday Things", "A door that needs a sign saying “push” is a badly designed door.", listOf("book", "design"), "تصميم الأشياء اليومية", "الباب الذي يحتاج لافتة «ادفع» باب سيئ التصميم.", listOf("كتاب", "تصميم"), pinned = false, todos = 0),
            Seed(3, "The Laws of Simplicity", "Taking away is harder than adding, because it asks for a decision.", listOf("book"), "فن التبسيط", "الحذف أصعب من الإضافة لأنه يطلب قرارًا.", listOf("كتاب"), pinned = false, todos = 0),
            Seed(3, "Reading list", "Five books this year are enough, as long as I write a page about each.", listOf("book"), "قائمة القراءة", "خمسة كتب هذا العام تكفي، بشرط أن أكتب عن كل واحد صفحة.", listOf("كتاب"), pinned = true, todos = 5),
            Seed(3, "Moonwalking with Einstein", "Memory palaces: we remember places far better than lists.", listOf("book", "memory"), "Moonwalking with Einstein", "Memory palaces: we remember places far better than lists.", listOf("كتاب", "ذاكرة"), pinned = false, todos = 0),
            Seed(4, "The memory palace", "Put the idea in a room you know. Go back to the room and the idea is there.", listOf("memory"), "قصر الذاكرة", "ضع الفكرة في غرفة تعرفها. حين تعود للغرفة تجد الفكرة.", listOf("ذاكرة"), pinned = false, todos = 0),
            Seed(4, "Possible names", "A short name, easy to say in Arabic and English, that doesn't describe the feature.", listOf("design"), "أسماء محتملة", "اسم قصير، يُنطق بالعربية والإنجليزية، ولا يصف الميزة.", listOf("تصميم"), pinned = false, todos = 0),
            Seed(4, "Why write?", "We write to think, not to keep what we thought.", listOf("writing"), "لماذا نكتب؟", "نكتب لنفكر، لا لنحفظ ما فكرنا فيه.", listOf("كتابة"), pinned = false, todos = 0),
            Seed(4, "A post about simplicity", "It begins with the story of the door, then three examples from a phone.", listOf("writing"), "تدوينة عن البساطة", "تبدأ بقصة الباب، ثم ثلاثة أمثلة من الهاتف.", listOf("كتابة"), pinned = false, todos = 2),
            Seed(5, "Blood test results", "Vitamin D is low. Test again in three months.", listOf("important"), "نتائج التحاليل", "فيتامين د منخفض. إعادة الفحص بعد ثلاثة أشهر.", listOf("مهم"), pinned = false, todos = 1),
            Seed(5, "Back exercises", "Three moves every evening, ten times each.", listOf("habit"), "تمارين الظهر", "ثلاث حركات كل مساء، عشر مرات لكل واحدة.", listOf("عادة"), pinned = false, todos = 1),
            Seed(5, "Sleep", "The best nights are the ones when the phone stays outside the room.", listOf("habit"), "النوم", "أفضل الليالي هي التي أترك فيها الهاتف خارج الغرفة.", listOf("عادة"), pinned = false, todos = 0),
            Seed(6, "Holiday presents", "A book for Sara, perfume for my mother, and a building set for Yasin.", listOf("buy"), "هدايا العيد", "كتاب لسارة، عطر لأمي، ولعبة تركيب لياسين.", listOf("شراء"), pinned = false, todos = 3),
            Seed(6, "Shakshuka recipe", "Ripe tomatoes matter more than spices. A low heat for ten minutes.", listOf("food"), "وصفة الشكشوكة", "الطماطم الناضجة أهم من البهارات. نار هادئة عشر دقائق.", listOf("طعام"), pinned = false, todos = 0),
        )

        private class Link(val from: Int, val to: Int, val en: String, val ar: String)

        private val LINKS = listOf(
            Link(2, 1, "No changes to the walls before going over the [[1]] with the landlord.", "لا تغييرات في الجدران قبل مراجعة [[1]] مع المالك."),
            Link(2, 3, "He buys the tins from [[3]].", "يشتري المقاول العلب بحسب [[3]]."),
            Link(4, 10, "Two days before we leave I open the [[10]].", "قبل السفر بيومين أفتح [[10]]."),
            Link(7, 5, "The first shape of it was in [[5]].", "أول شكل للفكرة كان في [[5]]."),
            Link(8, 6, "It began a week after reading [[6]].", "بدأت بعد قراءة [[6]] بأسبوع."),
            Link(0, 14, "The launch goes through the [[14]].", "الإطلاق يمر عبر [[14]]."),
            Link(0, 13, "Hiring: start from [[13]].", "التوظيف: ابدأ من [[13]]."),
            Link(0, 16, "The figures are in [[16]].", "الأرقام في [[16]]."),
            Link(12, 7, "Everything about the screens is in [[7]].", "كل ما يخص الشاشات في [[7]]."),
            Link(7, 15, "Put the priorities in order with [[15]].", "رتّب الأولويات حسب [[15]]."),
            Link(15, 14, "The search check was added to the [[14]].", "أُضيف فحص البحث إلى [[14]]."),
            Link(2, 17, "I sent him the [[17]].", "أرسلت له [[17]]."),
            Link(18, 3, "The sofa has to go with the [[3]].", "الكنبة يجب أن تناسب [[3]]."),
            Link(4, 20, "We stay within the [[20]].", "لا نتجاوز ما في [[20]]."),
            Link(4, 21, "We try two of the [[21]].", "نجرب اثنين من [[21]]."),
            Link(26, 24, "Finished [[24]].", "انتهيت من [[24]]."),
            Link(26, 25, "Next, [[25]].", "التالي [[25]]."),
            Link(26, 6, "I read [[6]] again in January.", "أعيد قراءة [[6]] في يناير."),
            Link(31, 24, "The door comes from [[24]].", "مثال الباب من [[24]]."),
            Link(31, 25, "The ending comes from [[25]].", "الخاتمة من [[25]]."),
            Link(28, 27, "The idea is from [[27]].", "الفكرة من [[27]]."),
            Link(7, 24, "The principle is from [[24]].", "المبدأ من [[24]]."),
            Link(8, 34, "The morning begins the night before: [[34]].", "يبدأ الصباح من الليل: [[34]]."),
            Link(8, 33, "After the walk, [[33]].", "بعد المشي [[33]]."),
            Link(30, 31, "I went on in [[31]].", "توسعت في [[31]]."),
            Link(7, 29, "Nothing chosen from [[29]] yet.", "لم نختر من [[29]] بعد."),
        )

        private val FILL = listOf(
            listOf("Weekly meeting %", "What is done, what is late, and who needs help before Thursday.", "اجتماع الأسبوع %", "ما تم، وما تأخر، ومن يحتاج مساعدة قبل الخميس."),
            listOf("Repair visit %", "What was fixed today and what waits for the next visit.", "زيارة الصيانة %", "ما أُصلح اليوم وما بقي للزيارة القادمة."),
            listOf("Day % in the city", "A long walk, and a small café worth going back to.", "يوم % في المدينة", "مشي طويل، ومقهى صغير يستحق العودة إليه."),
            listOf("Quotes %", "Lines I marked while reading on the way.", "اقتباسات %", "جمل علّمت تحتها وأنا أقرأ في الطريق."),
            listOf("Idea number %", "It began with a question I have no answer to yet.", "فكرة رقم %", "بدأت من سؤال، ولم أعرف جوابه بعد."),
            listOf("Week % in numbers", "Weight, hours of sleep, and how many days I walked.", "قياس الأسبوع %", "الوزن، ساعات النوم، وعدد أيام المشي."),
            listOf("Draft %", "Two lines written in a hurry, looking for a place.", "مسودة %", "سطران كُتبا على عجل، يحتاجان مكانًا."),
        )
    }
}
