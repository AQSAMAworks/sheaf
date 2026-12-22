# Platforms

No component library contains these moments. Libraries supply buttons, sheets, springs and gesture recognisers; the moments are the app's own components on top. Take one strong base per stack, own the signatures, and add a dependency only when it does something the platform can't.

Read the project's version files before relying on a version named here (read 22 December 2026).

## Compose, on Android or multiplatform

- **Base:** Material 3 Expressive. It went stable in `material3` 1.5.0 (December 2026), which compiles against SDK 37.1. It gives motion schemes, button groups, split buttons, floating toolbars and shape morphing.
- **Signatures from the platform:** `awaitEachGesture` for one finger crossing several targets, `Animatable` for anything a finger holds, `SharedTransitionLayout` for a row growing into its page, `LookaheadScope` with `animateBounds` for a moving pill, `GraphicsLayer` to lift a picture of an item, `PredictiveBackHandler` for Back that follows the finger.
- **Bar that reads a slide:** the container takes the pointer in `PointerEventPass.Initial` and hit-tests its items by layout bounds. The items keep `combinedClickable`, so keyboards and screen readers still work.
- **Blur:** `Modifier.blur` works from Android 12 on; below it, dim only. `haze` (Apache-2.0) is worth adding only for a bar whose background blurs live content while scrolling. Its own docs put progressive blur at about 25% extra cost on Android 13 and double on 12; a gradient mask is nearly free.
- **Reference code:** June, GPL-3.0, for apps under a compatible licence. Read how it does connected rows, the nav pill and gated haptics.
- **Sharing between Compose apps:** copy the source, shadcn style, and let each app own its copy. The gesture and motion are the same file; colours, shapes and text styles come in as parameters. A published library would tie apps on different Compose versions together for little gain.
- **Tests:** gesture rules as plain unit tests; then real pointer events with the Compose test rule, moving `mainClock` for the hold.

## Expo

- **Base:** the app's own kit, with Reanimated 4, Gesture Handler 3 and expo-haptics. The patterns here need nothing more.
- **The tab bar can be the obstacle.** Expo Router's `NativeTabs` types expose only `tabPress`: no hold, no slide. A bar that peeks or scrubs must be drawn by the app. That gives up the system bar's look and automatic behaviour, so it is the owner's choice; prototype it before proposing the swap.
- **Gestures:** a pan and a long press combined with `useSimultaneousGestures` or `useCompetingGestures`, driving shared values. Call back to JS only when the target changes, so haptics and state don't run on every frame.
- **Menus:** the native `Menu` can't be slid onto from the hold or restyled. Keep it for ordinary overflow menus.
- **Where web is the same codebase,** every moment needs its `.web.tsx` answer: hover, right click or a visible button. A web harness proves layout, both languages and accessibility; it can't prove touch, haptics or frame rate.

## The touch page used for trying

One HTML file, Pointer Events, `touch-action: none` on the gesture area, transforms and opacity only. Springs written out as stiffness and damping, so the numbers carry over to Compose and Reanimated. `navigator.vibrate` may be blocked inside an artifact and feels nothing like Android's haptics, so never tune haptics there. Synthetic content only.
