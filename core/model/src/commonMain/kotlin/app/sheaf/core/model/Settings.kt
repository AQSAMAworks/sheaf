// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.model

/**
 * This device's preferences. They stay on the device and don't sync. Every field has a default, so a setting
 * that was never stored (or can't be read) is simply the default.
 */
data class AppSettings(
    val theme: ThemeMode = ThemeMode.System,
    val language: AppLanguage = AppLanguage.System,
    /** The order of note lists. */
    val sort: NoteSort = NoteSort.Edited,
    /** Group note lists under Today, Yesterday, Previous 7 days and so on. */
    val groupByDate: Boolean = true,
    /** Show each note's first line under its title in lists. */
    val showPreviews: Boolean = true,
    /** Move ticked to-dos to the bottom of their list. */
    val checkedToBottom: Boolean = true,
    /** Show a note's next to-dos in the list, to tick there. */
    val todosInLists: Boolean = true,
    /** Show under a ticked to-do when it was done. */
    val doneDates: Boolean = true,
    /** Offer the result of a sum such as `12*3=` as it is typed in a note. */
    val workOutSums: Boolean = true,
    /** What the first line of a new note is. */
    val newNoteStartsWith: NewNoteStyle = NewNoteStyle.Title,
    val textSize: TextSize = TextSize.Default,
    /** The background drawn behind a note's text. */
    val paper: PaperStyle = PaperStyle.Plain,
    /** Days a note stays in the trash before it is deleted for good; 0 keeps it until the trash is emptied. */
    val trashDays: Int = 30,
    /** Ask before deleting a note for good. */
    val confirmDelete: Boolean = true,
    /** How the library shows notes. */
    val defaultView: LibraryLayout = LibraryLayout.List,
    /** Take the colours from the wallpaper where the system offers them (Android 12 and later). */
    val dynamicColor: Boolean = true,
    /** The seed of the colour scheme when dynamic colour is off or not offered. */
    val accent: AccentSeed = AccentSeed.Verdigris,
    /** A true black background in the dark theme. */
    val pureBlack: Boolean = false,
    /** Which glass, while [Experiment.LiquidGlass] is on. */
    val glass: GlassLook = GlassLook.Clear,
    /** Words searched for lately, newest first, at most [MAX_RECENT_SEARCHES]; kept on this device only. */
    val recentSearches: List<String> = emptyList(),
    /** Folders whose inner folders are folded away in the drawer. */
    val foldedFolders: Set<FolderId> = emptySet(),
    /** What the drawer shows, and in which order. */
    val sidebar: SidebarLayout = SidebarLayout.Default,
    /** What the bar at the bottom of a phone holds, and in which order. */
    val dock: DockLayout = DockLayout.Default,
    /** What the bar over the keyboard holds while a note is written, and in which order. */
    val editorBar: EditorBarLayout = EditorBarLayout.Default,
    /** Where a line's grip is on a phone. */
    val gripSide: GripSide = GripSide.LineEnd,
    /** Small vibrations as the finger moves over choices, holds and swipes. */
    val haptics: Boolean = true,
    /** Ask the display for as many frames a second as it can show. */
    val fullRate: Boolean = true,
    /** How quickly everything moves. */
    val motionPace: MotionPace = MotionPace.Usual,
    /** Draw plain surfaces for glass and play no opening, as Sheaf does by itself while the device saves its battery. */
    val lighterEffects: Boolean = false,
    /** A small gauge floats over the app and counts its frames. */
    val frameMeter: Boolean = false,
    /** The first day of a week in the calendar and the drawer. */
    val weekStart: WeekStart = WeekStart.System,
    val timeFormat: TimeFormat = TimeFormat.System,
    /** The typeface of notes that don't choose their own. */
    val font: NoteFont = NoteFont.Default,
    /** The fonts of [NoteFont.Default], for Arabic and for Latin letters; null for the system's. */
    val arabicFont: ArabicFont? = null,
    val latinFont: LatinFont? = null,
    /** The app itself is written in them too, not only the notes. */
    val fontEverywhere: Boolean = false,
    /** Show the day, folder and tags of a note under its title. */
    val showNoteDate: Boolean = true,
    /** The bars over an open note go out of the way while it is read on. */
    val hideBars: Boolean = true,
    /** Where a saved PDF or picture goes. */
    val saveTo: SaveTo = SaveTo.Downloads,
    /** The folder for [SaveTo.Folder]: a path, or a document tree's address on Android. */
    val saveFolder: String? = null,
    /** How a saved or shared file is named. */
    val fileNaming: FileNaming = FileNaming.Numbered,
    /** Ask for the name of each file before it is saved. */
    val askFileName: Boolean = false,
    /** Ask for the device's unlock when the app opens. */
    val appLock: Boolean = false,
    /** Changes on trial, chosen in Settings; see `docs/design/craft.md`. */
    val experiments: Set<Experiment> = setOf(Experiment.NoteMap),
    val sync: SyncSettings = SyncSettings(),
    /** The app's icon on the home screen, or on the desktop window. */
    val appIcon: AppIcon = AppIcon.Sheaf,
    /** Play the chosen icon's signature animation when the app opens. */
    val launchAnimation: Boolean = true,
    /** Whose map it is, and what they see of it, was read here before the first one. */
    val knowsMap: Boolean = false,
    /** When everything was last backed up into a file, in milliseconds since the Unix epoch. */
    val lastBackup: Long? = null,
    val backups: BackupPlan = BackupPlan(),
    val sharing: Sharing = Sharing(),
    val updates: UpdatePlan = UpdatePlan(),
    /** Shaking the phone starts a message to the makers; null for as this build does ([AppBuild.trial]). */
    val shake: Boolean? = null,
    /** The Developer page was asked for, by tapping the version. */
    val developer: Boolean = false,
    /** The first screen was read, or passed over. */
    val welcomed: Boolean = false,
    /** Hints that were shown, by name; each is shown once. */
    val hints: Set<String> = emptySet(),
    /** When the last hint was shown, so that they come at most once a day. */
    val lastHint: Long? = null,
    /** When Sheaf was first opened here. */
    val since: Long? = null,
    /** Asked once whether they would like to support Sheaf. Never again. */
    val supportAsked: Boolean = false,
    /** The version whose news was last shown, by its code. */
    val newsSeen: Long = 0,
) {
    /** With [experiment] on or off. The map is reached from the dock, so its place there comes and goes with it. */
    fun trying(experiment: Experiment, on: Boolean): AppSettings = copy(
        experiments = if (on) experiments + experiment else experiments - experiment,
        dock = if (experiment == Experiment.NoteMap) dock.show(DockItem.Map, on) else dock,
    )

    /** These settings with [query] remembered as the newest search: trimmed, once, the oldest dropped past the limit. */
    fun withRecentSearch(query: String): AppSettings {
        val q = query.trim().take(MAX_RECENT_SEARCH_CHARS)
        if (q.isEmpty()) return this
        val rest = recentSearches.filterNot { it.equals(q, ignoreCase = true) }
        return copy(recentSearches = (listOf(q) + rest).take(MAX_RECENT_SEARCHES))
    }

    companion object {
        const val MAX_RECENT_SEARCHES = 8
        const val MAX_RECENT_SEARCH_CHARS = 100
    }
}

