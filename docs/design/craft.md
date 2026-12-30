# Sheaf: brief

The app's brief for the `app-craft` skill. Correct it when the code or the owner says otherwise.

Updated 29 December 2026 after the owner found the app quick but its movements broken; see One movement, one owner. Before that, 27 December 2026 for the frame rate, the opening and the bar someone can change; see Smooth at 120. Before that, 24 December 2026, when the owner found the app fast but lifeless; see Life and feel. Before that, 23 December 2026 after the owner's first days with PR #22 on their phone. PR #19 rebuilt the phone's structure on top of PR #15, and #22 added sync, the calendar, a note's own look and ink over it. Notes app, Compose Multiplatform for Android and desktop.

**Job:** catch a thought in seconds, find it again without filing it.

**Identity (keep):** paper lying on a tinted ground, dynamic colour with a verdigris seed, soft expressive corners, calm. The rules are in `AGENTS.md`. In a word: quiet.

## Structure

**Jobs, order assumed (owner to correct):** write a thought now; go back to the note I was in; find an old note by a word in it; tick what is done; file things, occasionally.

**On a phone (structure B, accepted 22 December 2026).** Why it is so is under Decisions.

- The list runs edge to edge under two round buttons: the menu, and the view's options. The view's name is a large title that moves up between them once it scrolls away; tapping it goes back to the top.
- **The dock**, under the thumb, holds what is done daily: Notes, To-dos, Search, and create apart from them. Which places it has can be changed in Experimental (`DockLayout`). It changes the kind of thing. Its first item is also where you are: in a folder it takes that folder's icon and name, and tapping it goes back to all notes.
- **The drawer** changes the scope, and answers questions before it is a menu: the week as bars (slide along the days for what was written on each), live tiles (to-dos left, what is pinned, the last picture), folders in their colours with "No folder" as the last of them, tags. Settings, Trash and New note stay at its foot. It pushes the page aside as a card and follows the finger.
- Picking notes and searching take the dock's place, so their buttons are under the thumb too. Search has its field over the keyboard and its filters over the field.
- "Jump back in" is no longer a row of chips over the list; it is behind a hold on Notes.
- A note without a title goes by its first line everywhere (`NoteSummary.headline`); "Untitled" is only for an empty one.

- **The calendar** is a view like the others: the month's days on a card, and under it the notes of the picked day or of the whole month. It opens from the drawer's week, a tile and the wide rail. The grid is the list's first item, so it scrolls away instead of folding to a week.

The wide rail and the permanent drawer keep their places and have the same tiles and week.

**Only the owner can answer:** whether they keep to-dos in Sheaf, and whether they file into folders or search.

## Decisions

### Ready for other people, 28 December 2026

Settled with the owner in conversation before the first public release. Not yet tried on a phone.

| About | Decision | Why | Instead of |
| --- | --- | --- | --- |
| Feedback | A page of its own in Settings with every message and its state; a card over the notes only for a draft or a new answer | It is a letter, not a note: it isn't synced, counted, searched or backed up | A note among the notes |
| Shake | On in betas, a choice in stable versions. The picture is shown first and can be painted over or left out, and none is taken of a locked note | A shake can be an accident | Sending at once |
| Usage numbers | On in the GitHub build, said calmly on the welcome screen with its switch in sight; Settings shows what was sent | The owner's choice; honest because it is said before anything goes | A question in a dialog |
| Getting to know it | A real note whose lines tick themselves as each thing is done; hints one at a time, once, at most one a day | It is learnt by doing | A tour with arrows |
| Experimental and Developer | Experimental stays in sight and asks what people think. Developer is behind seven taps on the version, and always there in betas | Trials need testers; tools don't | Hiding both |
| Asking for support | One card after about a month, never again | | A counter of days |
| Widget | The latest notes and three buttons; no locked note, and none at all while the app is locked | Anyone who holds the phone sees it | |

### The owner's nine pages, 28 December 2026

A document with thirteen screenshots, from daily use of the phone build: English interface, Arabic notes, dark. Built, tested and rendered; not yet tried on a phone.

| Asked | Decision | Why | Instead of |
| --- | --- | --- | --- |
| "Back on the map should let go of the chosen note first" | It does: Back takes away what lies on top, then the choice, then the map. This turns round the rule of one Back | The owner lived with the one Back and it threw them out | One Back, whatever is chosen |
| Names of the islands can't be read, and the cards and options are crowded | Names have the ground's colour behind them and grow with the zoom; a card says its note, its place and what it goes with, and its actions carry words | A map without names is only a picture | More on the card |
| Several notes carried should look like several | The sheets fly together into a stack under the finger, with their number on it | What is carried must be seen, or nobody trusts the drop | One card with a number |
| A pinned card needs two holds to be moved | The first hold picks it up | One rule for every card | |
| A to-do ticked on its card in the list | The card's boxes are real, and only they tick: its words open the note like the rest of it. The note keeps its place in the list until the list is seen anew | The next box must not jump from under the thumb | Sorting at once |
| When was it done? | The core keeps the day of the tick in the block, so it syncs; the line and paper say it, shorter the nearer it is. A setting turns it off | It belongs to the to-do, not the device | A second list of done things |
| The writing bar's tools should be mine | Its tools and their order are chosen from its own format panel or in the settings | They are missed while writing, not in Settings | A page of switches |
| | Undo is among the first of them; numbers wait in the format panel and come by typing "1. " | While someone writes, the top bar with its own Undo is away. A blind reviewer looked for it and found nothing | Keeping the top bar up for one button |
| The top bar takes room while writing | It leaves with the first letter; a small pill brings it back | On a phone with a keyboard three lines were left | A smaller bar |
| The grip is on the wrong side of an Arabic line | It stands where the line ends, whichever language the app is in; a setting fixes it to one side | A line is read by its own direction | The app's direction |
| Moving several lines | A selection is carried by any of its grips | It looks like one thing | A menu |
| Nobody would know a picture has options | A small mark on each picture and cover opens what the hold opens | A hold can't be seen | A hint shown once |
| Words beside a picture; pictures put anywhere | Lines nested under a picture stand next to it. A picture stands anywhere across the page and slides there by hand; with words next to it too, which take the side with more room | It stays a list of blocks, so it syncs, exports and fits another width | Free placing over the text |
| Captions "ugly" | A caption has a place, a look, a colour and a size, seen before it is chosen | A caption on a holiday picture isn't one under a chart | One better default only |
| Pictures cut in the PDF | On paper a picture is never cut; it goes to the next page, or shrinks to one | | Splitting it over pages |
| "A small, suitable Excalidraw" | Shapes, lines, arrows that hold on, words, choosing and moving, and a held pen that tidies its mark, in the drawing block and, but for words in shapes, over a note | The strokes stay each its own change in the note, so drawings still merge | Embedding a web whiteboard: another file format, and no merging |
| Crop, turn and draw on a picture | One editor with three tabs. The result is a new file, and the block remembers the first one, so "Back to the original" is always there. What is drawn stays ink and can still be moved | Nothing done to a photo may be final | Baking everything into the pixels |
| | Going back to the original takes the ink with it: the block remembers how the picture was cut (`cut`), so a mark lies again on what it was drawn on | A ring round a face that ends up on the sky is worse than none | Leaving the ink where it was; asking first |
| Messages "out of tune and ugly" | A small piece of the same surface as the dock, no wider than its words, with a picture for what it is about. The ring round it empties with the time left to undo, a finger stops the clock, a flick sends it off, and a new one takes the place of the last | The inverse bar of Material was the one thing on the page of another colour | A bar over the full width, or a queue |
| A saved file needs a name of its own, with the day | Title, day and a number by default; three other ways in the settings; the name can be changed before it is saved, and asked for each time. A number is used up only when the file is there | Two files never share a name, and they sort by day in any file app | Leaving it to the system's "(1)" |

