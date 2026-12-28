// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import app.sheaf.core.data.NoteRepository
import app.sheaf.core.data.SettingsRepository
import app.sheaf.core.engine.NoteStore
import app.sheaf.core.engine.noteEngine
import app.sheaf.core.model.AppLanguage
import app.sheaf.core.model.AppSettings
import app.sheaf.core.model.BlockKind
import app.sheaf.core.model.DockItem
import app.sheaf.core.model.DockLayout
import app.sheaf.core.model.Experiment
import app.sheaf.core.model.GlassLook
import app.sheaf.core.model.LibraryLayout
import app.sheaf.core.model.NoteId
import app.sheaf.core.model.NoteSort
import app.sheaf.core.model.NoteSummary
import app.sheaf.core.model.NoteView
import app.sheaf.core.model.FolderId
import app.sheaf.feature.notes.DropKey
import app.sheaf.feature.notes.NoteDragPayload
import app.sheaf.core.model.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Color
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PathBuilder
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import java.io.File
import java.time.LocalDate
import java.nio.file.Files
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * The capture harness for design work. It renders the real app root (theme, language and layout from settings,
 * the adaptive shell, the library and the editor) over synthetic notes, at phone, small phone, tablet and desktop
 * sizes, in English and Arabic, light and dark, and writes PNGs and `manifest-*.tsv` to `build/hillclimb/`. Each PNG
 * is the whole scene, so dialogs and menus show. The editor's own captures (`:feature:editor:jvmTest`) are copied
 * in too, so the folder holds every screen; run that task alongside to refresh them.
 *
 * `./gradlew :app:shared:jvmTest --tests '*Screenshots*'` makes the full set; add `-Dsheaf.shots=<text>` to make
 * only the shots whose names contain it (for example `compact-home` or `-ar-`). Nothing here asserts a look; it
 * only has to render, and a shot that doesn't finish in time is skipped and reported rather than hanging.
 *
 * The shots are dealt out over [SHARDS] classes, each run in a process of its own, so a full set takes a third of
 * the time.
 */
@OptIn(ExperimentalTestApi::class)
abstract class Screenshots(private val shard: Int) {
    private val out = File("build/hillclimb").apply { mkdirs() }
    private val filter = System.getProperty("sheaf.shots").orEmpty().trim()

    private class Seeded(
        val store: NoteStore,
        val notes: NoteRepository,
        val groceries: NoteId,
        val trip: NoteId,
        val draft: NoteId,
        val plan: NoteId = NoteId("none"),
        val work: FolderId = FolderId("none"),
        val client: NoteId = NoteId("none"),
    )

    private class Size(val name: String, val width: Int, val height: Int, val density: Float)

    private class Shot(
        val state: String,
        val start: (Seeded) -> ShellStart = { ShellStart() },
        val settings: AppSettings.() -> AppSettings = { this },
        val empty: Boolean = false,
        /** Over a month full of notes with looks of their own, instead of the plain library. */
        val lived: Boolean = false,
        /** A finger held down as the shot is taken, sliding from the first place to the last (in dp, from the bottom left). */
        val finger: List<Pair<Int, Int>> = emptyList(),
    )

    private val compact = Size("compact", 390, 844, 3f)
    private val small = Size("small", 320, 700, 3f)
    private val medium = Size("medium", 840, 1100, 2f)
    private val desktop = Size("desktop", 1280, 800, 2f)

