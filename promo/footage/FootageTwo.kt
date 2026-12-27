// Records the real app for the second promo film. It is not compiled here: README.md says how to run it.
package app.sheaf.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import app.sheaf.core.model.*
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlinx.coroutines.runBlocking

/** What the second film shows: the search in Arabic, the dock, a note others link to, and the wide window. */
@OptIn(ExperimentalTestApi::class)
class FootageE : Footage() {
    @Test fun arabic() {
        val w = world { copy(language = AppLanguage.Arabic) }
        val notes = listOf(
            "# مكتبة البيت\n\nأَعَدْتُ الكِتَابَ إلى الرَّفّ، وبقي مكانه فارغًا.",
            "# قائمة القراءة\n\nالكتاب الأول ليوسف، والثاني على الطاولة.",
            "# رسالة إلى منى\n\nسألتني عن الكِتاب الذي استعرته في الصيف.",
            "# المعرض\n\nموعد معرض الكتاب يوم الخميس، والدخول مجاني.",
            "# من دفتر جدي\n\nخَيْرُ جَلِيسٍ في الزَّمانِ كِتابُ.",
            "# البحر\n\nالماء بارد في الصباح، والشاطئ لنا وحدنا.",
            "# المشتريات\n\n- [ ] قهوة\n- [x] خبز\n- [ ] ليمون",
        )
        runBlocking { notes.reversed().forEachIndexed { i, md -> w.lived.ages[w.notes.importMarkdown(md)] = TimeUnit.HOURS.toMillis(200L - i * 27) } }
        w.film("arabic", density = 2.6f) {
            roll(16); shot("a")
            tap(ui.onNode(hasTestTag("dock:search"))); roll(26); mark("typing")
            type("كتاب", 9) { ui.onNode(hasSetTextAction()) }
            mark("typed"); roll(80); shot("b")
        }
    }

    @Test fun dock() {
        val w = world(); w.library()
        w.film("dock", density = 2.6f) {
            roll(20); shot("a"); mark("scroll")
            val r = root(); val x = 500f; var y = 1500f
            r.performTouchInput { down(Offset(x, y)) }
            repeat(26) { y -= 26f; r.performTouchInput { moveTo(Offset(x, y)) }; frame() }
            r.performTouchInput { up() }; roll(60); mark("search")
            tap(ui.onNode(hasTestTag("dock:search"))); roll(60); shot("b")
        }
    }

    @Test fun linked() {
        val w = world(); w.library()
        val lisbon = w.idOf("Lisbon")
        runBlocking {
            w.notes.importMarkdown("# Packing\n\nShoes for the hills. See [Lisbon](sheaf://note/${lisbon.value}) before buying a coat.")
            w.notes.importMarkdown("# Pastry list\n\nThe one in [Lisbon](sheaf://note/${lisbon.value}) wins, and it isn't close.")
            w.notes.importMarkdown("# Trains I have loved\n\nTram 28 counts. It is in [Lisbon](sheaf://note/${lisbon.value}).")
        }
        w.film("linked", density = 2.6f, start = ShellStart(ShellRoute().open(lisbon))) { roll(60); shot("a"); roll(60) }
    }
}