### After trying the pages' build on the phone, 28 December 2026

Built, tested and rendered. Whether the first hold now carries on the owner's own phone waits for their word.

| Asked | Decision | Why | Instead of |
| --- | --- | --- | --- |
| "A long press doesn't move the note unless I lift and press again" | One press has one answer: whatever makes a row pick its note makes that press one that carries it (`NotePress`), on every page. The Developer page says what became of the last hold | The row and the list each timed the hold by themselves. Android tells the row early of a firm press, and a thumb that rolls askew kept the row's hold and lost the list's | A longer time or a wider slop |
| "The drawing button isn't there while I write" | A drawing is one of the things the paperclip offers, everywhere; the bar and the format panel no longer have a second button for it. Whoever put it in their bar keeps it there | One place to look for what goes into a note | Another button in a full bar |
| "3/4 stays though I ticked them all"; an empty box counted, and had a date | A finished note's card stays, and says what the note says now. A box with no words is no to-do: not counted, not dated. Its tick is kept for when it has words | The card showed the note as it was before the last tick | Reading the list again only on coming back |
| Pictures jump from side to side, and Centre does nothing | A picture stands where it was put, whatever is next to it: a letter typed there, or taken away, moves it nowhere. Its lines take the side with more room, and go under it where they would have less than 120dp. One that was put nowhere stands where reading starts. Only one whose caption is beside it keeps to the sides | The first letter on an empty line sent a picture from the middle to the edge, and deleting it brought it back. What is written must not move what was put by hand | Free next to empty lines and at a side next to words, as it was before; words on both sides; squeezing them into a strip |
| At 15% the frame is wider than the picture and "…" covers it | The frame takes no room of its own; on a small picture the share stands over it and the mark beside it | | A larger least size |

### Fourteen notes from the owner's phone, 27 December 2026

A list with screenshots, from daily use in Arabic. Built, tested and rendered; not yet tried on a phone. Their words are shortened in the first column.

| Asked | Decision | Why | Instead of |
| --- | --- | --- | --- |
| "An empty numbered line stands on the left in an Arabic list; let it be smart" | A line without words goes the way of the line before it in its list, then of most of the note, then of the app's language (`Directions.kt`) | It is about to say more of the same | Always the app's language |
| "I drag a line down and it keeps its number; I move it again and it goes back to 1. Is that standard?" | Notion and Markdown count by place, Word by list. A numbered line moved out of its list goes on counting from the list above it (`goesOn`), and so does the rest of a list parted in its middle. Typing `7. ` or tapping the number sets it, with "start at 1" beside it | Whoever parts a list is mostly still in it, and the other wish is a tap away | A number that never changes, which is wrong as soon as a line is added |
| "Drawing over the note changes its size and the picture's. Is that meant?" | It was: ink had its own scale, so the page was laid out anew for it. The page now looks the same with and without ink, and ink over a picture belongs to the picture, at any size and side | What is written over must not move under the pen | Ink that floats over the page |
| "I can't move a picture right or left, or resize it" | Two fingers on it, or "Size and place" in its menu: corner handles, three widths, three sides. Carried, it lands on the side it is let go on. It then stands alone; put beside others, or set back to automatic, it joins their row again | The justified rows stay the easy default | Free placing, which breaks on another width |
| "A cover of one picture or several, as nice as those in the note" | The first large and in its own shape, up to three squares beside it, the last counting the rest; or one at a time, whole, with the next peeking in and dots under it. Lists show the same collage before the note is opened | The height follows the picture, so nothing is cut that needn't be | A banner of one fixed height |
| "The bars don't hide while scrolling" | They move with the finger, by as much as the page does, and the page is laid out as if they never moved. They are back when scrolling back, at either end, with the caret and with anything open. A switch in Notes keeps them | What moves with the hand isn't noticed; what starts on its own is | Fading after a while |
| "After taking the note back from the sidebar the glow doesn't come again" | The tab goes by where the platform's drag is, every time | Only the hold before the drag told it before | |
| "Hold and scroll to choose several", "drag several like one" | While some are picked, a hold on one that isn't, moved on, picks all between, scrolling on at the edges, in lists, the gallery and the pinned row; back lets go of them. A hold on a picked one carries all that are | The first hold keeps meaning pick or carry, so nothing learned changes | Sweeping from the first hold, which would take the place of carrying |
| "Hold here, then slide to choose without lifting" | Every button with a menu opens it under a held finger, which slides on to a line of it; the bar over the keyboard is slid along like the dock (`HoldSlide`). Let go outside and nothing is chosen | One movement for what took two taps. A tap is still a tap | A gesture for two buttons only |
| "Leaving a drawing, and unlocking, buzz" | Sheaf itself vibrates at neither (`QuietReturnsTest`). What is felt is Android's: its Back gesture and its unlock sheet, which an app can't change | | A tick of our own on top, which would be felt as well as the buzz |

### "No folder" as a place of its own

The owner's idea, 27 December 2026: some file their notes, some a few, some never, and all of them use the app. Built, tested and rendered; not yet tried on a phone.