    private val home = Shot("home")
    private val homeWithNote = Shot("home-open", start = { ShellStart(ShellRoute().open(it.trip)) })
    private val drawer = Shot("drawer", start = { ShellStart(drawerOpen = true) })
    private val search = Shot("search", start = { ShellStart(query = if (arabicSeed(it)) "الفريق" else "plan") })
    private val gallery = Shot("gallery", settings = { copy(defaultView = LibraryLayout.Gallery) })
    private val select = Shot("select", start = { ShellStart(selection = setOf(it.groceries, it.trip)) })
    private val trash = Shot("trash", start = { ShellStart(ShellRoute(ViewKey.Trash)) })
    private val settingsShot = Shot("settings", start = { ShellStart(ShellRoute(detail = DetailKey.Settings)) })
    private val editor = Shot("editor", start = { ShellStart(ShellRoute().open(it.groceries)) })
    private val empty = Shot("empty", empty = true)
    private val fabMenu = Shot("fabmenu", start = { ShellStart(creating = true) })
    private val trashConfirm = Shot("trash-confirm", start = { ShellStart(ShellRoute(ViewKey.Trash), confirmingEmptyTrash = true) })
    private val noResults = Shot("search-none", start = { ShellStart(query = if (arabicSeed(it)) "زرافة" else "giraffe") })
    private val trashWithNote = Shot("trash", start = { ShellStart(ShellRoute(ViewKey.Trash).open(it.draft)) })
    private val homeEnd = Shot("home-end", start = { ShellStart(scrolledToEnd = true) })
    private val galleryEnd = Shot("gallery-end", start = { ShellStart(scrolledToEnd = true) }, settings = { copy(defaultView = LibraryLayout.Gallery) })
    private val templates = Shot("templates", start = { ShellStart(choosingTemplate = true) })
    private val pinnedFolded = Shot("pinned-folded", start = { ShellStart(pinnedCollapsed = true) })
    private val quickStart = Shot("quickstart")
    private val dragFolder = Shot("drag-folder", start = {
        ShellStart(
            drawerOpen = true,
            dragging = NoteDragPayload(listOf(it.plan, it.groceries), if (arabicSeed(it)) "خطة الإطلاق" else "Launch plan"),
            dragOver = DropKey.Folder(it.work),
            dragAt = 0.5f to 0.5f,
        )
    })
    private val dragDesktop = Shot("drag-folder", start = {
        ShellStart(
            ShellRoute().open(it.trip),
            dragging = NoteDragPayload(listOf(it.plan), if (arabicSeed(it)) "خطة الإطلاق" else "Launch plan"),
            dragOver = DropKey.Folder(it.work),
            dragAt = fromStart(it, 0.16f) to 0.6f,
        )
    })
    private val dragRail = Shot("drag-rail", start = {
        ShellStart(dragging = NoteDragPayload(listOf(it.plan), if (arabicSeed(it)) "خطة الإطلاق" else "Launch plan"), dragOver = DropKey.Pinned, dragAt = fromStart(it, 0.08f) to 0.42f)
    })
    private val manageFolders = Shot("manage-folders", start = { ShellStart(ShellRoute(detail = DetailKey.Folders)) })
    private val inFolder = Shot("folder", start = { ShellStart(ShellRoute(ViewKey.Folder(it.work.value))) })
    private val swipePin = Shot("swipe-pin", start = { ShellStart(swipe = it.client to 0.42f) })
    private val swipeTrash = Shot("swipe-trash", start = { ShellStart(swipe = it.client to -0.42f) })
    private val suggest = Shot("search-suggest", start = { ShellStart(query = if (arabicSeed(it)) "عم" else "wo") })
    private val recents = Shot("search-recent", start = { ShellStart(query = "") }, settings = {
        copy(recentSearches = listOf("launch", "lentil soup", "Lisbon"))
    })
    private val todos = Shot("todos", start = { ShellStart(ShellRoute(ViewKey.Todos)) })
    private val pictures = Shot("pictures", start = { ShellStart(ShellRoute(ViewKey.Pictures)) })
    private val trashSearch = Shot("trash-search", start = { ShellStart(ShellRoute(ViewKey.Trash), query = if (arabicSeed(it)) "مسودة" else "draft") })

