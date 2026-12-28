// Records the real app for the promo film. It is not compiled here: README.md says how to run it.
package app.sheaf.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.SettingsRepository
import app.sheaf.core.designsystem.EnglishStrings
import app.sheaf.core.engine.NoteStore
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.*
import app.sheaf.core.sync.DesktopSyncPlatform
import app.sheaf.core.sync.SyncManager
import app.sheaf.core.sync.SyncState
import app.sheaf.feature.editor.*
import java.io.BufferedOutputStream
import java.io.File
import java.nio.file.Files
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.*
import kotlin.test.Test
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo

private val OUT = File("build/promo-footage").apply { mkdirs() }

/** The store with notes' dates spread out, as the Screenshots harness does. */
internal class LivedStore(private val store: NoteStore) : NoteStore by store {
    val ages = ConcurrentHashMap<NoteId, Long>()
    private fun aged(n: NoteSummary) = ages[n.id]?.let { n.copy(createdAt = n.createdAt - it, updatedAt = n.updatedAt - it) } ?: n
    override fun note(id: NoteId) = store.note(id)?.let(::aged)
    override fun listNotes(trashed: Boolean) = store.listNotes(trashed).map(::aged)
    override fun listView(view: NoteView, sort: NoteSort) = store.listView(view, sort).map(::aged)
    override fun search(query: String, limit: Int) = store.search(query, limit).map { h -> ages[h.id]?.let { h.copy(updatedAt = h.updatedAt - it) } ?: h }
}

@OptIn(ExperimentalTestApi::class)
internal class Take(val ui: SkikoComposeUiTest, val name: String, private val keep: Boolean = true) {
    private var ff: Process? = null
    private var pipe: BufferedOutputStream? = null
    var frames = 0
    val marks = StringBuilder()
    val still = System.getenv("FOOTAGE_STILLS") == "1"

    fun mark(what: String) { marks.append("$frames\t$what\n") }

    fun frame() {
        ui.mainClock.advanceTimeByFrame()
        if (!still) grab()
        frames++
    }

    private fun grab() {
        val bmp = ui.captureToImage().asSkiaBitmap()
        val bytes = bmp.readPixels(ImageInfo(bmp.width, bmp.height, ColorType.BGRA_8888, ColorAlphaType.PREMUL), bmp.width * 4, 0, 0)!!
        if (ff == null) {
            ff = ProcessBuilder(
                "/usr/bin/env", "ffmpeg", "-v", "error", "-y", "-f", "rawvideo", "-pix_fmt", "bgra", "-s", "${bmp.width}x${bmp.height}", "-r", "60", "-i", "-",
                "-vf", "crop=trunc(iw/2)*2:trunc(ih/2)*2:0:0,scale=out_color_matrix=bt709:out_range=tv,format=yuv420p", "-colorspace", "bt709", "-color_primaries", "bt709", "-color_trc", "bt709",
                "-c:v", "libx264", "-preset", "veryfast", "-crf", "12", "-g", "12", "-bf", "0", File(OUT, "$name.mp4").path,
            ).redirectError(File(OUT, "$name.ff.log")).start()
            pipe = BufferedOutputStream(ff!!.outputStream, 1 shl 20)
        }
        pipe!!.write(bytes)
    }

    fun roll(n: Int, each: (Int) -> Unit = {}) = repeat(n) { each(it); frame() }

