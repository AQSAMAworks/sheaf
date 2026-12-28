// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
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
import app.sheaf.core.model.Experiment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test

/**
 * How long the app takes to do what people wait for, on a library of `-Dsheaf.speed=<notes>` notes; skipped without it:
 *
 * `./gradlew :app:shared:jvmTest --tests '*Speed' -Dsheaf.speed=600 -Psheaf.rustRelease=true`
 *
 * "Until" times are what a person would wait: frames come every 16 ms as on a phone's screen, so waits built into the
 * app, animations and work all count. "Work" times are the thread's own, with nothing waited for. Compare two builds
 * on one machine; a phone is several times slower.
 */
@OptIn(ExperimentalTestApi::class)
class Speed {
    private val results = LinkedHashMap<String, MutableList<Double>>()

    @Test
    fun measure() {
        val count = System.getProperty("sheaf.speed").orEmpty().toIntOrNull() ?: return
        val store = noteEngine().openStore(Files.createTempDirectory("sheaf-speed").toString())
        fill(store, count)
        repeat(ROUNDS) { round ->
            openAndSearch(store)
            write(store, "Short note", "Short line 3")
            write(store, "Long note", "Long line 3")
            for (glass in listOf(false, true)) inAndOut(store, glass)
            // The first rounds warm the JVM up.
            if (round < WARM_UP) results.clear()
        }
        val width = results.keys.maxOf { it.length }
        println("\nSPEED, $count notes, in milliseconds")
        for ((name, times) in results) println("SPEED ${name.padEnd(width)} ${"%9.2f".format(times.sorted()[times.size / 2])}")
    }

    private fun fill(store: NoteStore, count: Int) {
        val words = "the plan team meeting budget launch review kitchen garden خطة الفريق اجتماع ميزانية".split(' ')
        val dice = java.util.Random(7)
        fun sentence(length: Int) = List(length) { words[dice.nextInt(words.size)] }.joinToString(" ")
        val folders = List(8) { store.createFolder("Folder $it", null) }
        fun lines(name: String, count: Int) = (0 until count).joinToString("\n\n") { if (it % 5 == 4) "- [ ] $name line $it ${sentence(4)}" else "$name line $it ${sentence(9)}" }
        repeat(count) { i ->
            val id = store.importMarkdown("# ${sentence(3)} $i\n\n" + lines("Text", 4 + dice.nextInt(25)) + "\n\n#tag${i % 17}\n")
            if (i % 3 == 0) store.moveNote(id, folders[i % folders.size])
        }
        store.importMarkdown("# Long note\n\n" + (0 until 1_500).joinToString("\n\n") { if (it == 3) "Long line 3" else "Long line $it ${sentence(9)}" })
        store.importMarkdown("# Short note\n\n" + (0 until 25).joinToString("\n\n") { if (it == 3) "Short line 3" else "Short line $it ${sentence(9)}" })
        runBlocking { SettingsRepository(store, this, Dispatchers.IO).update { it.copy(language = AppLanguage.English) } }
    }