    private val calendar = Shot("calendar", start = { ShellStart(ShellRoute(ViewKey.Calendar)) }, lived = true)
    private val calendarDay = Shot("calendar-day", start = { ShellStart(ShellRoute(ViewKey.Calendar), calendarDay = LocalDate.now().toEpochDay() - 2) }, lived = true)
    private val calendarMonths = Shot("calendar-months", start = { ShellStart(ShellRoute(ViewKey.Calendar), choosingMonth = true) }, lived = true)
    private val calendarWithNote = Shot("calendar-open", start = { ShellStart(ShellRoute(ViewKey.Calendar).open(it.trip), calendarDay = LocalDate.now().toEpochDay()) }, lived = true)
    private val calendarGallery = Shot("calendar-gallery", start = { ShellStart(ShellRoute(ViewKey.Calendar)) }, settings = { copy(defaultView = LibraryLayout.Gallery) }, lived = true)
    private val calendarEmpty = Shot("calendar-empty", start = { ShellStart(ShellRoute(ViewKey.Calendar)) }, empty = true)
    private val calendarDock = Shot("calendar-dock", start = { ShellStart(ShellRoute(ViewKey.Calendar)) }, settings = { copy(dock = DockLayout.Default.show(DockItem.Calendar, true)) }, lived = true)
    private val looks = Shot("looks", lived = true)
    private val looksGallery = Shot("looks-gallery", settings = { copy(defaultView = LibraryLayout.Gallery) }, lived = true)
    private val looksFolder = Shot("looks-folder", start = { ShellStart(ShellRoute(ViewKey.Folder(it.work.value))) }, lived = true)
    private val sliding = Shot("sliding", lived = true, finger = listOf(100 to 44, 130 to 44, 170 to 44, 196 to 44))
    private val looksSearch = Shot("looks-search", start = { ShellStart(query = if (arabicSeed(it)) "يوم" else "day") }, lived = true)
    private val looksDrawer = Shot("looks-drawer", start = { ShellStart(drawerOpen = true) }, lived = true)

    private val arabicStores = HashSet<NoteStore>()

    private fun arabicSeed(seeded: Seeded) = seeded.store in arabicStores

    /** [share] of the width from the start edge, as the distance from the left that a pointer reports. */
    private fun fromStart(seeded: Seeded, share: Float) = if (arabicSeed(seeded)) 1f - share else share

    private val manifest = StringBuilder("file\tsize\tdensity\ttheme\tlocale\tfontScale\tstate\n")
    private val skipped = ArrayList<String>()