    fun shot(tag: String) {
        val bmp = ui.captureToImage().asSkiaBitmap()
        File(OUT, "$name-$tag.png").writeBytes(Image.makeFromBitmap(bmp).encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }

    fun end() {
        pipe?.close()
        ff?.waitFor()
        File(OUT, "$name.marks.tsv").writeText(marks.toString() + "$frames\tend\n")
    }

    private val dice = java.util.Random(name.hashCode().toLong())
    fun insert(field: SemanticsNodeInteraction, text: String) {
        val act = checkNotNull(field.fetchSemanticsNode().config[SemanticsActions.InsertTextAtCursor].action)
        ui.runOnUiThread { act(AnnotatedString(text)) }
    }

    /** Types into what is focused, a letter every [pace] frames or so. */
    fun type(text: String, pace: Int = 4, into: () -> SemanticsNodeInteraction = { ui.onNode(isFocused()) }) {
        for (c in text) {
            insert(into(), c.toString())
            val slow = when (c) { ' ' -> pace; '\n' -> pace * 2; '.', ',' -> pace * 2; else -> pace - 1 + dice.nextInt(3) }
            roll(slow.coerceAtLeast(1))
        }
    }
}

@OptIn(ExperimentalTestApi::class)
abstract class Footage {
    internal val s = EnglishStrings

    internal class World(val lived: LivedStore, val notes: NoteRepository, val settings: SettingsRepository, val scope: CoroutineScope, val dir: File)

    internal fun world(dark: Boolean = true, change: AppSettings.() -> AppSettings = { this }): World {
        // Red, as Android 12 and later make it from a red wallpaper; a desktop has no wallpaper to ask.
        AccentSeed::class.java.getDeclaredField("argb").apply { isAccessible = true }.setLong(AccentSeed.Clay, 0xFFE0101CL)
        val dir = Files.createTempDirectory("sheaf-film").toFile()
        val lived = LivedStore(noteEngine().openStore(dir.path))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val w = World(lived, NoteRepository(lived, scope, Dispatchers.IO), SettingsRepository(lived, scope, Dispatchers.IO), scope, dir)
        runBlocking { w.settings.update { it.copy(language = AppLanguage.English, theme = if (dark) ThemeMode.Dark else ThemeMode.Light, dynamicColor = false, pureBlack = true, accent = AccentSeed.Clay).change() } }
        return w
    }

    internal fun World.film(name: String, width: Int = 390, height: Int = 844, density: Float = 2f, start: ShellStart = ShellStart(), media: NoteMedia = NoteMedia.None, sync: SyncManager? = null, act: Take.() -> Unit) {
        SkikoComposeUiTest(width = (width * density).toInt(), height = (height * density).toInt(), density = Density(density)).runTest {
            setContent {
                CompositionLocalProvider {
                    SheafRoot(notes = notes, settings = settings, start = start, media = media, sync = sync, saveExport = { true }, onShare = { _, _ -> }, version = "0.1.0")
                }
            }
            settleUi()
            mainClock.autoAdvance = false
            val take = Take(this as SkikoComposeUiTest, name)
            try { take.act() } finally { take.end() }
            mainClock.autoAdvance = true
        }
        scope.cancel()
    }