| Decision | Why | Instead of |
| --- | --- | --- |
| One name everywhere: "No folder", «بلا مجلد» | Two names read as two places | "Not in a folder" beside "No folder" |
| It is the last row among the folders, with a count, opened and dropped into like them. It is there once a first folder is | It answers the same question as a folder: where is this note? Without folders it would only be All notes again | A tile among the smart views |
| It is spoken of as a place and not as a chore: a number, never "3 to file" | Not filing is a way to use the app, not something left undone | A tile that says "All done" at none |
| It stays the absence of a folder in the data, and has no menu | It can't be renamed, deleted, moved, or made twice by two devices | A folder row in the store |
| On the map it is one land, and a sheet put down anywhere on it leaves its folder. Hashtags, linked groups and quarters are neighbourhoods in it: a tint of the land, with smaller names. A tap on one goes to it | As islands of their own they looked like folders, and a sheet put down on "#book" only lost its folder | A plain heap, which is one large grey island for someone with few folders |
| The neighbourhoods are the same with folders and without | The first folder someone makes moves nothing but the notes put into it | Other limits beside folders than without any |
| Without any folder the land has no name and isn't seen, and its neighbourhoods look as islands do | It is all notes, and they are the map | |
| Every neighbourhood has a name in sight: over it, else on its own papers, else a little smaller. The room for names grows with the library. Whole quarters are called so in Arabic («الربع الرابع 2026») | Three blind comparisons with the map before: nameless grounds were what it lost by, and Arabic months with a year are wider than what they name | A name that is left out where another is in its way |

### After the owner's days with PR #22

On 23 December 2026 the owner sent a recording from their phone (POCO F3, Arabic) with a list of what bothered them and what they wanted, and left the design to us: "fix all this and show me what you can do". Built, tested and rendered; not yet tried on a phone. Their words are quoted in the first column.

| Asked | Decision | Why | Instead of |
| --- | --- | --- | --- |
| "I can't select all the text in a note, or more than one line together" | The note keeps one selection over all its lines (`RangeController`): a hold takes a word, and its handles or the same finger go on to any line. The title is not part of Select all | Each line is a text field of its own, and a field's selection can't leave it | Turning the note into one field, which would give up blocks |
| "Reorder the folders and notes, only in the interface" | "My order" is one of the sorts. Choosing it starts arranging; a note goes by its handle or by a hold anywhere, and Done sits where the dock was. The order is one list, kept on the device | Moving a note must not edit it, date it or send it to other devices | A position inside each note |
| "Order, show and hide what is in the sidebar" | Edited in the sidebar itself or in settings, with a way back to the original. All notes can't be hidden | It is judged where it is seen | A list of switches in settings alone |
| "Pressing the calendar in the sidebar opens it, and it only goes back by pressing the same day" | An open day folds with a tap anywhere else in the sidebar, a tap or a pull on its foot, or when the sidebar closes | The way out has to be where the finger already is | A close button |
| "I only just found how to save a table as a picture" | The table has a save button on its own corner, as a drawing does, and the toolbar shows one while the caret is in a table | It is about this table, so it is on this table | A line in the note's menu |
| "The saved notice doesn't show while the keyboard is open" | Messages are drawn above the toolbar and the keyboard | | Closing the keyboard to show them |
| "Export everything, or one folder, as a zip, and restore it, not only as Markdown" | One ZIP does both jobs: the notes as Sheaf keeps them, to restore, and a Markdown copy to read anywhere. Nobody chooses a format | The person can't know which one they will need on the day they need it | Two exports |
| | Restoring only adds. A note that is here takes in what it lacks, one deleted for good comes back under a new id that is the same on every device, and nothing here is deleted or replaced. A ZIP of Markdown from elsewhere comes in too | Restoring is done in a fright, so it can't be able to make things worse | Replacing the library with the backup |
| | The trash and the device's settings stay out, and the sheet says so of the trash; someone's own order goes along | A backup shouldn't bring back what was thrown away | |
| "The settings could be better, more practical and smarter" | The hub opens with how many notes there are, whether they are backed up and how many changed since, with the backup a tap away. What isn't working (reminders the system hides, a lock on a device without one) shows there only when it matters | Settings know things worth saying before anyone asks | A page of statistics |
| | A search result shows what the setting is set to, turns a switch on the spot and starts what it starts | Most visits change one thing, and that is the shortest way to it | Only leading to the page |
| | A changed page offers to go back to how it came, with Undo. The language and the app's lock are left alone | Trying things out costs nothing | One reset for everything |

### A note's own look, ink, sync and settings

The owner asked for these in December 2026, with June's settings, calendar and note themes as the standard. June (GPL-3.0) was read as a reference; none of its code or artwork is in the app (`reference/june` keeps the parts worth reading). Built and rendered, not yet tried by the owner on a phone.

| Decision | Why | Instead of |
| --- | --- | --- |
| A note's colour is one hue that grows a whole Material scheme. It wears its own, or its folder's, or the app's | One choice keeps every ink readable in light and dark, and a folder dresses all its notes at once | Picking a background, a text colour and an accent apart |
| The look sheet has no scrim, and the note changes behind it | The note is the preview | A sample note in a dialog |
| Ink over a note belongs to the block under the middle of the stroke, and moves with it | A circle round a word stays round it when a line is added above, on another device too | One sheet of ink over the whole note, which slides off its words at the first edit |
| Writing over the note is a mode with its own bar, ended by Done; two fingers scroll. Once a pen is used, fingers only scroll and a hand resting beside it changes nothing. The page takes strokes up to its edges, so Android's Back gesture and navigation bar wait until Done | A finger can't both scroll and write | Guessing which one was meant |
| The note's menu is a sheet: day, title, five tiles, rows, contents, numbers | It answers "what is this note" and acts on it, within the thumb's reach | An overflow menu and an information sheet beside it |
| Undo, redo, look, ink and more stay at the top of a phone's note; pin and share moved into the sheet | They are used once a note, not once a minute | Seven buttons in one pill |
| A drawing or a table saves from its own corner in two taps, to Downloads/Sheaf or a chosen folder, and says where with Share beside it | The system's save page was the slow part | A save dialog every time; it is still a setting |
| The lock is the device's own unlock, and says it hides the note without encrypting it | A lock that promises more than it does is worse than none | A password of Sheaf's own, which can be forgotten |
| Sync is off until a place is chosen: WebDAV, Google Drive, or a folder another app syncs | The network is optional, and nobody has to trust a server of ours | An account |
| Each device writes only files of its own in that place, and reads everyone's | Two devices can never overwrite each other, so there is no lock and no conflict copy; the CRDT merges | One shared file per note |
| Settings are a hub of pages with a search over every setting, each row showing its present state | Most visits change one thing | One long page |

### Liquid glass, an experiment

The owner asked for liquid glass across the app in December 2026, left every choice open, and then asked for big new looks to go into the experiments. It is off until turned on, and the plain look stays the default.