    @Test
    fun captureMainScreens() {
        val runs = buildList {
            for (lang in listOf("en", "ar")) {
                for (dark in listOf(false, true)) {
                    listOf(home, drawer, search, gallery, select, trash, settingsShot, editor, empty, fabMenu, todos).forEach { add(Run(compact, it, lang, dark, 1f)) }
                }
                listOf(noResults, trashConfirm, homeEnd, trashSearch, templates, pinnedFolded).forEach { add(Run(compact, it, lang, false, 1f)) }
                listOf(dragFolder, manageFolders, swipePin, swipeTrash, suggest, recents, pictures, inFolder).forEach { add(Run(compact, it, lang, false, 1f)) }
                listOf(dragFolder, manageFolders).forEach { add(Run(compact, it, lang, true, 1f)) }
                add(Run(desktop, dragDesktop, lang, false, 1f))
                add(Run(desktop, manageFolders, lang, false, 1f))
                add(Run(medium, dragRail, lang, false, 1f))
                add(Run(medium, inFolder, lang, false, 1f))
                add(Run(small, manageFolders, lang, false, 1.3f))
                add(Run(compact, templates, lang, true, 1f))
                add(Run(small, templates, lang, false, 1.3f))
                listOf(quickStart).forEach { add(Run(desktop, it, lang, false, 1f)) }
                add(Run(desktop, quickStart, lang, true, 1f))
                add(Run(medium, empty, lang, false, 1f))
                listOf(home, editor, settingsShot, drawer, gallery, select, trash, fabMenu, galleryEnd).forEach { add(Run(small, it, lang, false, 1f)) }
                listOf(home, settingsShot, select, drawer, gallery).forEach { add(Run(small, it, lang, false, 1.3f)) }
                listOf(home, editor, gallery).forEach { add(Run(compact, it, lang, false, 1.3f)) }
                listOf(home, homeWithNote, drawer, search, gallery, settingsShot, trashWithNote, select).forEach { add(Run(medium, it, lang, false, 1f)) }
                listOf(homeWithNote, gallery).forEach { add(Run(medium, it, lang, true, 1f)) }
                listOf(homeWithNote, search, noResults, gallery, settingsShot, select, trash, trashConfirm, empty, todos).forEach { add(Run(desktop, it, lang, false, 1f)) }
                listOf(homeWithNote, gallery, settingsShot, empty).forEach { add(Run(desktop, it, lang, true, 1f)) }
            }
            for (lang in listOf("en", "ar")) {
                for (dark in listOf(false, true)) {
                    listOf(calendar, looks, looksFolder).forEach { add(Run(compact, it, lang, dark, 1f)) }
                    add(Run(desktop, calendarWithNote, lang, dark, 1f))
                }
                listOf(calendarDay, calendarMonths, calendarGallery, calendarEmpty, calendarDock, looksGallery, looksSearch, looksDrawer).forEach { add(Run(compact, it, lang, false, 1f)) }
                listOf(calendar, calendarDock).forEach { add(Run(small, it, lang, false, 1.3f)) }
                listOf(calendarDay, looksFolder).forEach { add(Run(medium, it, lang, false, 1f)) }
            }
            // The liquid glass experiment, over what has the most colour and the most words under it. Glass is slow to draw
            // here, so each screen is taken in one language and theme, and only what glass changes most in every one.
            for (lang in listOf("en", "ar")) {
                val dark = lang == "ar"
                listOf(home, homeEnd, gallery, looks, looksGallery, looksFolder, select, fabMenu, drawer, editor, search, todos, sliding).forEach { add(Run(compact, it, lang, dark, 1f, GlassLook.Clear)) }
                listOf(looks, fabMenu, drawer, editor).forEach { add(Run(compact, it, lang, !dark, 1f, GlassLook.Clear)) }
                listOf(looks, editor, fabMenu).forEach { add(Run(compact, it, lang, dark, 1f, GlassLook.Frosted)) }
                listOf(medium, desktop).forEach { add(Run(it, homeWithNote, lang, dark, 1f, GlassLook.Clear)) }
                listOf(home, fabMenu).forEach { add(Run(small, it, lang, false, 1.3f, GlassLook.Clear)) }
            }
        }.filter { filter.isEmpty() || filter in it.fileName }.filterIndexed { i, _ -> i % SHARDS == shard }

        val seeded = HashMap<String, Seeded>()
        val blank = HashMap<String, Seeded>()
        val lived = HashMap<String, Seeded>()
        var pool = newExecutor()
        try {
            for (run in runs) {
                val data = if (run.shot.empty) {
                    blank.getOrPut(run.lang) { emptySeed() }
                } else if (run.shot.lived) {
                    lived.getOrPut(run.lang) { livedSeed(arabic = run.lang == "ar") }
                } else {
                    seeded.getOrPut(run.lang) { seed(arabic = run.lang == "ar") }
                }
                pool = shoot(run, data, pool)
            }
        } finally {
            pool.shutdownNow()
        }
        if (shard == 0 && (filter.isEmpty() || "editor" in filter)) copyEditorShots()
        File(out, "manifest-$shard.tsv").writeText(manifest.toString())
        if (skipped.isNotEmpty()) println("Screenshots skipped (timed out): ${skipped.joinToString()}")
        assertTrue(filter.isNotEmpty() || runs.size > skipped.size, "no screenshot finished")
    }

