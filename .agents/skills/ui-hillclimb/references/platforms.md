# Platform profiles for `ui-hillclimb`

Starting points for a repo without its own `docs/design/hillclimb.md`.

## Web

- **Capture harness:** Playwright headless script (`1440×900` desktop + `390×844` mobile) against real dev/preview server with dense seeded data.
- **Required viewports & variants:** `1440×900`, `390×844`, dark/light, real translated RTL (`dir="rtl"` + `lang="ar"`), text-zoom/large font, modals/drawers/`⌘K`/errors.
- **Fast per-round checks:** Typecheck (`tsc`), linter, unit tests, automated horizontal-overflow check (`scrollWidth <= clientWidth`).
- **Release / minification check:** Production build (`vite build` / `next build`), bundle size sanity, strict CSP, no hard-coded preview origins in prod config.
- **Navigation & Back:** Real browser history entries (`pushState`, never `replaceState` for detail views); mobile Back closes modal/drawer before leaving route; single `<h1>`.
- **Input, IME & gestures:** `:focus-visible`, keyboard trap/restore on dialogs, `⌘K` shortcuts, touch targets `≥ 44px`.
- **Lifecycle & runtime:** Abort stale fetches, pin dialog/form targets across background refreshes, optimistic concurrency, uncertain-write recovery.
- **Security boundaries:** Auth/MFA, server-enforced authorization & RLS, strict CSP (self-hosted fonts), CORS allowlist via secrets.
- **Preview & delivery:** Isolated preview deploy (separate worker/domain, Access recommended, teardown steps documented).

## Android (Kotlin, Jetpack Compose, Material 3)

- **Capture harness:** Headless JVM Robolectric + Roborazzi (`:app:testDebugUnitTest --tests '*Screenshots*' -Proborazzi.record`), no local emulator required.
- **Required viewports & variants:** `360dp` smallest width + `411dp` typical phone (+ `840dp+` tablet if adaptive), dark/light, real `ar-ldrtl` locale qualifiers (not `LocalLayoutDirection` alone), `fontScale` `1.3f`/`2.0f`, IME-open / dock-expanded states.
- **Fast per-round checks:** `scripts/check_repository.py` (or equivalent), `:app:lintDebug`, JVM unit tests, `:app:compileDebugAndroidTestKotlin`. Run lint **every round**—it catches Compose bugs (`LocalContextGetResourceValueCall`) that compile misses.
- **Release / minification check:** Minified `assemblePreview` / `assembleRelease` (R8). **Invariant:** persisted/navigation keys and enums must use fixed string tags or `-keepclassmembers enum`, never `::class.simpleName` or unguarded `.name`.
- **Navigation & Back:** Priority stack: modal overlay → drawer → active selection → pushed screen → **natural system Back at root** (never trap users when a service owns background state).
- **Input, IME & gestures:** Audit gesture collisions (drawer swipe vs `SwipeToDismissBox` / horizontal scroll), never float FABs over active text/terminal cells, verify explicit IME show **and** hide (`hideSoftInputFromWindow`), preserve LTR for code/terminal/physical key docks in RTL, isolate mixed-direction technical strings (`ltr(...)`).
- **Lifecycle & runtime:** Survive rotation/recreation/locale change (`ViewModel` / `rememberSaveable`), launch durable work on `viewModelScope`/service scope (not `rememberCoroutineScope`), avoid off-vsync `delay(16L)` loops (use M3 indicators or lifecycle-aware vsync).
- **Security boundaries:** Exported components/providers, intent/URI validation (`http`/`https` only with user confirmation), private storage scoping, no secrets/binary streams in logs.
- **Preview & delivery:** CI Preview APK link + concise real-device checklist from the Behavior Matrix (IME, gestures, haptics, OEM background, performance remain unverified until phone-tested).