    private fun openAndSearch(store: NoteStore) = app(store, splash = true) { started ->
        waitUntil("open the app until its notes show", since = started) { shows(hasText("Short note")) && !shows(hasContentDescription(EnglishStrings.appName)) }
        settleUi()

        val list = onAllNodes(isRoot()).onFirst()
        mainClock.autoAdvance = false
        val frames = ArrayList<Double>()
        repeat(4) {
            list.performTouchInput { down(Offset(center.x, height * 0.7f)) }
            repeat(12) {
                list.performTouchInput { moveBy(Offset(0f, -40f)) }
                frames += work { mainClock.advanceTimeByFrame() }
            }
            list.performTouchInput { up() }
            repeat(30) { frames += work { mainClock.advanceTimeByFrame() } }
        }
        note("scroll the list, work per frame", frames.average())
        note("an empty frame, which every work time includes", List(40) { work { mainClock.advanceTimeByFrame() } }.sorted()[20])
        note("scroll the list, work of its slowest frames", frames.sorted()[(frames.size * 0.98).toInt()])
        mainClock.autoAdvance = true

        onNode(hasTestTag("dock:search")).performClick()
        settleUi()
        val field = onNode(hasSetTextAction())
        var typed = ""
        for (letter in listOf("m", "e", "e", "t")) {
            typed += letter
            val at = System.nanoTime()
            field.performTextInput(letter)
            waitUntil(if (typed.length == 1) "search, first letter until its results" else "search, next letter until its results", since = at) {
                shows(SemanticsMatcher("results for $typed") { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.endsWith("“$typed”") } == true })
            }
        }
    }

    private fun write(store: NoteStore, title: String, line: String) = app(store, splash = false) {
        settleUi()
        val opened = System.nanoTime()
        onNode(hasText(title)).performClick()
        waitUntil("$title: open it until its text shows", since = opened) { shows(hasText(line, substring = true) and hasSetTextAction()) }
        waitUntil("$title: open it until the list has gone", since = opened) { !shows(hasTestTag("dock:search")) }
        settleUi()

        val field = onNode(hasText(line, substring = true) and hasSetTextAction())
        field.requestFocus()
        settleUi()
        mainClock.autoAdvance = false
        val keys = List(40) {
            work { type(field, "a") }
        }
        note("$title: a keystroke, work", keys.sorted()[keys.size / 2])
        note("$title: a keystroke, composables run", composablesRun { type(field, "a") }.toDouble())
        val enter = List(8) {
            // Each on the line it is on now.
            work { type(onNode(isFocused()), "\n") }
        }
        note("$title: Enter, work", enter.sorted()[enter.size / 2])
        mainClock.autoAdvance = true
        settleUi()

        val left = System.nanoTime()
        goBack()
        waitUntil("$title: back until only the list shows", since = left) { shows(hasTestTag("dock:search")) && shows(hasText(title)) && !shows(hasContentDescription(EnglishStrings.backToNotes)) }
    }

    /** Into a note and back, frame by frame: what each frame of the movement had to do, which decides whether it is on time. */
    private fun inAndOut(store: NoteStore, glass: Boolean) {
        runBlocking { SettingsRepository(store, this, Dispatchers.IO).update { it.copy(experiments = if (glass) setOf(Experiment.LiquidGlass) else emptySet()) } }
        app(store, splash = false) {
            settleUi()
            for (count in listOf(false, true)) {
                mainClock.autoAdvance = false
                movement("open a note" + if (glass) " under glass" else "", count) { onNode(hasText("Short note")).performClick() }
                mainClock.autoAdvance = true
                settleUi()
                mainClock.autoAdvance = false
                movement("close a note" + if (glass) " under glass" else "", count) { goBack() }
                mainClock.autoAdvance = true
                settleUi()
            }
        }
        runBlocking { SettingsRepository(store, this, Dispatchers.IO).update { it.copy(experiments = emptySet()) } }
    }

    /** Counting composables slows a frame down, so a movement is timed once and counted another time. */
    private fun ComposeUiTest.movement(name: String, count: Boolean, start: () -> Unit) {
        start()
        // Two thirds of a second at a phone's pace, so that what loads beside the frames comes as early as it does there.
        val frames = List(80) {
            val from = System.nanoTime()
            val seen = if (count) composablesRun { mainClock.advanceTimeByFrame() }.toDouble() else work { mainClock.advanceTimeByFrame() }
            val left = 8_333_333 - (System.nanoTime() - from)
            if (left > 0) Thread.sleep(left / 1_000_000, (left % 1_000_000).toInt())
            seen
        }
        if (count) {
            note("$name: composables run, all frames", frames.sum())
            note("$name: frames that ran more than 20", frames.count { it > 20 }.toDouble())
        } else {
            note("$name: work, average frame", frames.average())
            note("$name: work, 4th slowest frame", frames.sorted()[frames.size - 4])
            note("$name: work, slowest frame", frames.max())
        }
    }

    /** The app on a phone over [store], as a new process would find it; [block] gets when it was started. */
    private fun app(store: NoteStore, splash: Boolean, block: suspend ComposeUiTest.(started: Long) -> Unit) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            SkikoComposeUiTest(width = 390, height = 844, density = Density(1f)).runTest {
                val started = System.nanoTime()
                val notes = NoteRepository(store, scope, Dispatchers.IO)
                val settings = SettingsRepository(store, scope, Dispatchers.IO)
                // As the platforms do before their first frame.
                notes.preload(settings.settings.value.sort)
                mainClock.autoAdvance = false
                setContent { SheafRoot(notes = notes, settings = settings, playLaunchAnimation = splash) }
                mainClock.autoAdvance = true
                block(started)
            }
        } finally {
            scope.cancel()
        }
    }

    private fun ComposeUiTest.shows(matcher: SemanticsMatcher) = onAllNodes(matcher).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()

    /** Presses Back in the note's top bar, which may be hidden after writing, where a click would find nothing. */
    private fun ComposeUiTest.goBack() {
        val press = checkNotNull(onNode(hasContentDescription(EnglishStrings.backToNotes) and hasClickAction()).fetchSemanticsNode().config[SemanticsActions.OnClick].action)
        runOnUiThread { press() }
    }

    /** Runs frames at a screen's pace until [done], and notes how long it was since [since]. */
    private fun ComposeUiTest.waitUntil(name: String, since: Long, done: () -> Boolean) {
        mainClock.autoAdvance = false
        var next = System.nanoTime()
        while (!done()) {
            check(System.nanoTime() - since < 20_000_000_000) { "never came: $name" }
            next += FRAME_NANOS
            mainClock.advanceTimeByFrame()
            val left = next - System.nanoTime()
            if (left > 0) Thread.sleep(left / 1_000_000, (left % 1_000_000).toInt()) else next = System.nanoTime()
        }
        note(name, (System.nanoTime() - since) / 1e6)
        mainClock.autoAdvance = true
    }

    /** Types [text] as a keyboard does and draws the frame that shows it, without the test's own search and logging. */
    private fun ComposeUiTest.type(field: SemanticsNodeInteraction, text: String) {
        val insert = checkNotNull(field.fetchSemanticsNode().config[SemanticsActions.InsertTextAtCursor].action)
        runOnUiThread { insert(AnnotatedString(text)) }
        mainClock.advanceTimeByFrame()
    }

    /** How many composables [block] runs: what a phone's main thread has to do, whatever draws the pixels. */
    @OptIn(InternalComposeTracingApi::class)
    private fun composablesRun(block: () -> Unit): Int {
        var run = 0
        Composer.setTracer(object : CompositionTracer {
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
                run++
            }

            override fun traceEventEnd() = Unit

            override fun isTraceInProgress() = true
        })
        try {
            block()
        } finally {
            Composer.setTracer(null)
        }
        return run
    }

    private inline fun work(block: () -> Unit): Double {
        val from = System.nanoTime()
        block()
        return (System.nanoTime() - from) / 1e6
    }

    private fun note(name: String, millis: Double) {
        results.getOrPut(name) { ArrayList() } += millis
    }

    private companion object {
        const val ROUNDS = 7
        const val WARM_UP = 2
        const val FRAME_NANOS = 16_000_000L
    }
}