    /**
     * The editor's own captures (format panel, find bar, note info and the rest), made by `:feature:editor:jvmTest`,
     * copied here so one folder holds every screen. Run that task first, or alongside, to refresh them.
     */
    private fun copyEditorShots() {
        val editorShots = File("../../feature/editor/build/hillclimb")
        val pictures = editorShots.listFiles { file -> file.extension == "png" }.orEmpty().sortedBy { it.name }
        for (picture in pictures) {
            val name = if (picture.name.startsWith("editor-")) picture.name else "editor-${picture.name}"
            picture.copyTo(File(out, name), overwrite = true)
            manifest.append("$name\teditor\t-\t-\t-\t-\teditor (from :feature:editor:jvmTest)\n")
        }
        if (pictures.isEmpty()) println("No editor captures found; run :feature:editor:jvmTest to add them.")
    }

    private inner class Run(val size: Size, val shot: Shot, val lang: String, val dark: Boolean, val fontScale: Float, val glass: GlassLook? = null) {
        val fileName: String
            get() = buildString {
                append(size.name).append('-').append(shot.state).append('-').append(lang).append('-').append(if (dark) "dark" else "light")
                if (fontScale != 1f) append("-font").append((fontScale * 100).toInt())
                if (glass != null) append(if (glass == GlassLook.Clear) "-glass" else "-frosted")
            }
    }

    private fun newExecutor(): ExecutorService =
        Executors.newSingleThreadExecutor { Thread(it, "shots-shard-$shard").apply { isDaemon = true } }

    private fun shoot(run: Run, data: Seeded, pool: ExecutorService): ExecutorService {
        val settingsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val settings = SettingsRepository(data.store, settingsScope, Dispatchers.IO)
        runBlocking {
            settings.update {
                run.shot.settings(
                    AppSettings(
                        theme = if (run.dark) ThemeMode.Dark else ThemeMode.Light,
                        language = if (run.lang == "ar") AppLanguage.Arabic else AppLanguage.English,
                    ),
                ).let { if (run.glass == null) it else it.copy(experiments = it.experiments + Experiment.LiquidGlass, glass = run.glass) }
            }
        }
        val start = run.shot.start(data)
        val task = pool.submit {
            // The scene itself gets the density, so shadows and elevation are drawn at the same scale as the content.
            SkikoComposeUiTest(
                width = (run.size.width * run.size.density).toInt(),
                height = (run.size.height * run.size.density).toInt(),
                density = Density(run.size.density, run.fontScale),
            ).runTest {
                mainClock.autoAdvance = false
                var drawn by mutableStateOf(false)
                setContent {
                    Box(Modifier.fillMaxSize().drawWithContent { if (drawn) drawContent() }) {
                        SheafRoot(notes = data.notes, settings = settings, onShare = { _, _ -> }, saveExport = { true }, version = "0.1.0", start = start)
                    }
                }
                // Repository flows and pictures load on IO threads; let them land, then advance the virtual clock
                // without rasterizing intermediate frames, drawing only the final settled frame before capture.
                var still = 0
                for (step in 1..14) {
                    awaitQuietBackground(checks = 2, everyMillis = 5, atMostMillis = 1000)
                    mainClock.advanceTimeBy(250)
                    still = if (hasPendingWork()) 0 else still + 1
                    if (step >= 4 && still >= 2) break
                }
                awaitQuietBackground(checks = 2, everyMillis = 5, atMostMillis = 1000)
                if (run.shot.finger.isNotEmpty()) {
                    onRoot().performTouchInput {
                        fun place(at: Pair<Int, Int>) = Offset(at.first * run.size.density, height - at.second * run.size.density)
                        down(place(run.shot.finger.first()))
                        run.shot.finger.drop(1).forEach { moveTo(place(it), delayMillis = 40) }
                    }
                    mainClock.advanceTimeBy(240)
                }
                drawn = true
                mainClock.advanceTimeBy(FRAME)
                // The whole scene, so dialogs, sheets and menus in their own windows show over the app.
                val bitmap = captureToImage().asSkiaBitmap()
                val png = Image.makeFromBitmap(bitmap).encodeToData(EncodedImageFormat.PNG)!!.bytes
                File(out, "${run.fileName}.png").writeBytes(png)
            }
        }
        return try {
            task.get(90, TimeUnit.SECONDS)
            manifest.append("${run.fileName}.png\t${run.size.width}x${run.size.height}dp\t${run.size.density}x\t")
                .append(if (run.dark) "dark" else "light").append('\t').append(run.lang).append('\t')
                .append(run.fontScale).append('\t').append(run.shot.state).append('\n')
            pool
        } catch (e: TimeoutException) {
            task.cancel(true)
            pool.shutdownNow()
            skipped += run.fileName
            newExecutor()
        } finally {
            settingsScope.cancel()
        }
    }

