# Milestone 3: application development

**Date:** 2026-12-08. **Branch:** `feature/fares-and-schedules`.

## Journey

From a clean launch, a guest searches for a route, views its stops and departure times, then
picks two stops to see the fare. **Outcome:** the regular and discounted fare for that trip.

It covers part of AC-10, AC-11 (route search only) and AC-13 in
`silver-sentinel-specs/Development/handoff/android-acceptance.md`.

## Screens and states

| Screen or section | Loading | Empty | Failed and retry | Invalid input |
|---|---|---|---|---|
| Route list with search | Yes | No routes; no match (clear search) | Yes | Search trimmed and limited to 100 characters |
| Stops | Yes | Yes | Yes | |
| Departures, by day | Yes | Yes | Yes | |
| Fare | Yes | No fare for the trip | Yes | Same stop twice; wrong direction |

State holder: `BrowseViewModel` (`BrowseState`, `BrowseActions`). UI: `BrowseScreen.kt`,
`RouteDetail.kt`, `StateBlocks.kt`.

## Rules (`ui/browse/TripRules.kt`)

- The day starts as today in Asia/Manila; holidays are not detected, so the rider can change it.
- Only departures from the start of the route are shown (`stop_uuid` null or the first stop),
  after the stops load,
  earliest first, on a 12-hour clock.
- A fare needs two different stops in route order. It matches both stops exactly.
- One fare per bus type; a missing discounted amount says "not listed".

## Data functions and endpoints

All are guest `GET` requests that follow `next_cursor`. No API or database change.

| Function | Endpoint |
|---|---|
| `routes(query)` | `/api/routes`, with `q` when searching |
| `stops(route)` | `/api/routes/{route}/stops` |
| `departures(route, dayType)` | `/api/routes/{route}/schedules?day_type=` and `/api/bus-types` |
| `fares(route)` | `/api/routes/{route}/fares` and `/api/bus-types` |

## Accessibility

Section headings are marked as headings, the loading spinner has a label, the fare result is a
polite live region, buttons use Material minimum touch sizes, day chips wrap, and each screen
scrolls. `BrowseStatesTest` checks the loading label, 48 dp touch height, a heading, the live
region, and that the fare is reachable at 200% text. **Not checked by hand with TalkBack, and
the layout at 200% text has not been looked at. Color contrast is not measured.**

## Tests and evidence

| Check | Result |
|---|---|
| `assembleDebug`, `testDebugUnitTest`, `compileDebugAndroidTestKotlin`, `lintDebug` | Passed |
| Unit tests | 19 passed: rules 6, repository 7, view model 5, example 1 |
| Lint | No errors; newer-version and unused-color warnings only |
| `connectedDebugAndroidTest` on Infinix X6837, Android 13 (2026-12-08) | 14 passed: 3 in `BrowseScreenTest`, 10 in `BrowseStatesTest`, 1 example |
| Loading, empty, failed and retry states on screen | Passed in `BrowseStatesTest` (retry tried on the route list and the fare) |
| Primary outcome (`searchingARouteLeadsToItsDeparturesAndFare`, fake data) | Passed |
| Journey by hand against the live API | **Not run**: the database has no routes |

## Unresolved

1. Run the screen tests on API 26 and API 36 (AC-02); only Android 13 has been tried.
2. The deployed database has no routes, so the journey cannot be seen against the live API.
3. Fares are the listed baseline only. Which fare to show when rider reports differ is open
   (F-25); `/live` is not read.
4. Search by stop is not built (F-14).
5. Departures at stops other than the start are not shown.
6. No holiday calendar (F-16).
7. No offline cache; the application ID is unconfirmed.
8. New text is English only.
