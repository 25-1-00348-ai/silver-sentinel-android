# Milestone 2: project foundation

**Date:** 2026-12-08. **Branch:** `feature/guest-browsing`.

## Journey

Guest browsing: open the app, see the routes, tap a route, see its stops in order. No sign-in.

## Versions

| Item | Value |
|---|---|
| Application ID and namespace | `com.dasaka.sentri` (unchanged) |
| versionCode, versionName | 1, "1.0.0" |
| minSdk, targetSdk, compileSdk | 26, 36, 36.1 |
| JDK | Oracle 25.0.5.1 (`JAVA_HOME`); Java 11 bytecode |
| AGP, Gradle, Kotlin | 9.1.1, 9.3.1, 2.2.10 |
| Compose BOM, core-ktx | 2026.06.01, 1.17.0 |

## What was implemented

| Kind | Items |
|---|---|
| Screens | `BrowseScreen`: route list and stop list, each with loading, empty, failed and retry |
| State holder | `BrowseViewModel` (`BrowseState`, `Loadable`) |
| Data functions | `TransitRepository.routes()`, `TransitRepository.stops(routeUuid)` |
| Endpoints | `GET /api/routes`, `GET /api/routes/{route}/stops`; every page is followed |
| Configuration | `BuildConfig.API_BASE_URL`, override with `-Psentri.apiBaseUrl=...` |
| Permission | `INTERNET` |

New dependencies: `lifecycle-viewmodel-ktx` 2.9.4; for tests only, `kotlinx-coroutines-test` 1.9.0
and `org.json` 20240303. HTTP and JSON use what Android already has.

## Build and test

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug
./gradlew connectedDebugAndroidTest   # needs a device or emulator
```

| Check | Result |
|---|---|
| `assembleDebug`, `testDebugUnitTest` (7 tests), `lintDebug` | Passed |
| `compileDebugAndroidTestKotlin` | Passed |
| `BrowseScreenTest` and other instrumented tests | Not run |
| App run on Infinix X6837 (Android 13), 2026-12-08 | Passed: installs, opens and shows the empty route list |
| Route to stops with real data on a device | Not run: no route data |

Evidence: two screenshots held by Francois-Beltran, not in the repository (the earlier
"Hello World!" screen and this milestone's route screen).

Lint warns that newer library versions exist and that two template colors are unused.

## Assumptions

- Guest browsing is the selected journey.
- `compileSdk` stays 36.1; the milestone template shows 36.

## Drift

- Gradle's daemon toolchain file asks for Java 25 without naming Oracle.
- The API reference says no client uses the API; this app now does.

## Risks

- The deployed database has no routes, so the app shows "No routes yet." until data is loaded.
- The web privacy and policy pages must be reviewed: the app now connects to the API host.
- Nothing is cached, so the app needs a connection (offline use is a later requirement).
- The chosen route is lost if Android ends the app process in the background.
- Labels are English only.

## Unresolved decisions

- Application ID confirmation.
- Whether and when to load the dummy route data.
- Search by route or stop, schedules and fares: which milestone.