    internal fun World.library() = runBlocking {
        val work = notes.createFolder("Work"); val home = notes.createFolder("Home"); val trips = notes.createFolder("Trips")
        val recipes = notes.createFolder("Recipes"); val clients = notes.createFolder("Clients", parent = work); val ideas = notes.createFolder("Ideas")
        notes.setFolderLook(work, "rose", "work"); notes.setFolderLook(home, "tangerine", "home"); notes.setFolderLook(trips, "berry", "travel")
        notes.setFolderLook(clients, "rose", "star"); notes.setFolderLook(recipes, "tangerine", "food"); notes.setFolderLook(ideas, "berry", "idea")
        suspend fun n(md: String, f: FolderId? = null, pin: Boolean = false, emoji: String? = null, color: String? = null): NoteId {
            val id = notes.importMarkdown(md); if (f != null) notes.moveNote(id, f); if (pin) notes.setPinned(id, true)
            if (emoji != null || color != null) notes.changeDetails(id) { it.copy(emoji = emoji, color = color) }
            return id
        }
        n("# Books to read\n\n- [ ] The Left Hand of Darkness\n- [ ] A Wizard of Earthsea\n- [x] The Dispossessed", ideas, emoji = "📚")
        n("# Launch plan\n\nBeta on Sunday. The `README` needs a pass.\n\n1. Review the UI\n2. Test on devices #work", work, emoji = "🚀")
        n("# Client call\n\nThey want it by June. #work", clients)
        n("# Bike\n\nNew brake pads, and the chain wants oil.", home)
        n("# Letter to Mona\n\nI have been meaning to write since the spring, and here it is nearly winter again.")
        n("# Lentil soup\n\n- [x] Red lentils\n- [x] Onion\n- [ ] Cumin\n- [ ] Lemon\n\nSimmer for 25 minutes #recipes", recipes, emoji = "🍲")
        n("# Notes apps I have tried\n\n1. Too simple\n2. Too heavy\n3. Not on my phone\n4. Not without a subscription", ideas)
        n("# Weekend\n\nThe market opens at nine. Bread, olives, then the long way home by the river.", home)
        n("# Lisbon\n\nTram 28 at dawn, then pastries in Belém. Pack light, the plan is to walk. #travel", trips, pin = true, emoji = "🌊", color = "rose")
        n("# Groceries\n\n- [ ] Milk\n- [x] Bread\n- [ ] Coffee **beans**\n- [ ] Apples #home", home, pin = true)
        val gaps = listOf(4L, 95, 170, 1_500, 1_700, 3_050, 4_600, 9_000, 13_000, 31_000)
        lived.listNotes().forEachIndexed { i, note -> lived.ages[note.id] = TimeUnit.MINUTES.toMillis(gaps.getOrElse(i) { gaps.last() }) }
    }

    internal fun Take.desc(text: String, substring: Boolean = false) = ui.onAllNodes(hasContentDescription(text, substring = substring)).onFirst()
    internal fun Take.textNode(text: String) = ui.onAllNodes(hasText(text)).onFirst()
    internal fun Take.tap(node: SemanticsNodeInteraction, hold: Int = 5) {
        node.performTouchInput { down(center) }; roll(hold); node.performTouchInput { up() }
    }
    internal fun Take.root() = ui.onAllNodes(isRoot()).onFirst()
    internal fun World.idOf(title: String) = lived.listNotes().first { it.title == title }.id
}

@OptIn(ExperimentalTestApi::class)
class FootageA : Footage() {
    @Test fun typing() {
        val w = world(); w.library()
        w.film("type", density = 2.8f) {
            roll(20); mark("tap"); shot("a")
            tap(desc(s.newNote)); roll(26); mark("typing")
            val fields = ui.onAllNodes(hasSetTextAction())
            type("Note to self", 4) { fields.onFirst() }
            roll(10); shot("b")
            ui.onAllNodes(hasSetTextAction()).onLast().performClick(); roll(3)
            type("Stop looking for a notes app.\n", 3)
            type("Write things down instead.", 3)
            mark("typed"); roll(90); shot("c")
        }
    }

    @Test fun lists() {
        val w = world(); w.library()
        val id = runBlocking { w.notes.importMarkdown("# Before the train\n\n- [x] Tickets\n- [ ] Charger\n- [ ] Water\n- [ ] A book, for once\n- [ ] Keys").also { i -> w.notes.changeDetails(i) { it.copy(color = "rose") } } }
        w.film("list", density = 2.6f, start = ShellStart(ShellRoute().open(id))) {
            roll(20); shot("a")
            for ((i, name) in listOf("Charger", "Water", "A book, for once", "Keys").withIndex()) {
                mark("tick$i")
                val box = textNode(name).fetchSemanticsNode().boundsInRoot
                val d = 2.6f
                root().performTouchInput { down(Offset(40f * d, box.center.y)) }; roll(4); root().performTouchInput { up() }; roll(14)
            }
            roll(60); shot("b")
        }
    }

