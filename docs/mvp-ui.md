# MVP step 1: app shell and demo data

Branch `feature/mvp-ui`. Spec basis: `silver-sentinel-specs/Analysis/business-logic-v1.1.md`, MVP
feature 1 (browse routes, stops, schedules and fares) and the design tokens in
`Design/UI/UX/design-system.md`.

## What changed

| Area | Change |
|---|---|
| Home | Heading, search, and a card for each route. Bottom bar: Home and About |
| Route | Three tabs: Times, Fare, Stops. Times shows the next scheduled departure for today |
| About | What the app does, that times and fares are listed schedules, and what is not available yet |
| Theme | Every color role uses the design-system tokens; no default purple |
| Demo data | Debug builds use built-in demo routes, stops, times and fares, with a red notice on every page |

## Demo data

- Debug builds use demo data by default. `-Psentri.demoData=false` uses the live API instead.
- Release builds cannot contain it: `DemoTransitRepository` and the switch live in `src/debug`;
  `src/release` always uses the API.
- The data mirrors `silver-sentinel-specs/Development/seed/dummy-routes.sql`. Nothing is loaded
  into the live database.

## New business rule

`nextDeparture`: the first listed departure at or after the current minute, in Manila time.
It is shown only when the chosen day type is today's. Unit test: `TripRulesTest`.

## Evidence (2026-12-09)

| Check | Result |
|---|---|
| `assembleDebug testDebugUnitTest lintDebug` | Passed; 30 unit tests |
| `connectedDebugAndroidTest` on API 26 emulator | 23 of 23 passed |
| `connectedDebugAndroidTest` on Infinix X6837, Android 13 | 23 of 23 passed |
| Screens seen on the phone | Home, Times, Stops, Fare |

Found while testing: the "Fare" tab and the "Fare" heading had the same text, which made a tap
ambiguous. The heading is now "Check a fare".

## Not done

- Not run on the API 36 tablet emulator, TalkBack not checked, contrast not measured.
- No live arrivals, sign-in, favorites or reporting yet (MVP steps 2 to 4).
- Release build with this branch not built.