    internal companion object {
        /** One frame of the test clock, in milliseconds. */
        private const val FRAME = 16L

        val SAMPLE_PICTURE: ByteArray by lazy {
            val w = 640f
            val h = 480f
            val surface = Surface.makeRasterN32Premul(w.toInt(), h.toInt())
            val canvas = surface.canvas
            // The sky: a dawn gradient, in bands.
            val bands = 60
            for (band in 0 until bands) {
                val t = band / (bands - 1f)
                fun mix(a: Int, b: Int) = (a + (b - a) * t).toInt()
                val paint = Paint().apply { color = Color.makeRGB(mix(255, 120), mix(196, 170), mix(140, 210)) }
                canvas.drawRect(Rect.makeXYWH(0f, h * 0.7f * band / bands, w, h * 0.7f / bands + 1f), paint)
            }
            canvas.drawRect(Rect.makeXYWH(0f, h * 0.69f, w, h * 0.31f), Paint().apply { color = Color.makeRGB(120, 170, 210) })
            canvas.drawCircle(w * 0.72f, h * 0.32f, 46f, Paint().apply { color = Color.makeRGB(255, 238, 200) })
            fun hills(points: List<Pair<Float, Float>>, color: Int) {
                val path = PathBuilder().apply {
                    moveTo(0f, points.first().second * h)
                    points.forEach { (x, y) -> lineTo(x * w, y * h) }
                    lineTo(w, h)
                    lineTo(0f, h)
                    closePath()
                }.detach()
                canvas.drawPath(path, Paint().apply { this.color = color })
            }
            hills(listOf(0f to 0.62f, 0.25f to 0.42f, 0.5f to 0.58f, 0.78f to 0.38f, 1f to 0.55f), Color.makeRGB(78, 110, 120))
            hills(listOf(0f to 0.8f, 0.35f to 0.66f, 0.7f to 0.78f, 1f to 0.7f), Color.makeRGB(43, 74, 66))
            surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
        }
    }

    private fun repository(): Pair<NoteStore, NoteRepository> {
        val store = Lived(noteEngine().openStore(Files.createTempDirectory("sheaf-shots").toString()))
        return store to NoteRepository(store, scope = CoroutineScope(SupervisorJob() + Dispatchers.IO), io = Dispatchers.IO)
    }

    /**
     * The store with its notes' dates spread out by [ages], as a library somebody has used for a while: notes made
     * all in one minute would show one date heading and the same time on every row.
     */
    private class Lived(private val store: NoteStore) : NoteStore by store {
        val ages = ConcurrentHashMap<NoteId, Long>()

        private fun aged(note: NoteSummary) =
            ages[note.id]?.let { note.copy(createdAt = note.createdAt - it, updatedAt = note.updatedAt - it) } ?: note

        override fun note(id: NoteId) = store.note(id)?.let(::aged)
        override fun listNotes(trashed: Boolean) = store.listNotes(trashed).map(::aged)
        override fun listView(view: NoteView, sort: NoteSort) = store.listView(view, sort).map(::aged)
        override fun search(query: String, limit: Int) =
            store.search(query, limit).map { hit -> ages[hit.id]?.let { hit.copy(updatedAt = hit.updatedAt - it) } ?: hit }
    }