    @Test fun table() {
        val w = world(); w.library()
        val id = runBlocking { w.notes.importMarkdown("# Trip costs\n\nSplit three ways.\n\n| What | Cost |\n|---|---|\n| Train | 84 |\n| Hotel | 210 |\n| Dinner |  |\n|  |  |\n") }
        w.film("table", density = 2.6f, start = ShellStart(ShellRoute().open(id))) {
            roll(20); shot("a")
            desc(s.tableCell("Cost", 4, "")).performClick(); roll(10); mark("cell")
            type("65", 6); roll(4)
            desc(s.tableCell("What", 5, "")).performClick(); roll(6); type("Pastries", 4); roll(4)
            desc(s.tableCell("Cost", 5, "")).performClick(); roll(6); type("a lot", 4)
            mark("end"); roll(60); shot("b")
        }
    }
}

@OptIn(ExperimentalTestApi::class)
class FootageB : Footage() {
    @Test fun drawing() {
        val w = world(); w.library()
        val id = runBlocking { w.notes.importMarkdown("# Logo idea\n\nLoose things, tied in the middle?") }
        w.film("draw", density = 2.6f, start = ShellStart(ShellRoute().open(id))) {
            roll(20); shot("0")
            ui.onAllNodes(SemanticsMatcher("any described") { it.config.getOrNull(SemanticsProperties.ContentDescription) != null }).fetchSemanticsNodes().forEach { println("DRAWDESC " + it.config[SemanticsProperties.ContentDescription]) }
            tap(desc(s.attach)); roll(12); tap(ui.onNode(hasText(s.insertDrawing))); roll(40); shot("a")
            val canvas = desc(s.drawingCanvas, true)
            val b = canvas.fetchSemanticsNode().boundsInRoot
            println("CANVAS $b")
            fun stroke(pts: List<Pair<Double, Double>>, frames: Int) {
                // pts in 0..1 of the canvas' width, from its middle
                val u = b.width.toDouble(); val cx = b.width / 2.0; val cy = b.height * 0.46
                val at = { p: Pair<Double, Double> -> Offset((cx + p.first * u).toFloat(), (cy + p.second * u).toFloat()) }
                canvas.performTouchInput { down(at(pts.first())) }
                val per = pts.size.toDouble() / frames
                var k = 1
                repeat(frames) { f ->
                    val upTo = ((f + 1) * per).toInt().coerceAtMost(pts.size)
                    while (k < upTo) { val o = at(pts[k]); canvas.performTouchInput { moveTo(o) }; k++ }
                    frame()
                }
                canvas.performTouchInput { up() }; roll(1)
            }
            fun curve(n: Int, f: (Double) -> Pair<Double, Double>) = List(n) { f(it / (n - 1.0)) }
            tap(desc(s.strokeBold), 3); tap(desc(s.colorRed), 3); roll(6); mark("ink")
            fun stalk(k: Double) = curve(24) { t ->
                val y = 0.40 - 0.78 * t
                val below = max(0.0, y - 0.09); val above = max(0.0, 0.09 - y)
                k * (0.030 + 0.30 * below + 0.22 * above + 0.34 * above * above) + 0.003 * sin(t * 9 + k) to y + 0.05 * k * k * above
            }
            for (k in listOf(0.0, -1.0, 1.0, -2.0, 2.0)) {
                val line = stalk(k); stroke(line, 7)
                // An ear of wheat at the end of each.
                val (tx, ty) = line.last()
                for (m in 0..2) for (side in listOf(-1, 1)) stroke(curve(6) { t -> (tx - k * 0.012 * m + side * 0.030 * sin(t * PI / 1.6)) to (ty + 0.045 * (m + 1) - 0.050 * t) }, 1)
            }
            tap(desc(s.colorYellow), 3); roll(4); mark("band")
            stroke(curve(46) { t -> val x = -0.115 + 0.23 * (0.5 - 0.5 * cos(t * PI * 7)); x to 0.065 + 0.055 * t + 0.006 * sin(t * 20) }, 22)
            mark("drawn"); roll(50); shot("b")
        }
    }

