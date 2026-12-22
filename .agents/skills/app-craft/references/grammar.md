# Grammar

One behaviour across every app, one face per app. A hand that learned one already knows the next; the eye should never confuse them. Colour, type, shape, density, icon style and voice belong to the app's brief. What is below is shared.

## Finger

| The finger | Means |
| --- | --- |
| taps | do the obvious thing |
| holds | show me more, here, without leaving |
| slides while down | choose; the highlight follows |
| lets go on a choice | do it |
| lets go where it started | keep it open so I can tap |
| slides away and lets go | never mind |
| swipes a row | the one or two actions this row gets most, with undo |
| drags from the edge | Android's Back; never take it |

A hold means *more* everywhere except lists built for bulk work, where it selects. Pick one per list and don't mix them.

## Haptics, by meaning

| Name | When |
| --- | --- |
| tick | the highlight moved to another choice. Lightest; at most one per 35 ms |
| hold | a hold became something: a card opened, an item lifted |
| threshold | let go now and it happens. Fires again when crossing back |
| confirm | it happened |
| toggle on / off | a switch |
| reject | it can't be done |

Extend the app's existing helper instead of adding a second. Never on scroll, on page load, or for a plain navigation tap. One app setting turns them all off.

## Starting numbers

Tune from here; the value the owner accepts replaces it in the app's brief.

- Press feedback: within one frame, visibly smaller by about 50 ms.
- Hold: the platform's long-press timeout (400 to 500 ms). Resting while sliding uses the same time.
- Card entry: visible within 100 ms, settled by about 250 ms, growing out of what was held. Exit about 120 ms.
- Highlighted row: about 3 to 6% larger, past the card's inner padding so it shows around the fingertip.
- Surroundings: dim about a third while a card is open, half that while only sliding.
- Springs for anything a finger moves; fixed durations only for fades.

## Place

- Frequent actions live in the bottom third. The top holds identity and rare things.
- A menu opens beside what caused it, on the side that has room, never under the hand.
- Cards hold at most four recent things, then one action. More belongs on the screen itself.

## State shown, not stored

- A filter that is on changes its own button's look, and the choices stay open while results change behind them.
- Save, Reset and Clear appear only when there is something to save, reset or clear.
- The main button says what it will do on this tab.
- Constraints help: show the next possible step, explain a disabled one in place, prevent the mistake instead of reporting it.
