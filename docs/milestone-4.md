# Milestone 4: quality control

**Date:** 2026-12-08 to 2026-12-09. **Branch:** `feature/quality-control`. **Devices:** Infinix
X6837 (Android 13); emulators `Small_API_26` (720x1280, Android 8.0) and `Medium_Tablet`
(2560x1600, Android 16, API 36).

## Existing checks, before any change

`assembleDebug`, `testDebugUnitTest` (19), `lintDebug` and `connectedDebugAndroidTest` (14)
passed.

## Defects found and fixed

| # | Before | Cause | After | Regression test |
|---|---|---|---|---|
| 1 | The app crashed: `Key "r1" was already used` | A list repeating a record gave two rows the same key | Listed once | `aRepeatedRouteIsListedOnce`, `keepsARecordThatAppearsOnTwoPagesOnce` |
| 2 | A null name was accepted instead of rejected | Android's `getString` returns the text "null" | Treated as an unreadable reply | `aMissingNameIsNotShownAsTheWordNull` |
| 3 | A web page or broken reply said "Cannot reach the server" | Every failure was handled as a connection problem | "The server sent an unexpected reply" | `aWebPageInsteadOfDataIsNotCalledAConnectionProblem` |
| 4 | After Android ended the app in the background, the search was gone | State was held in memory only | Search, route, day and chosen stops are restored | `theRidersPlaceSurvivesTheAppBeingEnded` |
| 5 | A repeated `next_cursor` would page forever (found by reading the code) | No loop check | Fails as an unreadable reply | `stopsWhenTheServerRepeatsACursor` |
| 6 | At 200% text on the small phone, "Search routes" wrapped and was cut off | The field shared its row with the button | Button sits below a full-width field | `theSearchLabelStaysOnOneLineWithLargeText` |

Before evidence: defects 1 to 3 failed in `BadReplyTest` on the device; defect 4 was reproduced
on the device with `am kill`. Defect 5 was not run before the fix. Defect 6 was seen in an API 26
screenshot and its test failed there (2 lines) before the fix.

## Conditions tested

| Condition | How | Result |
|---|---|---|
| Unavailable network | Device build pointed at an unreachable address; unit test with a closed port | Offline message with retry |
| Slow responses | Local server that never answers (500 ms timeout in the test; 15 s in the app); an old slow search finishing late | Times out; old answer ignored |
| Unauthorized requests | Local server returning 401; canned reply on the device | Server message with retry |
| Malformed responses | `BadReplyTest` and unit tests | Defects 1, 2, 3 and 5 |
| Empty data | `BrowseStatesTest`; live API, which has no routes | Messages shown |
| Denied permissions | Manifest review | Only `INTERNET`, which a rider is not asked for; nothing to deny |
| Lifecycle recreation | `am kill` on the device; unit test | Restored |
| Upgrade | Installed the previous `main` build, then this one over it | Installed and opened; no crash logged |
| Small and large screens | Forced layout sizes 320x480 dp and 800x1280 dp | Fare reachable |
| Physical device | Infinix X6837 | Tests passed |

## Emulators

| Check | API 26 small phone | API 36 tablet |
|---|---|---|
| `connectedDebugAndroidTest` (21) | Passed | Passed |
| Rotation with a search showing | Kept | Kept |
| Process killed in the background | Restored | Restored |
| Unreachable server | Offline message | Offline message |
| 200% text, first screen | Defect 6; fixed and seen | Screenshot taken before the keyboard closed; no clipping seen |

Hands-on checks cover the first screen only, because the live database has no routes. API 26 ran
them partly before the defect 6 fix.

**One unexplained crash (API 26):** the app closed once at launch with `SIGABRT` in the system
graphics library (`libhwui`, "GL errors"), with no app code in the trace. It did not recur in
seven more launches. The emulator's graphics is the likely cause; this is not proven.

Test setup notes: the emulator screen must be awake, or every screen test reports "No compose
hierarchies". Turning Wi-Fi off had no effect on the API 26 emulator. The tablet needed
`-gpu swiftshader_indirect` for usable screenshots, after one emulator crash.

## Results after the fixes

| Check | Result |
|---|---|
| `assembleDebug`, `lintDebug` | Passed |
| Unit tests | 26 passed |
| `connectedDebugAndroidTest` | 21 passed on API 26 and API 36; 20 passed on Android 13 (before defect 6) |

`NetworkTest` is an integration test of the real HTTP code against a server on the computer.
The live API was only read (health and the empty route list).

## Not done

1. The defect 6 fix has not run on the Android 13 phone.
2. Upgrade was tested on the phone only.
3. Route screens at real small and large sizes by eye (no live data).
4. API repository tests: its Python packages are not installed on this computer.
5. The journey with live data.
6. TalkBack and color contrast.

## Remaining risks

- A server that sends data very slowly, but steadily, has no overall time limit.
- Pages are fetched by offset, so a record can be missed if data changes between requests.
- Upgrade behavior only covers an app with no stored data. `versionCode` is still 1.
- `allowBackup` is still on (F-22).