    private fun emptySeed(): Seeded {
        val (store, notes) = repository()
        return Seeded(store, notes, NoteId("none"), NoteId("none"), NoteId("none"))
    }

    private fun seed(arabic: Boolean): Seeded = runBlocking {
        val (store, notes) = repository()
        if (arabic) arabicStores += store
        fun t(en: String, ar: String) = if (arabic) ar else en
        val work = notes.createFolder(t("Work", "العمل"))
        val home = notes.createFolder(t("Home", "المنزل"))
        val trips = notes.createFolder(t("Trips", "الرحلات"))
        val clients = notes.createFolder(t("Clients", "العملاء"), parent = work)
        notes.setFolderLook(work, "indigo", "work")
        notes.setFolderLook(home, "green", "home")
        notes.setFolderLook(trips, "tangerine", "travel")
        notes.setFolderLook(clients, "berry", "star")

        notes.importMarkdown(t("# Books\n\n- The Alchemist\n- One Hundred Years of Solitude\n- Season of Migration to the North", "# كتب\n\n- الخيميائي\n- مئة عام من العزلة\n- موسم الهجرة إلى الشمال"))
        val sync = notes.importMarkdown(
            t(
                "# Team sync\n\n> Decision: the plan is to move fully to Compose.\n\nAttendees: Ahmed, Sara #work",
                "# اجتماع الفريق\n\n> القرار: ننتقل إلى Compose بالكامل.\n\nالحضور: أحمد، سارة #عمل",
            ),
        )
        notes.moveNote(sync, work)
        notes.importMarkdown(t("# Ideas\n\nA notes app that works offline and syncs between devices.", "# أفكار\n\nتطبيق ملاحظات يعمل دون اتصال ويزامن بين الأجهزة، ويخطط له الفريق بهدوء."))
        val soup = notes.importMarkdown(
            t(
                "# Lentil soup\n\n- [x] Red lentils\n- [x] Onion\n- [ ] Cumin\n- [ ] Lemon\n- [ ] Stock\n\nSimmer for 25 minutes #recipes",
                "# شوربة العدس\n\n- [x] عدس أحمر\n- [x] بصل\n- [ ] كمون\n- [ ] ليمون\n- [ ] مرق\n\nتُطهى 25 دقيقة #وصفات",
            ),
        )
        notes.moveNote(soup, home)
        val plan = notes.importMarkdown(
            t(
                "# Launch plan\n\nWe ship the beta on Sunday. The `README` needs a pass and the screenshots need a refresh.\n\n" +
                    "## Tasks\n\n1. Review the UI\n2. Test on devices\n3. Write release notes #work",
                "# خطة الإطلاق\n\nنطلق النسخة التجريبية يوم الأحد، ويراجع الفريق `README` ولقطات الشاشة.\n\n" +
                    "## المهام\n\n1. مراجعة الواجهة\n2. اختبار الأجهزة\n3. كتابة ملاحظات الإصدار #عمل",
            ),
        )
        notes.moveNote(plan, work)
        val trip = notes.importMarkdown(
            t(
                "# Lisbon weekend\n\nTram 28 at dawn, then pastries in Belém. Pack light, the plan is to walk everywhere. #travel",
                "# عطلة في لشبونة\n\nالترام 28 عند الفجر، ثم الحلويات في بيليم. حقيبة خفيفة، فالمشي هو الخطة. #سفر",
            ),
        )
        notes.moveNote(trip, trips)
        val picture = notes.putAttachment(samplePicture(), "image/png")
        notes.open(trip).run {
            edit { insertBlock(null, blocks().size, BlockKind.Image(picture)) }
            close()
        }
        notes.setPinned(trip, true)
        val groceries = notes.importMarkdown(
            t(
                "# Groceries\n\n- [ ] Milk\n- [x] Bread\n- [ ] Coffee **beans**\n- [ ] Apples\n\nFor the week #home",
                "# قائمة التسوق\n\n- [ ] حليب\n- [x] خبز\n- [ ] قهوة **Arabica**\n- [ ] تفاح\n\nللأسبوع #منزل",
            ),
        )
        notes.setPinned(groceries, true)
        notes.moveNote(groceries, home)
        val draft = notes.importMarkdown(t("# Old draft\n\nNotes from a call that never happened.", "# مسودة قديمة\n\nملاحظات من مكالمة لم تحدث."))
        notes.trash(draft)
        val receipt = notes.importMarkdown(t("# Receipt\n\nCafé, 4.50", "# إيصال\n\nمقهى، 4.50"))
        notes.trash(receipt)
        notes.importMarkdown(t("# Gift ideas\n\n- [ ] A fountain pen\n- [ ] Hiking socks #home", "# أفكار للهدايا\n\n- [ ] قلم حبر\n- [ ] جوارب للمشي #منزل"))
        notes.importMarkdown(t("# Workout\n\nMonday: run. Wednesday: swim. Friday: rest.", "# التمارين\n\nالاثنين: جري. الأربعاء: سباحة. الجمعة: راحة."))
        val clientNote = notes.importMarkdown(t("# Client call\n\nThey want the beta by June. #work", "# مكالمة العميل\n\nيريدون النسخة التجريبية في يونيو. #عمل"))
        notes.moveNote(clientNote, clients)
        // Newest first, each a little older than the one above it.
        val gaps = listOf(4L, 95, 170, 1_500, 1_700, 3_050, 4_600, 9_000, 13_000, 31_000)
        store.listNotes().forEachIndexed { i, note -> (store as Lived).ages[note.id] = TimeUnit.MINUTES.toMillis(gaps.getOrElse(i) { gaps.last() * (i - 8) }) }
        Seeded(store, notes, groceries, trip, draft, plan, work, clientNote)
    }