**It stays an experiment until the owner says otherwise.** On 27 December 2026, with it on their phone: "put liquid glass back in the experiments, and don't take it out before you have my approval, because I don't like it yet". Its switch and "Kind of glass" had moved to Appearance in #27; both are on the Experimental page again. Don't move them, turn it on for anyone or build a feature on it without the owner's word, whatever the date below says.

| Decision | Why | Instead of |
| --- | --- | --- |
| Notes are paper, and what floats over them is glass: the dock, round buttons, toolbars, menus, cards and sheets | Two materials with one job each. Words always lie on something solid | Glass cards and glass notes, which are hard to read and heavy to draw |
| Glass never lies on glass | A pane over a pane is mud. Buttons in a bar are ink on it, not panes of their own | A glass button in a glass bar |
| What a pane does to the light behind it is worked out, not picked: a curve leaves the page as it is wherever the ink reads on it and never lets it past the point where it wouldn't (4.5 to 1). `GlassToneTest` checks every accent, light, dark and black | Over white paper the glass can be clear, and over a black photograph it is only as light as it has to be. A list can hold any picture, and wallpaper palettes are not ours to choose | One tint for everything, which has to be as thick as the worst photograph asks for; that made the first glass look like milk |
| With glass, the library's ground has a few wide pools of the palette's own colours, standing still, and one ground runs under every pane | Glass over a flat ground is a grey sheet | A picture or a moving gradient, which costs battery and takes the eye off the notes |
| The page goes out of focus by degrees under the controls, and keeps its colours | It says that the page goes on, and gives the glass something to bend | The plain look's fade into the ground, which leaves the glass nothing |
| A note runs under its toolbar to the edge of the phone; the line being written always comes out from under the bars | The page is as tall as the screen | A bar that ends the page |
| The pill under the dock's item rises into a drop of clear glass while a finger slides | It shows what the finger is choosing, larger than the finger hides | A second pill |
| The light on the edges follows how the phone is held, through one gravity sensor for the whole app, listened to only while the app is in front, and not when the person has turned animations off | It is what makes it a thing and not a picture of one | A fixed highlight |
| Clear or Frosted is asked only once glass is on | Some want to see through it, some want calm | Sliders for blur and opacity |
| Dialogs and the short messages (undone, saved) stay solid | They interrupt, and must read at a glance | Glass everywhere |
| The page is put out of focus once, small, and every pane looks at that picture. A pane is then one pass of one shader: outline, bent edge, colour, light and shade together (`GlassScene`, `GlassShaders`) | The first glass had a library ([backdrop](https://github.com/Kyant0/AndroidLiquidGlass)) draw and blur the whole page again for each pane, with five layers on top | Five effects laid over each other for each pane |
| A pane's edge bends the page as a drop does, most at the very rim and not at all where it is flat, and the light on it is part of the glass | What says "glass" is what happens to the page along the edge | A white line drawn round it |
| While a finger slides along the dock, the bar and the create button run together like two drops, and part as it lifts | It shows that one movement reaches them both | Two panes that take no notice of each other |
| Glass forms and leans: a card held up from the dock bends the page more and more as it comes, and a pressed pane swells and follows the finger a few dp | A drop has a body | A picture of glass that fades in |

Glass needs Android 13, for the shaders it is made of; on older phones the experiment isn't offered. (Android 12 could blur but not bend, and what it showed wasn't this glass.)

The owner asked for all of it to be made anew on 29 December 2026: "fix and improve liquid glass, completely and radically". The four rows about the shared picture, the edge, the drops and the leaning are from then. Built, tested and rendered here; **not yet seen or felt on a phone**. *To ask on the phone:* is it a pleasure now? Is the smoothness test as good with it as without?

### Pictures, voice, places and backups that make themselves

The owner asked for these on 23 December 2026, with June as the thing to beat. Built and rendered, not yet tried by the owner on a phone.

| Decision | Why | Instead of |
| --- | --- | --- |
| Pictures that follow each other stand in justified rows, each whole and in its own shape. There is no gallery block to make: put pictures side by side and they are one | A photo's shape is part of it, and the note's order already says which belong together | June's strip to swipe through, which hides all but one; square crops |
| Hold a picture to lift it: let go where it is for its menu, or carry it anywhere | One hold, as on the grip of a line | A handle on each picture |
| Pictures, places and recordings keep the same margin on both sides, and the grip lies over their edge | A line gives its end margin to the grip; what fills the width would look pushed aside by that | One margin for everything |
| A caption is the picture's own text, under one alone and over the foot of one among others | It is searched, synced and exported like any words | A field that is always there, empty |
| One paper clip holds pictures, camera, voice and place | The toolbar has room for what is used every minute; these are used once a note | Four more buttons |
| Recording is a bar over the toolbar, and the note stays open to write in | People write while someone speaks | A screen or a sheet of its own |
| Leaving a note, a full recording and quitting the app all keep what was said; only Discard throws it away, and asks after five seconds | It can't be said again | A question on the way out |
| Sound runs from the left in Arabic too, with its play button on the side reading starts | Every recorder does, and Material says so | A mirrored waveform |
| A place keeps a picture of its map in the note | It shows on a plane, on every device, and in the PDF, and asks no server again | A live map in the page |
| The first map is preceded by a few words: whose it is, and what they see. Nothing is asked of them before, nor for a place that came from another device | "Local-first" is a promise, and where someone is looking is about them | A line under the search, read after the fact, or a switch in the settings |
| What is chosen on the map is what is added, though the map is still on its way or the phone's own place comes late | The person has decided; the machine is only catching up | The middle of the map at that instant |
| The pin stands still and the map moves under it | The finger never covers what it points at | Dragging a pin |
| OpenStreetMap, drawn here, darkened for a dark theme | No key, no account, no company watching; and it works on phones without Google | A maps SDK |
| Backup says how it is doing on its own row of the settings, with a dot only when there has never been one or the last one failed | A warning that is always there is not read. The owner called the card at the top ugly | A card above everything |
| Backups come by the calendar, by how many notes changed, or both, and only when something changed | Ten quiet days need no copy; one busy day does | A schedule alone |
| What a table is saved as is asked when it is saved, not in the settings | The save button already offers both | A setting that says it twice |

### Life and feel

On 24 December 2026 the owner sent a recording from their phone: "excellent, but it lacks life", with some movements "far too fast and broken". They left the design to us. Built, tested and rendered here; **nothing below has been felt on a phone yet**.

| Asked | Decision | Why | Instead of |
| --- | --- | --- | --- |
| "No animations, some things very fast and choppy" | `PACE` goes from 5 to 1.2: near Material's own times | At five times the speed a movement is three frames, which reads as a stutter. The speed they asked for the day before was in the waiting, and that stays | Slowing single movements by hand |
| "It would be nice if the page stretched a little under my finger" | `Modifier.elastic()` on every page that scrolls: it stretches past its end, also with nothing to scroll, and springs back | A page that answers a finger feels held | Android's own stretch, which does nothing on a page that fits |
| "Pressing a button should be somewhat fun" | `Modifier.squish()`: what is pressed gives a few dp under the finger and springs back; tiles lean towards it. What gets chosen pops (`pop`, `bounceOn`). Still no vibration on a plain tap | The same few dp on a small button and a wide row, so nothing looks as if it collapses | A ripple alone |
| "Many things have a handle but stop at half the screen" | Sheets with more to show (`SheafSheet(tall = true)`: emoji, fonts) open half-way and go up to the top; the others, a note's look among them, open as tall as what they hold. A sheet waits for the keyboard to leave | A handle promises that it can be pulled | |
| "Adding a folder, or a note to a folder, is still not pretty" | One sheet of cards in the folders' own colours. "New folder" turns the same sheet into the form, with the folder drawn as it is made. The pick is marked before the sheet leaves | Choosing and making are one errand | A list of rows, and a dialog over the sheet |
| "Reordering must work with a long press too" | Holding a note and carrying it puts it where it is let go. That starts "My order" from what was on screen, with Undo. Carried to the edge it opens the drawer, to go into a folder | The hold was already there, and led only to folders | Only the sort menu |
| "Dragging a note into a folder: the folder, or where it takes, is far too small" | The whole height of the start edge takes it, 96 dp deep, as soon as the note has gone 40 dp sideways and its card hangs over the edge (`WayOut`). The edge lights up, and the tab goes up and down beside the finger and comes out to meet it, 46 to 76 dp wide and 160 tall | A finger holds a card by its middle, and can't reach the last 24 dp without its hand leaving the phone. Only going sideways counts, so a thumb that drifts while it puts notes in order takes nothing out | A larger tab in one place, which still has to be aimed at |
| "Taking the note back doesn't shut the folders, and after shutting them it won't open again" | A note held over the page beside the open drawer for 0.3 s shuts it, and the edge opens it again, as often as wanted in one drag. The edge's target lies on the page and goes aside with it (`DrawerEdge`) | A drag is told only to the targets there when it began, so the edge's target, taken away while the drawer was open, never heard of it again | Targets that come and go with the drawer |
| "Dragging folders doesn't show the new order clearly, in the drawer or on their page" | The other folders slide aside at once and the open place is drawn, set in as deep as the folder would be. The carried one is lifted in another colour with the folders inside it, and lands there. Over the middle of a row it draws back to the end, that row lights up, and its name reads "Work › Books". Held near the top or foot, the page scrolls (`FolderReorderState`) | The result is on screen before the finger lifts | A line between two rows, which the carried row covered |
| "Add debugging and performance tests in the app" | A Smoothness page: a test that uses the app by itself on the person's own notes for some 15 seconds and says in words which place stutters and what held it, with a report to share; and a gauge that floats over the app | Only the phone itself can say it, and a number alone helps nobody | A developer's overlay |
| | The app asks for the display's full speed, with a switch | Frames in the recording were 33 ms apart in slow movements, which may be the display and not the app. The test tells the two apart ("ready in time, shown slowly") | |
| The eighteen fonts | An Arabic and a Latin font, chosen apart, for notes in the default typeface, and with a switch for the whole app | An Arabic note has English words in it | One list of eighteen |
| | A note grows out of its card and shrinks back into it, and follows a Back gesture | It says where the note went | |

Mixing two fonts in one text needs Android 10. On older phones and on the desktop a chosen Arabic font writes the Latin letters too, and the settings say so.

*To ask on the phone:* is 1.2 right, or still too quick? Does the stretch ever fight a pull? What does the smoothness test say with glass on and with glass off?

### Smooth at 120, and what it costs

On 25 December 2026 the owner sent a second recording: "find what causes these performance problems and the strange stutter when a note opens and closes", with a condition: Sheaf must be able to run locked at 120 frames a second in any circumstances, on the least power. The gauge in the recording said 54 to 56 with glass on, with frames of 40 to 80 ms, and a note closed in four frames. Built, tested and rendered here; **the rate has not been measured on a phone since**.

| Asked | Decision | Why | Instead of |
| --- | --- | --- | --- |
| The stutter of a note opening and closing | `PhoneStage`: the list stays composed under a note, undrawn. The note is composed, laid out and drawn once before it moves (`PageMoment.ready`), and from then on a frame only places three pictures: list, page and card | Three things fell on the first frames: the whole editor was built while it already moved, the list was built anew on the way back, and the shared elements measured both screens and drew their letters again at every size. At 120 a frame has 8 ms | `SharedTransitionLayout`; or moving less, which only hides it |
| | A note that is slow to open holds the movement for 260 ms at most | A tap must be answered | Waiting for as long as it takes |
| | A new note comes up from the bottom as a sheet of paper | It has no card to grow from | Growing out of the middle |
| Glass while something moves | A pane is worked out again only when what is under it changed, not when it and its page moved together. The blur is one picture for all of them. The light on its rim follows the hand in steps of 1.5° | The same picture was made again up to 120 times a second | Glass that switches itself off as things move, which is seen |
| The least power | Nothing is drawn while nothing moves, so the display's full speed costs only during a movement. Under Android's battery saver glass is plain and the opening animation is skipped; "Lighter effects" does the same by hand | What draws battery is frames nobody asked for | Lowering the display's rate when still: the first frame of the next touch would be a slow one |
| "Improve the opening speed a lot" | The notes begin to open with the process (`SheafApplication`), not with the screen. Sync, reminders, the backup plan, the launcher's icon and the map's client wait until the first screen is up (`Open.shown`). The opening animation is computed as it is drawn and holds no touch | On the first screen only what it shows may take time | A longer splash |
| "Smoothness" becomes "Developer", with more in it | How fast things move, down to none; lighter effects; how long the last opening took; space and memory used; a new search index; clearing what is temporary; and the app's details to copy into a report | Each answers a question someone asks when something is wrong. Nothing on the page can lose a note | Switches that only the one who wrote them understands |
| "Editing the bottom bar" | An editor on the Bars page (first among the experiments) with the bar drawn above it: drag, take out, add, five places at most. Notes always stays. Every place has a card behind a hold, like the first three. The trial of the calendar in the dock ended with it: it is one of the places to add | Five still fit a phone 320 dp wide beside the create button. Notes says where you are and is the way back | Any number of places, or a second row |
| "The preview covers the screen while I scroll" | The sample shows the app in small (list, dock, an open note), so every setting of the page is seen on it. It folds with the scroll into one line that keeps the paper, the font and the colours, and a tap opens it over the page, wherever that is. Scrolling on folds it again | Folded it takes 60 dp and still answers "how does it look now?" | A sample that scrolls away, so each change means going back up |
| "The icon at the top must not stay while scrolling" | On every page of the settings the icon shrinks away and the title gets smaller as the page moves, 72 to 52 dp | Once the page is known, its name is enough | |

*To ask on the phone:* what does the smoothness test on the Developer page say now, with glass and without? Is 5 the right most for the bar?

### One movement, one owner

On 29 December 2026 the owner tried the quicker app on their phone: "Did you remove the animations when I said make it faster? Animations are a feature, not a flaw." The keyboard came up in jerks, the opening looked bad although it was quick, the settings flashed, and so did the list on the way back from the map. Filmed frame by frame, each was two or three things moving one place at the same time. None of it is settled until they have felt it on the phone.

| Asked | Decision | Why | Instead of |
| --- | --- | --- | --- |
| "The keyboard's animation is bad and broken" | The page keeps its size. The keyboard only covers more of it, the tools stand on the keyboard, and the page is carried up as a picture by as much as the line being written needs (`KeyboardRide`). Once all rests, the same way is scrolled for good, unseen | The page was laid out again at every step (260 to 590 composables a frame), and three things moved it: the padding, the text field's own scroll and ours. Android gives the keyboard's height after composition and before layout, so what is composed or scrolled for it comes a frame late | A scroll that chases the keyboard |
| "Flashes when opening the settings or moving in them" | A page pushes the one before it aside, whole and opaque, and gives it back the same way (`PushPages`); the back gesture drags it. The new page is composed and drawn once before anything moves | With one page fading out as the other fades in, two frames in the middle showed nearly nothing | A shorter fade |
| "A strange flash, like a refresh, back from the map" | The map draws its cards until the list has taken their place, and their words cross over on the way | The last frame of the map had no cards and the list wasn't there yet | |
| "Even the opening animation is bad now" | One icon, one movement. Android's splash stays until the first page can be drawn whole; then the very icon on it draws back and springs off with its own character while the ground opens and the list rises, both from the first moment (`LaunchScreen`, `AppIcon.leaving`). It starts with the first frame it is given, and a late frame holds it back. With the opening animation off, in battery saver or from another app it is a plain fade, never a cut. What Android draws first has the app's own ground | Android's splash gave way to an empty window, then to a second splash with another icon in another place on another colour, which was cut off in the middle | No opening at all; a longer splash |
| "The side bar goes back before the settings page opens" | A page out of the drawer comes over the drawer, which stays open and whole under it and is put away once nobody sees it. A view, which is the list itself, is shown first and the drawer closes over it | The drawer was shut first, so the bare list stood there for two or three frames | A quicker drawer |
| "Opening isn't the best compared with the others" | The movement starts at once instead of waiting for a steady frame, the ground is open in 180 ms instead of 270, the icon is gone after 340 instead of 420 and the rows follow twice as close. What the first screen doesn't show (the drawer, the rows ahead) is made after it. The APK carries its profile for Android 15 and later, which compiles it as it is installed | Beside two other apps in the owner's recording, the notes were there a tenth of a second later | No movement |
| "Scrolling the notes as well" | A row (`NoteSheet`) is one layer that takes its colour, shape and lift from one place, and asks for no frame while nothing about it changes; Material's list item brought eight animations for each. Rows are made ahead of the finger in the time the frames leave over, and kept for the way back | All of a row was made in the very frame its edge came in | Fewer things on a row |
| Rows of the notes showed through as To-dos came in | Each view has a list of its own | One list went on through all views, so the old rows faded out among the new | |

*To ask on the phone:* does the line stay with the keyboard? Is the opening too much, or too little? Does a long throw through the notes stay even?

### Pace

The owner asked for everything (opening, writing, search, animations) to be at least five times faster, 23 December 2026. A day later they found the movements too fast (see Life and feel), so the number below changed; the rest stands.

| Decision | Why | Instead of |
| --- | --- | --- |
| One number, `PACE` in `:core:designsystem`'s `motion` package, sets how much quicker than Material's own times every movement is: 5 at first, 1.2 since 24 December 2026. Code goes on writing Material's times and springs, and imports `tween`, `spring`, `fadeIn` and the rest from that package; `PaceTest` checks | Each movement keeps its shape and its place among the others, and the pace can be tuned once, on a phone | Shorter times written at each of a hundred places |
| What is timed for a person rather than moved is left alone: the hold before a gesture, a message's stay, the moment a ticked to-do waits before it goes, the mark on a setting that was searched for | Those are there to be read or to be taken back | One pace for every number in the app |
| The opening is short, and a touch goes through it to the notes under it | An app that is ready shouldn't make anyone watch it open | The two thirds of a second it held the screen |
| Search answers each letter as it is typed; the count and the results always belong to the words they name | The index answers in a few milliseconds, less than the wait that used to spare it | A pause before each search |
| A list starts from what it last showed (`NoteRepository.lastSeen`) and is brought up to date a moment later | Coming back from a note shouldn't begin with an empty page | Reading the notes again first |

### Settings divided anew, 29 December 2026

"Redesign the settings completely: I'm not satisfied with how they look, and they may be hard to understand." What was there was twelve alike rows of green icons with vague names, a page called "Notes and editor" that held everything, the bottom bar hidden among the experiments, and automatic backups with no switch to find.

| Asked | Decision | Why | Instead of |
| --- | --- | --- | --- |
| "Hard to understand" | A setting shows what it does before it says it. The hub opens on four small pictures of the app as it is now (theme, text on its paper, icon, bars), low enough that Backup and Privacy show on the first screen; the theme, the layout of the list, the paper and the fonts are picked by their picture; and the pages about how something looks carry a sample of that very thing: the app, a note, a note being written, the list | Reading is the slow way to learn what a switch does | Longer explanations |
| | Pages are named by what someone wants to change, not by how the app is made: Text and paper, Notes list, Writing, Bars and tools, Backup, Import and files, Language and time. They stand in groups: everyday use, your notes and data, more | "Notes and editor" and "Saving" had to be opened to know what was in them | Fewer, longer pages |
| | Inside a page rows have no icons, and the value stands across from the name. A group of pages shares a colour, on its rows, over its pages and beside its search results | An icon beside each of ten rows points at nothing, and a colour that differs from row to row says nothing either | A colour for each page, tried first and dropped: it was only decoration |
| | A row's end says what a tap does: a small arrow opens something here, two arrows a choice in place, an arrow out leaves the app | | Rows that all look alike |
| Automatic backups | One switch turns them on, weekly, and what only means something then shows under it. The page says first how things stand and has the button to make one | "Never" in a menu called "Make one" is no switch | Two menus that are both the switch |
| | It never promises more than is so: where the copies are only on this device it says they are lost with it, and has the way to keep them elsewhere, with no tick beside them; and after a failure it names the last good copy | A backup page that comforts falsely is worse than none | A cloud, which stood for copies that were on the phone |
| The bars | One page for the three of them, one at a time: at the bottom, at the side, for writing. The bar drawn above is the one being changed | They are the same kind of work, and the bottom bar is no experiment any more | Three places |
| The app's icon | The icon large with its name and idea, a way to watch it open, and all of them under it | Families, masks and names of movements were words only their maker knew | Filters |
| Privacy | One sentence on where the notes are, then the switches. That the lock doesn't encrypt the notes is always in sight; the rest is there for whoever asks | Nobody read the paragraphs, and the one thing that must not be missed was among them | The same words in a wall |
| Samples | A sample shows only whole lines, and folds to one line as the page is scrolled: the setting changed last, in words. Let go halfway it goes on to one of the two. With large text it starts as that line. Words stand on the rules of ruled paper | A line cut in half looks broken, and a sample at its full height leaves no room for the settings | A sample that stays large, or fades as it folds |
| Back to the original | An outlined button, "Put these settings back", with what it leaves alone under it, and Undo | "Reset Files and storage" under "Clear temporary files" read as deleting files | A reset named after its page |
| The fonts | Under a style other than the default the two fonts name none, and say that choosing one goes back to it | A serif style over "English font: System font" contradicts itself | Hiding them, which moves the page |
| Notes from elsewhere | First on the page that is named for it, a row for each place they come from: Google Keep, another app (which opens what Restore opens), Markdown files | People know which app they come from, not what a ZIP of Markdown is | Rows named by the kind of file |
| Large text | From 1.3 times on, page names have one size and no icon, what stands at a row's end belongs to its first line, and marks go over their words | Names of different sizes and switches far from their names | Everything shrunk to fit |
| Nothing found | The settings most often looked for are offered to tap | | An empty page |

### PR #19

The owner had found the drawer "far from creative or smart" and the app "not modern by this month's standards", and left every choice open. After trying the build on their phone (POCO F3), hold speed, haptics and the drawer's drag included, the verdict was (in Arabic): "I tested them all and they are excellent." Treat these as settled; reopen one only for a new reason.

| Decision | Why | Instead of |
| --- | --- | --- |
| A dock changes the kind of thing, the drawer changes the scope | To-dos and search are daily and were at the far corner or the top of the screen. One menu mixed views, contexts and rare places | Drawer only, as in PR #15; or no drawer, which makes a deep folder tree slow to cross |
| The dock's first item takes the open folder's icon and name | It says where you are and is the way back, without a breadcrumb | A fixed Notes item |
| A tap on create makes a plain note at once; a hold offers the rest | Catching a thought is the first job, so it can't cost a menu | The create button's menu |
| Holding a dock item shows what is inside, and letting go acts | Reopening a note or ticking a to-do takes one movement and no screen | "Jump back in" chips over the list, which cost space on every visit |
| The drawer opens with the week and live tiles, then folders | It answers "what did I write, what is left" before it is a menu | A list of names with counts |
| The drawer pushes the page aside | The page stays in sight and in the hand, so closing is the same movement back | A modal sheet over the page |
| Selection and search controls take the dock's place | They stay under the thumb, and clear of the status bar | A bar at the top |
| A title that scrolls away, and no search bar on the phone's list | Search is in the dock, so the notes get the height | The search bar that hid on scroll |
| The line's handle has a menu on tap, and the typing row's arrows move the line by sliding | The margin is narrow and far from the thumb while typing | A small grip that only dragged |
| Draw left the typing row, and stays in the reading toolbar and the format panel | The arrows needed the place, and drawing seldom starts mid-sentence | Another scrolling button |
| A note without a title goes by its first line | A list of "Untitled" tells nothing apart | Asking for titles |
| A note's day is its own date, or else the day it was made, in the calendar and in the drawer's week | The two must agree on what a day holds | Counting edits, which moved a note to today whenever it was touched |
| The calendar's Today only goes to today, and + on a picked day makes a note for it | A button that at times goes somewhere and at times makes a note can't be trusted | A daily page behind Today |
| A row is washed only by its note's own colour; a folder colours its icon, its days in the calendar and, on a phone, its own screen | In a mixed list, folder washes would turn every row into a patchwork; between two other panes a tinted one looked like a strip | Washing rows by folder too |
| A locked note says "Locked" where its words would be, and is not copied, shared or dragged out from a list | The list must not say what the lock hides | Blurring the words |
| Undo follows a release that changes something | A slide can end on the wrong row, so nothing done by letting go may be final | A confirmation |

**The feel that was accepted**, so that later work starts from it (its springs and times now run at `PACE`, see above): a hold is the system's long press; a card enters with damping 0.78 at medium-low stiffness from 86% of its size; a row under the finger grows with damping 0.62 at medium stiffness; a card shows at most four recent notes; the line moves a step for each 30dp of sliding; the drawer shrinks the page by 6% and rounds it to 32dp; frequent ticks are at least 35 ms apart.

**Lessons for the next gesture:**
- A card placed from a finger's position uses `absoluteOffset` and absolute alignment. Plain `offset` mirrors in Arabic and opens the card away from the finger.
- Callbacks read by a long-lived gesture go through `rememberUpdatedState` as a lambda. A reference to a local function (`::openRow`) can keep an old row and act on it.
- Auto-scroll while dragging needs a slowest speed: near the edge zone's rim it crept by less than a pixel and never arrived.
- Try a high-contrast wallpaper palette and an English line inside the Arabic interface. Both broke things the default captures looked fine in.

## Binding facts

- Current Compose with Material 3 Expressive, so nothing in the toolchain limits it.
- On a phone: `PhoneChrome.kt` (dock, top buttons, picking, search) and `PushDrawer.kt`. Wide layouts and the desktop have a rail or a permanent drawer and need a mouse and keyboard answer for every gesture.
- Already there: swipe to pin or trash with a threshold haptic (rows and gallery cards), hold to select that turns into dragging onto folders, a view menu that stays open, recent searches, templates. Build on these. A lift menu would fight the hold on note rows.
- Every vibration passes through `GatedHaptics` (one setting, at most one frequent tick in 35 ms). All of them use the named helpers in `Haptics.kt`. The owner wants haptics and never a buzz: a plain tap on a button is silent, only gestures and ticking a box are felt, two effects never run into each other, and an effect the motor can't play crisply is left out (`crispHaptics`).
- Wallpaper colours can make `secondaryContainer` dark in a light theme, so anything on a selected fill goes inside `SelectedInk`.
- Strings go to both catalogs in `SheafStrings.kt`; counts go through functions.
- Proof: the `Screenshots` harness and Compose UI tests. The Rust core must be built for anything that opens notes; the owner's laptop is too small for that, so build, test and render on GitHub Actions (the owner asked, 23 December 2026). CI's release job gives a phone build.

## Moments

Built, and accepted by the owner on a phone:
1. **Hold a dock item, slide, let go.** Notes: four to pick up again. To-dos: the next ones, and letting go on one ticks it without opening a note (Undo follows). Search: recent words. Create: template, drawing, checklist, note. A tap makes a plain note at once. Tuned in `PeekNavState`.
2. **Hold and slide a line** (Sheaf's own). The typing row's arrows move the line the caret is in, a step per row's height, so the thumb stays by the keyboard. The handle in the margin is a pill a thumb can hit: drag to move, tap for move, duplicate and delete. It only takes a finger that sets off up or down, so a swipe from the edge that starts on it is still Android's Back. (It used to keep Back off its bit of the edge; the owner felt that as a buzz on the way out of a note, 23 December 2026.)
3. **Slide along the week** in the drawer.

On trial, off until turned on in the settings' Experimental page; only the map is on from the start. Decide each by 31 January 2027: keep it for everyone or take it out. Liquid glass has no date: only the owner takes it out of here.
- **Liquid glass** (`LiquidGlass`): what floats over a page is glass, over notes that stay paper. The owner doesn't like it yet. See its decisions above. *Question: after a week, is it still a pleasure and as easy to read in the sun, and does the list scroll as smoothly as without it?*
- **Paint the checkboxes** (`PaintTicks`): rest on a box, slide along the others, and they all take the state the first one got; one tick of haptic each, one undo for all. Nothing changes until the finger lifts. A finger that moves at once is scrolling: it has to rest 90 ms on the box first. Works in a note and in To-dos. *Question: does ticking by sliding ever happen when you meant to scroll?*
- **Colour from the picture** (`ColorFromPicture`): the first picture put into a note without a colour lends it one. *Question: does it feel like the note dressing itself, or like something changed without asking?*
- **Map** (`NoteMap`): every note as a sheet of paper on the island of its folder. On for everyone, with its place in the dock, since the owner asked for it on 30 December 2026; its switch stays, and whoever had chosen their trials before keeps what they chose. *Question: after a week, do you open it to find a note or to see what goes with it, or only to look? And does a pinch on the list ever open it when you didn't mean to?*
  - The idea is one movement: zoom out of a note or the list and there is the map, zoom into a sheet and there is the note. The dock's place opens it and closes it. Back takes away what lies over it, then lets go of the chosen note, then closes it. A note opened from it comes back to the same place, zoom and card.
  - A map is only one while its places hold. Where each sheet lies is kept on the device (`map_places`), a new note finds room beside its own, and nothing is ever shaken into place in sight.
  - Paper on islands, and never points on lines: names stand on the sheets themselves at every zoom, a few for each island from afar. Blind reviewers couldn't read the first version, whose names came only when near.
  - A chosen note gathers what it goes with into sight, and its cards say why, with the sentence that holds the link. A swipe goes round them, and all of them stay in sight meanwhile, the others thinner: a card that says "1 of 5" beside three names was not believed. A note alone has the others of its island behind it.
  - What it suggests is found on the device by plain rules (`map.rs`), few and sure rather than many: a title said in another note, or rare words that one of the two is about. A title that everyone says, and notes of one numbered series, are left out. Each can be turned down for good (`map_apart`).
  - Two notes someone knows belong together are linked by hand: "Link to…" on a card, then a tap on the other, which may be searched for first. The link is made at once, says where it went and can be undone; nothing asks beforehand. Both blind reviewers who tried to join two notes of their own choice failed without it. While the other is searched for, a strip over the search still says what the next tap does.
  - A sheet held and carried to another island changes its note's folder, with Undo. A chosen note's card has a button for the same on every width and with the largest letters, and the sheet an action for a screen reader.
  - The notes in no folder are one land. In it, neighbourhoods form around hashtags and well-linked notes, and the rest by the quarter it was written in, counted from the oldest so that they never shift. See "No folder" above.
  - In the code a note is its id and never its number: the map is numbered by when notes were last changed, so a save or a sync changes every number under a finger that is already down.
  - A chosen note's card has a ✕. Back lets go of it too, but two blind reviewers looked for a way to close it and saw none.
  - One Back that closed it whatever was chosen was tried, and the owner turned it round on 28 December 2026.
  - Rejected: a live physics layout, and a dark sky of dots.

Next, best first:
1. **Hold Back in a note** to see the notes you came through, and slide to one. Sheaf has links between notes, so the trail is real.
2. **Times on demand:** pull the list sideways to see when each note changed; it springs back. Check it against row swipes.

## Proposed, not built

From looking at June, Apple Notes, Samsung Notes, Obsidian and Notion; each needs the owner's yes:
- **A quick tile**: capture without opening the app.
- **The words of a recording** written out on the device, so they are found by search.
- **Going back to an earlier version** of a note. The update log already holds it.
- **Clearing out remote files** no note uses.
- **Pen writes at once** over a note, without entering the mode, on devices with a stylus.

## Wanted later: what others have and Sheaf doesn't

The owner wants these built one day (28 December 2026), from comparing Sheaf with Notion, Samsung Notes, Apple Notes and Obsidian. No order is settled yet. Take one off when it ships.

- From Notion:
  - **Due dates** for to-dos.
  - **Working on a note together** with others.
- From Samsung Notes and Apple Notes:
  - **Selecting handwriting** with the pen (a lasso). Choosing one shape or mark at a time is there already.
  - **A ruler** for drawing.
  - **Handwriting into text.**
  - **Scanning a page** into a note.
  - **Finding notes by the words in their pictures.**
  - **Export to Word** (Samsung Notes only).
- From Obsidian:
  - **One note as a `.md` file.** Today Markdown leaves in a backup, as copied text or by dragging.
