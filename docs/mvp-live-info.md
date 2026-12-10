# MVP step 2: live arrivals and occupancy

Branch `feature/mvp-live-info`, cut from `feature/mvp-ui`. Spec basis:
`Analysis/business-logic-v1.1.md` (MVP feature 2) and acceptance criteria AC-20 to AC-22 in
`Development/handoff/android-acceptance.md`.

## What changed

| Area | Change |
|---|---|
| Route page | New **Live** tab, the first and the default tab |
| Each entry | What was reported, the stop, the bus type, "Reported N min ago", **Verified** or **Unconfirmed**, and **Stale** with a pointer to the Times tab |
| Order | Fresh entries first, newest first; stale entries last |
| Refresh | Every 45 s while the Live tab is open and the app is in the foreground; stops in the background |
| Failed refresh | Keeps the entries on screen; a deliberate reload shows the failure |
| Demo data | One direction has three reports (one stale); the other has none, to show the empty page |

## Data function and endpoint

`TransitRepository.live(routeUuid)` reads `GET /api/routes/{route}/live`, following every page. The
code in `silver-sentinel-api/sentinel/catalog.py` is the source of truth for the fields
(`arrival_status`, `occupancy_level`, `status`, `stale`, `age_seconds`), not the `values` field the
API README lists (finding F-24). A value that does not match its report type is treated as an
unreadable reply. Fare entries are not shown on this page.

## New business rules, with tests

| Rule | Test |
|---|---|
| `ageOf`: just now, minutes, hours, days | `TripRulesTest` |
| Live entries: fresh first, fares skipped, unknown value rejected | `ApiTransitRepositoryTest` |
| A failed refresh keeps what is on screen | `BrowseViewModelTest` |
| Entries show age, status and stale | `BrowseScreenTest` |
| Refresh on a timer, none in the background | `BrowseScreenTest` |
| Empty and failed pages can be reloaded | `BrowseStatesTest` |

## Evidence (2026-12-09)

| Check | Result |
|---|---|
| `assembleDebug`, lint, `assembleRelease` | Passed |
| Unit tests | Passed |
| `connectedDebugAndroidTest`, API 26 emulator | 27 of 27 passed |
| `connectedDebugAndroidTest`, Infinix X6837, Android 13 | 27 of 27 passed |
| Live tab seen on the phone | Yes |

## Not done

- Never seen with real reports: the live database has none, and nothing can create them until
  reporting and sign-in exist.
- Not run on an API 36 device or emulator. TalkBack and contrast not checked.
- Fare entries (and the F-25 decision on which fare to show) are not on this page.
- Offline cache of the last viewed data (AC-23) is not built.