    private class LiveMic : VoiceRecorder {
        override val now = MutableStateFlow<RecordingNow?>(null)
        private val dice = java.util.Random(5)
        private val levels = ArrayList<Float>()
        fun at(ms: Long) {
            while (levels.size < ms / 60 + 70) {
                val t = levels.size * 0.06
                val phrase = (0.5 + 0.5 * sin(t * 2.1)) * (0.45 + 0.55 * abs(sin(t * 5.3)))
                levels += (0.04 + phrase * (0.35 + 0.6 * dice.nextDouble())).toFloat().coerceIn(0f, 1f)
            }
            now.value = RecordingNow(ms, false, levels.takeLast(70))
        }
        override suspend fun start(): RecordingStart { at(0); return RecordingStart.Started }
        override fun pause() {}
        override fun resume() {}
        override suspend fun finish(): Recorded? = null
        override fun discard() { now.value = null }
    }

    @Test fun voice() {
        val w = world(); w.library()
        val id = runBlocking { w.notes.importMarkdown("# Letter to Mona\n\nI have been meaning to write since the spring, and here it is nearly winter again. So I will just say it.") }
        val mic = LiveMic()
        w.film("voice", density = 2.6f, start = ShellStart(ShellRoute().open(id)), media = NoteMedia(recorder = mic)) {
            roll(10); shot("a")
            ui.onAllNodes(SemanticsMatcher("any described") { it.config.getOrNull(SemanticsProperties.ContentDescription) != null }).fetchSemanticsNodes().forEach { println("DESC " + it.config[SemanticsProperties.ContentDescription]) }
            tap(ui.onAllNodes(hasContentDescription(s.recordVoice)).onFirst(), 4); roll(12); mark("rec")
            roll(150) { mic.at((it * 1000L / 60)) }; shot("b")
        }
    }

    @Test fun sums() {
        val w = world(); w.library()
        val id = runBlocking { w.notes.importMarkdown("# This month\n\nrent = 1200\n\n") }
        w.film("sums", density = 2.8f, start = ShellStart(ShellRoute().open(id))) {
            roll(10); shot("a")
            ui.onAllNodes(hasSetTextAction()).onLast().performClick(); roll(4)
            type("\n", 3); type("food = 450\n", 3); type("rent + food =", 3); mark("chip")
            roll(26); shot("b")
            type("\n", 3); mark("sum"); roll(70); shot("c")
        }
    }
}

@OptIn(ExperimentalTestApi::class)
class FootageC : Footage() {
    @Test fun folders() {
        val w = world(); w.library()
        w.film("folders", density = 2.6f) {
            roll(16); mark("open")
            tap(desc(s.openMenu)); roll(34); shot("a")
            roll(80); shot("b")
        }
    }

    @Test fun search() {
        val w = world(); w.library()
        val titles = listOf("A long walk", "Call with Omar", "Sunday market", "Things to fix", "Dream, half remembered", "Letter to Dad", "Reading list", "Bridge at night", "Garden, week two", "Trip to the coast", "Soup for ten", "Old photographs", "Quote from the train", "Piano lesson", "Where I left the keys", "A better bicycle", "Rainy day list", "What the doctor said", "Kitchen shelf", "First swim of the year")
        val lines = listOf(
            "We followed the river until the light went.", "Omar says the boat is ready by June.", "Bread, olives, and the good cheese if they have it.", "The tap drips again. Ask Sara for the number.",
            "The river was high and the bridge was closed.", "Page 112: read it twice.", "Water the tomatoes in the morning, not at noon.", "Take the slow train, sit on the left for the river.", "Two onions, one lemon, patience.",
            "He kept every ticket in a biscuit tin.", "Practise the left hand on its own.", "Look under the coat. Always under the coat.", "New tyres first, then the lights.", "Stay in, make tea, call Mona.",
            "Less salt, more walking.", "Measure the wall before buying anything.", "Cold, clear, and worth it.", "Ask about the house by the river.", "It rained all day and nobody minded.", "Pick up the film on Thursday.",
        )
        runBlocking {
            val d = java.util.Random(4)
            repeat(1990) { i ->
                val id = w.notes.importMarkdown("# ${titles[d.nextInt(titles.size)]}\n\n" + lines.shuffled(d).take(2 + d.nextInt(3)).joinToString("\n\n"))
                w.lived.ages[id] = TimeUnit.MINUTES.toMillis(40_000L + i * 377L)
            }
        }
        w.film("search", density = 2.6f) {
            roll(16); shot("a"); mark("open")
            tap(ui.onNode(hasTestTag("dock:search"))); roll(26); mark("typing")
            type("river", 7) { ui.onNode(hasSetTextAction()) }
            mark("typed"); roll(70); shot("b")
        }
    }

