// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.SettingsRepository
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.engine.NoteStore
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.AppLanguage
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.Experiment
import app.sheaf.core.model.LibraryLayout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test

/**
 * What each frame of a movement costs, everywhere something moves, on a library with one note of `-Dsheaf.frames=<lines>`
 * lines; skipped without it:
 *
 * `./gradlew :app:shared:jvmTest --tests '*.Frames' -Dsheaf.frames=5000 -Psheaf.rustRelease=true`
 *
 * For each movement it says the work of its average, slow (one in fifty) and worst frame in milliseconds, how many
 * composables ran in a frame, and for how many of a hundred frames the app asked at all: a page on which nothing happens
 * should ask for none. The times are the main thread's; what a phone's graphics chip does isn't among them, as nearly
 * every pixel is cut away before it is drawn; with `-Dsheaf.frames.drawn=true` all are drawn, by the processor, which is
 * slow but says how much there is to draw in one build and in another. At 120 frames a second there are 8.3 ms for a frame, and a phone is several
 * times slower than a computer: compare two builds on one machine.
 */
@OptIn(ExperimentalTestApi::class, InternalComposeTracingApi::class, InternalComposeUiApi::class)
class Frames {
    private val drawn = System.getProperty("sheaf.frames.drawn").toBoolean()
    private val lines = LinkedHashMap<String, MutableList<DoubleArray>>()

    @Test
    fun measure() {
        val count = System.getProperty("sheaf.frames").orEmpty().toIntOrNull() ?: return
        val only = System.getProperty("sheaf.frames.only").orEmpty()
        val store = noteEngine().openStore(Files.createTempDirectory("sheaf-frames").toString())
        fill(store, count)
        var round = 0
        val movements = listOf<Pair<String, (String) -> Unit>>(
            "list" to { overLibrary(store, it) },
            "gallery" to { overLibrary(store, it) { copy(defaultView = LibraryLayout.Gallery) } },
            "note" to { inLongNote(store, round) },
            "todos" to { places(store) },
            "settings" to { settings(store) },
            "map" to { map(store) },
            "glass" to { overLibrary(store, it) { copy(defaultView = LibraryLayout.List).trying(Experiment.LiquidGlass, true) } },
        )
        repeat(ROUNDS) {
            round = it
            for ((name, run) in movements) if (only in name) run(name)
            // The first rounds warm the JVM up.
            if (round < WARM_UP) lines.clear()
        }
        val width = lines.keys.maxOf { it.length }
        println("\nFRAMES ${"a note of $count lines".padEnd(width)}   average      slow     worst  composed     asked")
        for ((name, runs) in lines) {
            println("FRAMES ${name.padEnd(width)} " + (0 until 5).joinToString("") { i -> "%10.2f".format(runs.map { it[i] }.sorted()[runs.size / 2]) })
        }
    }

    private fun fill(store: NoteStore, count: Int) {
        val words = "the plan team meeting budget launch review kitchen garden خطة الفريق اجتماع ميزانية".split(' ')
        val dice = java.util.Random(7)
        fun sentence(length: Int) = List(length) { words[dice.nextInt(words.size)] }.joinToString(" ")
        fun line(i: Int, name: String) = when (i % 10) {
            0 -> "## $name line $i ${sentence(3)}"
            2, 3 -> "- $name line $i ${sentence(8)}"
            4, 5 -> "- [ ] $name line $i ${sentence(6)}"
            6 -> "> $name line $i ${sentence(12)}"
            7 -> "$name line $i **${sentence(3)}** and *${sentence(2)}* with [a link](https://example.org) ${sentence(12)}"
            else -> "$name line $i ${sentence(6 + dice.nextInt(30))}"
        }
        val folders = List(8) { store.createFolder("Folder $it", null) }
        repeat(300) { i ->
            val id = store.importMarkdown("# ${sentence(3)} $i\n\n" + List(4 + dice.nextInt(12)) { line(it, "Text") }.joinToString("\n\n") + "\n\n#tag${i % 17}\n")
            if (i % 3 == 0) store.moveNote(id, folders[i % folders.size])
        }
        val long = List(count) { line(it, "Long") }.joinToString("\n\n")
        // One for each round, since each writes in it.
        repeat(ROUNDS) { store.importMarkdown("# Massive note $it\n\n$long") }
        runBlocking { settings(store) { copy(language = AppLanguage.English) } }
    }