/** How quickly everything moves, as a share of the app's usual pace. Nothing plays at all at 0. */
enum class MotionPace(val times: Float) { Slow(0.4f), Usual(1f), Quick(1.5f), Still(0f) }

enum class WeekStart { System, Saturday, Sunday, Monday }

enum class TimeFormat { System, Hours12, Hours24 }

/** What the name of a saved file is made of. */
enum class FileNaming {
    /** The note's title, the day, and a number that goes up: `Trip 2026-05-01 02`. */
    Numbered,

    /** The note's title, the day and the time: `Trip 2026-05-01 14.32`. */
    Timed,

    /** One number for every file: `Sheaf 0017`. */
    Counted,

    /** The note's title alone: `Trip`. */
    Title,
}

/** Where a saved file goes. */
enum class SaveTo {
    /** `Downloads/Sheaf`, without asking. */
    Downloads,

    /** [AppSettings.saveFolder], without asking. */
    Folder,

    /** The system's own dialog, every time. */
    Ask,
}

/** How often a backup is made by the clock. */
enum class BackupRhythm { Off, Daily, Weekly, Monthly }

/**
 * Backups made without being asked for: by the clock, once enough notes have changed, or whichever comes first. With
 * neither there are none.
 */
data class BackupPlan(
    val every: BackupRhythm = BackupRhythm.Off,
    /** The time of day, in minutes after midnight. */
    val at: Int = 3 * 60,
    /** Also once this many notes have changed since the last backup; 0 leaves it to the clock. */
    val afterChanges: Int = 0,
    /** How many of these backups stay; the oldest make room. 0 keeps them all. */
    val keep: Int = 5,
    /** Where they go: a path, or a document tree's address on Android. Null is the device's own place for them. */
    val folder: String? = null,
    /** The last one couldn't be written, and none has been since. */
    val failed: Boolean = false,
) {
    val on: Boolean get() = every != BackupRhythm.Off || afterChanges > 0
}

