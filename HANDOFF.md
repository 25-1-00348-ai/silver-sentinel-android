# silver-sentinel-android handoff

**As of:** 2026-12-08, branch `feature/fares-and-schedules`. Details: `docs/milestone-3.md`.
The cross-repository audit is in
`../silver-sentinel-specs/Development/handoff/`.

## State

Guest route search, stops, departures and fares from the API. No storage, sign-in, location or reporting.

| Item | Value |
|---|---|
| Application ID | `com.dasaka.sentri` (unconfirmed); app name "Sentri" (confirmed) |
| SDK | `minSdk` 26, `targetSdk` 36, `compileSdk` 36.1 |
| Build | AGP 9.1.1, Gradle 9.3.1, Kotlin 2.2.10, Compose BOM 2026.06.01 |
| UI | `MainActivity.kt`, `ui/browse/`, `ui/theme/Theme.kt`; data in `data/` |
| Checked | `assembleDebug`, `testDebugUnitTest`, `compileDebugAndroidTestKotlin`, `lintDebug` passed |
| Run on a device | Infinix X6837, Android 13: milestone 2 build opened and showed the empty route list (2026-12-08); 14 instrumented tests passed |
| Not checked | Any route with real data; API 26 and 36; TalkBack; large text by eye; release build; clean clone |

## Build

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug
./gradlew connectedDebugAndroidTest   # needs a device or emulator
```

Needs the Android SDK (`sdk.dir` in `local.properties`) and a JDK.

## Version constraints

- `kotlin` in `libs.versions.toml` must equal the Kotlin bundled with AGP.
- Compose BOM 2026.08.00 and later require `compileSdk` 37.
- `core-ktx` is held at 1.17.0; 1.19.0 needs `compileSdk` 37.

## Compose migration (2026-12-08)

- `AppCompatActivity` and the XML layout became `ComponentActivity` with `setContent`.
- Removed AppCompat, Material Components and ConstraintLayout.
- XML themes now only style the window; screen colors are in `Theme.kt`, taken from the design
  system. Change them together with `tokens.css` and `design-system.md`.
- The placeholder screen and its test were replaced by browsing in milestone 2.

## Before the next milestone

1. Run the instrumented tests on API 26 and 36 (they pass on Android 13).
2. Load route data (the deployed database has none).
3. Confirm the application ID.
4. Add location permission only with the feature that uses it.
5. Restrict backup before storing tokens or data (F-22).

Pass conditions: `../silver-sentinel-specs/Development/handoff/android-acceptance.md`.
API contract: `../silver-sentinel-specs/Design/api/README.md`.
