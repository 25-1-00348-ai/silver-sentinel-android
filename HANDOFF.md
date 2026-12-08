# silver-sentinel-android handoff

**As of:** 2026-12-08, branch `feature/project-foundation`.
The cross-repository audit is in
`../silver-sentinel-specs/Development/handoff/`.

## State

One placeholder screen in Jetpack Compose. No networking, storage, sign-in, location or reporting.

| Item | Value |
|---|---|
| Application ID | `com.dasaka.sentri` (unconfirmed); app name "Sentri" (confirmed) |
| SDK | `minSdk` 26, `targetSdk` 36, `compileSdk` 36.1 |
| Build | AGP 9.1.1, Gradle 9.3.1, Kotlin 2.2.10, Compose BOM 2026.06.01 |
| UI | `MainActivity.kt`, `ui/theme/Theme.kt` |
| Checked | `assembleDebug`, `testDebugUnitTest`, `compileDebugAndroidTestKotlin`, `lintDebug` passed |
| Not checked | Running on a device or emulator; release build; clean clone |

## Build

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug
./gradlew connectedDebugAndroidTest   # needs a device or emulator
```

Needs the Android SDK (`sdk.dir` in `local.properties`) and a JDK.

## Version constraints

- `kotlin` in `libs.versions.toml` must equal the Kotlin bundled with AGP.
- Compose BOM 2026.08.00 and later require `compileSdk` 37.
- `core-ktx` is held at 1.17.0; 1.19.0 was replaced on this branch.

## Compose migration (2026-12-08)

- `AppCompatActivity` and the XML layout became `ComponentActivity` with `setContent`.
- Removed AppCompat, Material Components and ConstraintLayout.
- XML themes now only style the window; screen colors are in `Theme.kt`, taken from the design
  system. Change them together with `tokens.css` and `design-system.md`.
- Added `PlaceholderScreenTest.kt` (compiles; not yet run).

## Before the next milestone

1. Review and merge the pull request for this branch.
2. Run the instrumented tests.
3. Confirm the application ID (the app name is Sentri).
4. Add `INTERNET` and location permissions only with the features that use them.
5. Restrict backup before storing tokens or data (F-22).

Pass conditions: `../silver-sentinel-specs/Development/handoff/android-acceptance.md`.
API contract: `../silver-sentinel-specs/Design/api/README.md`.
