# Patterns

From frame-by-frame study of four recordings made on 22 December 2026: Claude, the Claude build the owner calls Duet, June 2.4.0 and Antigravity. Timings are read from frames and are good to about 50 ms. The recordings and film strips exist only on the owner's laptop, in `~/1dev/Design`; they show personal content, so keep them off the network and out of repos.

June's source is public under GPL-3.0 (DenserMeerkat/june), so an app under a compatible licence can reuse its code with attribution. A closed app can take only the idea. The other three are closed; anything about how they were built is a guess.

## Moving around

**Hold a tab, see inside it** (Claude). Hold a bottom-bar item: a card grows from it with its last four things and one action. Press shrinks the pill at about 50 ms, the card shows at 450 to 500 ms and settles within 100. Letting go on a row opens it. Fits tabs that lead to collections people return to. Useless on a tab whose first screen already is the four recents.

**Slide along the bar** (Claude). The pill follows the finger from tab to tab, a label floats above the thumb, the page dims, and the tab you came from keeps a faint pill. Release goes, sliding off cancels. Lets a bar drop its text labels.

**The held item becomes the close button** (Duet). The whole screen blurs, the item turns into an X, and pills of recent items stack above it on that side. More dramatic than a card and holds richer rows, with status or thumbnail. Choose this or the card, never both in one app.

**The title that folds into status** (Duet). A big mark on the hub shrinks into a small pill in the top bar as you scroll, and the pill says "9 need you". The title stops being decoration and becomes the most useful line.

**Search moves to the thumb** (Claude). Opening search turns the bottom bar into filter, field and close, sitting on the keyboard.

**The button follows the place** (June, Claude, Antigravity). The same corner button changes its icon, colour or words with the tab or scope: "New chat", "New project", "New in Remote".

## Acting on a thing

**Lift** (Duet). Hold a message: it rises, the rest blurs from about 600 ms, quick reactions above, actions below, a word already selected so the finger can go on to select text. Fits things whose actions differ by item. Clashes with hold-to-select and hold-to-drag.

**Swipe with a point of no return** (Duet). Pull a message sideways to reply: a circle fills and turns to the accent exactly where letting go will act, with one threshold haptic. Pulling the whole list the other way shows every time stamp, and they leave when you let go. The second half is worth stealing alone: information that costs no space until asked for.

**Rows that answer the press** (June). Grouped rows share outer corners of 28dp and inner ones of 8dp with 2dp gaps, and the pressed row rounds itself fully on a soft spring.

## Choosing

**Filter in place** (Claude, Antigravity). The menu stays open while options toggle and the list reorders behind it. The button stays tinted while anything is filtered. The empty state names the filter and offers to clear it.

**Edit with the result above** (June). The lower half holds tabs of controls, the upper half is the live thing. Reset appears after the first change.

**A sheet with rooms** (Antigravity). A row in a sheet slides to its own page inside the same sheet, whose height animates, with a back chevron. Replaces a sheet on top of a sheet.

**Pictures of the choice** (Claude). Themes are chosen from tiny mock-ups of the app, not from names.

## Feeling alive

**Refresh with a character** (Antigravity). Pulling lifts the app's mark off; releasing launches it. One per app, on the gesture people repeat most.

**Colour taken from content** (June). An entry takes its palette from its own photo. The app stays neutral and the content brings the colour.

**A mode you can see** (Claude). Incognito gives the composer a dashed border and wakes a ghost. The state shows exactly where you are about to act.

**Progress where you are looking** (Antigravity). A long task reports its step on the composer, not in a separate screen.

## Traps seen when agents copy these

- Every card and button bounces, so nothing stands out. Spend motion on the moment.
- Blur everywhere: slow on mid-range phones, and it hides what the person was reading.
- A gesture nobody can discover, replacing a button everybody could see.
- A long-press menu that repeats the overflow menu. The hold should offer something better chosen: fewer, likelier, aware of the item.
- Four apps' signatures in one app. Two or three signatures give an app a character; ten give it none.