    private suspend fun settings(store: NoteStore, change: AppSettings.() -> AppSettings) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        SettingsRepository(store, scope, Dispatchers.IO).update { it.change() }
        scope.cancel()
    }

    private fun overLibrary(store: NoteStore, name: String, change: AppSettings.() -> AppSettings = { copy(defaultView = LibraryLayout.List) }) = app(store, change) {
        still("$name: still")
        fling("$name: fling")
        if (name != "list") return@app
        onNode(hasContentDescription(EnglishStrings.openMenu)).performClick().also { frames("drawer: opens", 60) }
        settleUi()
        still("drawer: still")
        onAllNodes(isRoot()).onFirst().performTouchInput { down(Offset(width - 5f, height / 2f)); up() }
        frames("drawer: closes", 60)
    }

    private fun inLongNote(store: NoteStore, round: Int) = app(store) {
        val started = System.nanoTime()
        mainClock.autoAdvance = false
        onNode(hasText("Massive note $round")).performClick()
        while (onAllNodes(hasText("Long line", substring = true) and hasSetTextAction()).fetchSemanticsNodes(false).isEmpty()) {
            check(System.nanoTime() - started < 20_000_000_000) { "the note never opened" }
            mainClock.advanceTimeByFrame()
        }
        note("note: until its text shows", listOf((System.nanoTime() - started) / 1e6), listOf(0), 0.0)
        mainClock.autoAdvance = true
        settleUi()
        still("note: still")
        fling("note: fling")
        fling("note: fling back", back = true)

        val field = onAllNodes(hasText("Long line", substring = true) and hasSetTextAction()).onFirst()
        field.requestFocus()
        settleUi()
        edits("note: a letter", 40) { type("a") }
        edits("note: Enter", 10) { type("\n") }
        still("note: still, with a caret", 240)
        edits("note: a box ticked", 10) {
            press(onAllNodes(isToggleable()).onFirst())
        }
        edits("note: undo", 10) { press(onAllNodes(hasContentDescription(EnglishStrings.undo) and hasClickAction()).onFirst()) }
    }

    private fun places(store: NoteStore) = app(store) {
        onNodeWithTag("dock:todos").performClick()
        frames("to-dos: opens", 40)
        settleUi()
        still("to-dos: still")
        fling("to-dos: fling")
    }

    private fun settings(store: NoteStore) = app(store, start = ShellStart(ShellRoute(detail = DetailKey.Settings))) {
        still("settings: still")
        fling("settings: fling")
    }

    private fun map(store: NoteStore) = app(store, { copy(defaultView = LibraryLayout.List).trying(Experiment.NoteMap, true) }) {
        onNodeWithTag("dock:map").performClick()
        frames("map: opens", 90)
        settleUi()
        still("map: still")
        val map = onNodeWithTag("note-map")
        mainClock.autoAdvance = false
        map.performTouchInput { down(center) }
        frames("map: carried about", 60) { map.performTouchInput { moveBy(Offset(if (it < 30) 6f else -6f, 3f)) } }
        map.performTouchInput { up() }
        repeat(60) { mainClock.advanceTimeByFrame() }
        map.performTouchInput { down(0, center - Offset(40f, 40f)); down(1, center + Offset(40f, 40f)) }
        frames("map: pinched", 60) { i ->
            val by = if (i < 30) 3f else -3f
            map.performTouchInput { updatePointerBy(0, Offset(-by, -by)); updatePointerBy(1, Offset(by, by)); move() }
        }
        map.performTouchInput { up(0); up(1) }
        mainClock.autoAdvance = true
    }

    /** The app on a phone over [store], as a new process would find it. */
    private fun app(store: NoteStore, change: AppSettings.() -> AppSettings = { copy(defaultView = LibraryLayout.List, experiments = emptySet()).trying(Experiment.NoteMap, false) }, start: ShellStart = ShellStart(), block: suspend ComposeUiTest.() -> Unit) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            runBlocking { settings(store, change) }
            SkikoComposeUiTest(width = 390, height = 844, density = Density(1f)).runTest {
                val notes = NoteRepository(store, scope, Dispatchers.IO)
                val settings = SettingsRepository(store, scope, Dispatchers.IO)
                notes.preload(settings.settings.value.sort)
                setContent {
                    Box(if (drawn) Modifier else Modifier.drawWithContent { clipRect(right = 1f, bottom = 1f) { this@drawWithContent.drawContent() } }) {
                        SheafRoot(notes = notes, settings = settings, start = start)
                    }
                }
                settleUi()
                block()
            }
        } finally {
            scope.cancel()
        }
    }

    private fun ComposeUiTest.type(text: String) {
        val insert = checkNotNull(onNode(isFocused()).fetchSemanticsNode().config[SemanticsActions.InsertTextAtCursor].action)
        runOnUiThread { insert(AnnotatedString(text)) }
    }

    private fun ComposeUiTest.press(node: SemanticsNodeInteraction) {
        val click = checkNotNull(node.fetchSemanticsNode().config[SemanticsActions.OnClick].action)
        runOnUiThread { click() }
    }

    /** Four throws of a finger over the page, and what each frame of them and of the page's run-out did. */
    private fun ComposeUiTest.fling(name: String, back: Boolean = false) {
        val page = onAllNodes(isRoot()).onFirst()
        movement(name) { frame ->
            repeat(4) {
                page.performTouchInput { down(Offset(center.x, height * if (back) 0.3f else 0.75f)) }
                repeat(8) { frame { page.performTouchInput { moveBy(Offset(0f, if (back) 50f else -50f)) } } }
                page.performTouchInput { up() }
                repeat(45) { frame {} }
            }
        }
    }

    private fun ComposeUiTest.frames(name: String, count: Int, before: (Int) -> Unit = {}) = movement(name) { frame -> repeat(count) { i -> frame { before(i) } } }

    /** [count] edits, each with the two frames that show it and a pause as between two taps. */
    private fun ComposeUiTest.edits(name: String, count: Int, edit: (Int) -> Unit) = movement(name) { frame ->
        repeat(count) { i ->
            frame(timed = true) { edit(i) }
            repeat(3) { mainClock.advanceTimeByFrame() }
        }
    }

    /** Two seconds in which nobody does anything. */
    private fun ComposeUiTest.still(name: String, count: Int = 120) = frames(name, count)

    private fun interface FrameRun {
        fun run(timed: Boolean, before: () -> Unit)
        operator fun invoke(timed: Boolean = false, before: () -> Unit) = run(timed, before)
    }

    /** Runs [block], whose every call of its argument is a frame. What comes before a frame counts only where it is said to be timed. */
    private fun ComposeUiTest.movement(name: String, block: (FrameRun) -> Unit) {
        val auto = mainClock.autoAdvance
        mainClock.autoAdvance = false
        val took = ArrayList<Double>()
        val ran = ArrayList<Int>()
        var composables = 0
        var asked = 0
        val test = this as SkikoComposeUiTest
        val names = if (System.getProperty("sheaf.frames.names").toBoolean()) HashMap<String, Int>() else null
        Composer.setTracer(object : CompositionTracer {
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
                composables++
                if (names != null) names.merge(info.substringBefore(" ("), 1, Int::plus)
            }

            override fun traceEventEnd() = Unit

            override fun isTraceInProgress() = true
        })
        try {
            block { timed, before ->
                composables = 0
                val early = System.nanoTime()
                before()
                if (test.hasPendingWork() || test.scene.hasPendingDraw || test.scene.hasPendingMeasureOrLayout) asked++
                val from = if (timed) early else System.nanoTime()
                mainClock.advanceTimeByFrame()
                took += (System.nanoTime() - from) / 1e6
                ran += composables
                // What loads beside the frames gets the time it has on a screen.
                val left = FRAME_NANOS - (System.nanoTime() - early)
                if (left > 0) Thread.sleep(left / 1_000_000, (left % 1_000_000).toInt())
            }
        } finally {
            Composer.setTracer(null)
        }
        names?.entries?.sortedByDescending { it.value }?.take(40)?.forEach { println("NAMES $name ${it.value} ${it.key}") }
        note(name, took, ran, asked * 100.0 / took.size)
        mainClock.autoAdvance = auto
    }

    private fun note(name: String, took: List<Double>, ran: List<Int>, asked: Double) {
        val sorted = took.sorted()
        lines.getOrPut(name) { ArrayList() } += doubleArrayOf(took.average(), sorted[(sorted.size * 0.98).toInt().coerceAtMost(sorted.size - 1)], sorted.last(), ran.average(), asked)
    }

    private companion object {
        const val ROUNDS = 3
        const val WARM_UP = 1
        const val FRAME_NANOS = 8_333_333L
    }
}