/** A change being tried beside the present design. Each is one whole idea, off until someone turns it on; [NoteMap] is on until someone turns it off. */
enum class Experiment {
    /** A note without a colour takes one from its first picture. */
    ColorFromPicture,

    /** Slide down a checklist's boxes to tick several. */
    PaintTicks,

    /** What floats over a page (the dock, the round buttons, toolbars, menus) is glass, over notes that stay paper. */
    LiquidGlass,

    /** Every note as a sheet of paper on the island of its folder, with the links between them. */
    NoteMap,
}

/** Where notes sync to. */
enum class SyncProvider {
    None,

    /** Any WebDAV server: Nextcloud, ownCloud, a NAS. */
    WebDav,
    GoogleDrive,

    /** A folder another program keeps in step, such as Syncthing or a drive's own client. */
    Folder,
}

/** How this device syncs. Passwords and tokens are never here; the platform's own store keeps them. */
data class SyncSettings(
    val provider: SyncProvider = SyncProvider.None,
    /** Sync by itself as notes change and as the app opens. */
    val automatic: Boolean = true,
    /** By itself only on a connection that isn't metered. */
    val unmeteredOnly: Boolean = false,
    val webDavUrl: String = "",
    val webDavUser: String = "",
    val folder: String? = null,
    /** The account Google Drive is linked to, to show whose it is. */
    val driveAccount: String? = null,
    /** Whether what goes there is encrypted, with a key only this person's devices have. */
    val encrypted: Boolean = false,
    /** When a sync last finished, or null before the first. */
    val lastSync: Long? = null,
)

enum class ThemeMode { System, Light, Dark }

/** The glass that floats over a page while [Experiment.LiquidGlass] is on. */
enum class GlassLook {
    /** Bends what lies under it and shows it. */
    Clear,

    /** Keeps the colours under it and not the shapes. */
    Frosted,
}

enum class AppLanguage { System, English, Arabic }

/** The first line of a new note. */
enum class NewNoteStyle { Title, Heading, Body }

enum class TextSize(
    /** How much bigger or smaller than the default note text. */
    val scale: Float,
) {
    Small(0.875f),
    Default(1f),
    Large(1.15f),
    ExtraLarge(1.3f),
}

/** The background behind a note's text. */
enum class PaperStyle { Plain, Lines, Grid }

enum class LibraryLayout { List, Gallery }

/** Where an [AppIcon] comes from, for grouping in the picker. */
enum class AppIconCollection { Classic, Signature, Studio }

/** The choreographed opening animation an [AppIcon] plays on launch and when previewed. */
enum class AppIconAnimation {
    FanBloom,
    InkRipple,
    WaxStamp,
    OrigamiUnfold,
    LanternGlow,
    PrismSweep,
    CompassSpin,
    MascotBounce,
    TypePunch,
    CardFan,
}

/**
 * The icons the app can wear, [Sheaf] unless the person picks another. Stored by name, and Android's launcher entries
 * are named after them, so a name never changes once it has shipped.
 */