    /** [seed] with a month of notes behind it: colours, emoji, days of their own, a locked one. */
    private fun livedSeed(arabic: Boolean): Seeded = runBlocking {
        val base = seed(arabic)
        val ages = (base.store as Lived).ages
        fun t(en: String, ar: String) = if (arabic) ar else en
        val now = System.currentTimeMillis()
        val day = TimeUnit.DAYS.toMillis(1)
        val moods = listOf(null to null, "sky" to "🌊", null to "☕", "rose" to null, null to null, "amber" to "🍲", "green" to "🌿", null to null)
        for (i in 0 until 26) {
            val (color, emoji) = moods[i % moods.size]
            val id = base.notes.importMarkdown(t("# Day ${i + 1}\n\nA line about how the day went, and what is next.", "# يوم ${i + 1}\n\nسطر عن اليوم وما جرى فيه، وما يأتي بعده."))
            base.notes.changeDetails(id) { it.copy(color = color, emoji = emoji) }
            // Some days busy, some bare, and a few before this month.
            ages[id] = day * (i * i % 23) + TimeUnit.MINUTES.toMillis(37L * i)
        }
        base.notes.changeDetails(base.trip) { it.copy(color = "teal", emoji = "🇵🇹", date = now + 6 * day) }
        base.notes.changeDetails(base.plan) { it.copy(emoji = "🚀", date = now + 2 * day) }
        base.notes.changeDetails(base.client) { it.copy(locked = true, color = "violet") }
        base
    }

    /** A small landscape drawn once per JVM, so thumbnails and image blocks have a real picture to show. */
    private fun samplePicture(): ByteArray = SAMPLE_PICTURE
}

private const val SHARDS = 6

class ScreenshotsA : Screenshots(0)

class ScreenshotsB : Screenshots(1)

class ScreenshotsC : Screenshots(2)

class ScreenshotsD : Screenshots(3)

class ScreenshotsE : Screenshots(4)

class ScreenshotsF : Screenshots(5)
