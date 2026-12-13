# MVP step 5: submit reports, favorites, flag, offline cache and localization

Branch `feature/ui-ux-mvp`. Spec basis: `silver-sentinel-specs/Analysis/business-logic-v1.1.md`,
`Design/api/README.md`, `Design/UI/UX/app-framework.md`, `Design/UI/UX/ui-ux-decisions.md`
(`U1`–`U10`), `Design/UI/UX/localization-strings.md`, and `Development/handoff/android-acceptance.md`
(`AC-23`, `AC-31`, `AC-40`–`AC-46`, `AC-50`–`AC-52`).

## What is built

| Area | Change |
|---|---|
| Submit report (`ui/report/`) | Single-screen fixed-button form (zero free text) for Arrival, Occupancy, and Fare. Required bus type immediately after the pre-filled route, plus a **Report a fare** shortcut on the Fare tab that pre-fills the chosen trip. Single-shot location check (`LocationSource`) with 1-tap stop-list fallback ("Location not verified"), 5-minute offline queue reusing the minted report UUID (`queued_seconds`), and full API `opCode` error feedback |
| Saved favorites (`ui/favorites/`) | Saved tab in the bottom bar and bookmark toggles on route detail and stop rows, backed by `/api/me/favorites` (`GET`, `POST`, `DELETE`) |
| Live responses, pull-to-refresh & half-window prompt | Added **Flag** (`kind: "flag"`) alongside **Still true** and **Wrong**, pull-to-refresh (`PullToRefreshBox`) on Home and the Live tab, and the inline **"Still true?"** prompt once an arrival exceeds 15 min or an occupancy report exceeds 7.5 min |
| Offline catalog cache (`data/TransitCache.kt`) | Caches public routes, stops, schedules and fares in the app cache directory (never tokens, accounts or coordinates) and displays **"Offline — last updated …"** when serving cached data |
| Trilingual UI (`en` / `fil` / `ceb`) & Theme switcher | Complete 1:1 translations in `values/`, `values-b+fil/`, and `values-b+ceb/`, runtime language switcher synced with `PATCH /api/me`, in-app `System` / `Light` / `Dark` theme selector on the Account tab, and `bundle.language.enableSplit = false` so all three locales ship in App Bundles |
| Compose previews (`ui/theme/Previews.kt`) | Light and dark previews for Home, Live tab, Submit report, Saved favorites, and Account |

## Demo mode

- `DemoTransitRepository` exposes `Ordinary` and `Air-conditioned` bus types and includes one
  aged arrival entry (`16 min`) so the half-window "Still true?" prompt can be tried locally.
- `DemoAccountRepository` and `DemoIdTokenSource` (in `src/debug` only) offer a **Try demo
  account** button when no Google Web Client ID is configured, keeping the demo profile, consent,
  responses, reports and favorites in memory so every screen can be tried on a phone; `src/release`
  always uses real Google Sign-In and the API.

## Verified

| Check | Result |
|---|---|
| Unit tests (`testDebugUnitTest`) | 89 of 89 passed (68 existing + 21 new) |
| Instrumented UI tests on Xiaomi 24129PN74G (Android 17) | `ReportScreenTest` (4/4), `FavoritesAndLocaleScreenTest` (4/4), `AccountScreenTest` (9/9), `BadReplyTest` (4/4), `ScreenSizeTest` (3/3), `ExampleInstrumentedTest` (1/1) passed (USB connection dropped mid-run on longer batches; `ReportingTest` and `BrowseScreenTest` observed passing on partial runs) |
| Live launch on Xiaomi 24129PN74G | Cold start 488 ms, 0 runtime errors; Home, edge-to-edge bars, and bottom nav verified visually |
| `assembleDebug`, `assembleRelease`, `lintDebug` | Passed (0 errors, 0 `MissingTranslation` warnings) |
| No `/api/moderation/*` or `/api/admin/*` routes called (`AC-55`) | Verified by code review |

Found while testing on the phone: when GPS failed on the Submit Report screen, both `SendStatusBanner` and the bottom action area rendered a `"Submit using stop list"` button. Fixed so `SendStatusBanner` owns the recovery actions without duplicating the bottom buttons.

## Not verified yet

- Uninterrupted full-suite `connectedDebugAndroidTest` run on API 26 and API 36 emulators (USB cable intermittently disconnected during long runs on the physical phone).
- End-to-end submission against the live deployed API with seeded routes and real Google sign-in.
- Native Filipino/Bisaya copy review, TalkBack walkthrough, and timed 15 s usability runs (`AC-47`).