enum class AppIcon(
    val collection: AppIconCollection,
    val animation: AppIconAnimation,
    val skillTag: String? = null,
) {
    // Classic (10)
    Sheaf(AppIconCollection.Classic, AppIconAnimation.FanBloom),
    Harvest(AppIconCollection.Classic, AppIconAnimation.FanBloom),
    Nun(AppIconCollection.Classic, AppIconAnimation.InkRipple),
    Moons(AppIconCollection.Classic, AppIconAnimation.LanternGlow),
    Bird(AppIconCollection.Classic, AppIconAnimation.OrigamiUnfold),
    Khatam(AppIconCollection.Classic, AppIconAnimation.PrismSweep),
    Dunes(AppIconCollection.Classic, AppIconAnimation.CompassSpin),
    Caret(AppIconCollection.Classic, AppIconAnimation.TypePunch),
    Pixel(AppIconCollection.Classic, AppIconAnimation.TypePunch),
    Waraqa(AppIconCollection.Classic, AppIconAnimation.MascotBounce),

    // Pure Creativity — Signature (10)
    Pulse(AppIconCollection.Signature, AppIconAnimation.InkRipple),
    WaxSeal(AppIconCollection.Signature, AppIconAnimation.WaxStamp),
    Inkwell(AppIconCollection.Signature, AppIconAnimation.InkRipple),
    Lantern(AppIconCollection.Signature, AppIconAnimation.LanternGlow),
    Prism(AppIconCollection.Signature, AppIconAnimation.PrismSweep),
    Keycap(AppIconCollection.Signature, AppIconAnimation.WaxStamp),
    Firefly(AppIconCollection.Signature, AppIconAnimation.LanternGlow),
    Compass(AppIconCollection.Signature, AppIconAnimation.CompassSpin),
    Fold(AppIconCollection.Signature, AppIconAnimation.FanBloom),
    Amulet(AppIconCollection.Signature, AppIconAnimation.WaxStamp),

    // Skill Studio (20) — 5 diverse MIT icon design skills x 4 icons each
    Monogram(AppIconCollection.Studio, AppIconAnimation.OrigamiUnfold, "logo-design"),
    Nib(AppIconCollection.Studio, AppIconAnimation.CardFan, "logo-design"),
    Bind(AppIconCollection.Studio, AppIconAnimation.OrigamiUnfold, "logo-design"),
    Quill(AppIconCollection.Studio, AppIconAnimation.CompassSpin, "logo-design"),
    Ledger(AppIconCollection.Studio, AppIconAnimation.CardFan, "icon-design"),
    Spark(AppIconCollection.Studio, AppIconAnimation.LanternGlow, "icon-design"),
    Stack(AppIconCollection.Studio, AppIconAnimation.CardFan, "icon-design"),
    Bookmark(AppIconCollection.Studio, AppIconAnimation.MascotBounce, "icon-design"),
    Monolith(AppIconCollection.Studio, AppIconAnimation.TypePunch, "icon-draw"),
    Aperture(AppIconCollection.Studio, AppIconAnimation.PrismSweep, "icon-draw"),
    Hourglass(AppIconCollection.Studio, AppIconAnimation.CompassSpin, "icon-draw"),
    Echo(AppIconCollection.Studio, AppIconAnimation.InkRipple, "icon-draw"),
    Journal(AppIconCollection.Studio, AppIconAnimation.CardFan, "macos-app-icon-designer"),
    Glass(AppIconCollection.Studio, AppIconAnimation.PrismSweep, "macos-app-icon-designer"),
    Typewriter(AppIconCollection.Studio, AppIconAnimation.TypePunch, "macos-app-icon-designer"),
    Brass(AppIconCollection.Studio, AppIconAnimation.WaxStamp, "macos-app-icon-designer"),
    Owl(AppIconCollection.Studio, AppIconAnimation.MascotBounce, "iconfever"),
    Sprout(AppIconCollection.Studio, AppIconAnimation.FanBloom, "iconfever"),
    Rocket(AppIconCollection.Studio, AppIconAnimation.OrigamiUnfold, "iconfever"),
    Ghost(AppIconCollection.Studio, AppIconAnimation.MascotBounce, "iconfever"),
}

/** The colour a scheme grows from when it doesn't come from the wallpaper. [argb] is 0xAARRGGBB. */
enum class AccentSeed(val argb: Long) {
    Verdigris(0xFF3B6B5A),
    Ink(0xFF35618E),
    Plum(0xFF7A4E7E),
    Clay(0xFF9A4A2F),
    Saffron(0xFF7D5800),
    Slate(0xFF4F5B62),
}