    @Test fun wide() {
        val w = world(); w.library()
        w.film("wide", 1280, 720, 1.5f, start = ShellStart(ShellRoute().open(w.idOf("Lisbon")))) {
            roll(20); shot("a")
            for (t in listOf("Weekend", "Notes apps I have tried", "Groceries")) { mark(t); textNode(t).performClick(); roll(34) }
            roll(40); shot("b")
        }
    }
}

@OptIn(ExperimentalTestApi::class)
class FootageD : Footage() {
    /** A phone and a laptop, each with a store of its own, write in the same line at once; then both sync through a folder. */
    @Test fun merge() {
        val shared = Files.createTempDirectory("sheaf-remote").toFile()
        fun manager(w: World) = SyncManager(w.notes, w.settings, w.scope, DesktopSyncPlatform(w.dir.resolve("sync"), { shared.path }) { "" })
        val phone = world(); val laptop = world()
        phone.library()
        val id = runBlocking { phone.notes.importMarkdown("# Friday dinner\n\nEight o\u2019clock, our place.\n\nBring wine\n\nNo work talk.").also { phone.notes.setPinned(it, true) } }
        val a = manager(phone); val b = manager(laptop)
        fun sync(m: SyncManager) = runBlocking {
            m.syncNow(); delay(40)
            withTimeout(20_000) { while (m.state.value !is SyncState.Idle) { check(m.state.value !is SyncState.Failed) { m.state.value }; delay(5) } }
        }
        runBlocking { a.connectFolder(); delay(300) }; sync(a)
        runBlocking { b.connectFolder(); delay(300) }; sync(b); sync(a)
        check(laptop.lived.listNotes().size == phone.lived.listNotes().size)
        val gate = java.util.concurrent.CyclicBarrier(2)
        val typed = java.util.concurrent.CyclicBarrier(2)
        val failures = java.util.concurrent.CopyOnWriteArrayList<Throwable>()
        fun side(w: World, m: SyncManager, name: String, width: Int, height: Int, density: Float, at: Int, words: String, late: Int) = kotlin.concurrent.thread {
            try {
                w.film(name, width, height, density, start = ShellStart(ShellRoute().open(id)), sync = m) {
                    roll(20); shot("a")
                    val line = ui.onAllNodes(hasSetTextAction() and hasText("Bring wine")).onFirst()
                    line.performClick(); roll(2)
                    line.performTextInputSelection(androidx.compose.ui.text.TextRange(at)); roll(late)
                    mark("typing"); type(words, 5); mark("typed"); while (frames < 130) roll(1)
                    shot("b")
                    runBlocking { w.notes.flushAll().join() }
                    typed.await()
                    if (name == "merge_phone") { sync(m); gate.await(); gate.await(); sync(m) } else { gate.await(); sync(m); gate.await() }
                    mark("synced"); roll(110); shot("c")
                }
            } catch (e: Throwable) { failures += e; gate.reset(); typed.reset() }
        }
        val one = side(phone, a, "merge_phone", 390, 844, 2.6f, 10, " and cheese", 8)
        val two = side(laptop, b, "merge_laptop", 1120, 700, 1.8f, 6, "red ", 20)
        one.join(); two.join()
        failures.forEach { it.printStackTrace() }
        check(failures.isEmpty()) { failures.toString() }
    }
}
