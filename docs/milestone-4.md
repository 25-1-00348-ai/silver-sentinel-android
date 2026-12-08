# Milestone 4: quality control

**Date:** 2026-12-08. **Branch:** `feature/quality-control`. **Device:** Infinix X6837,
Android 13 (API 33).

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

Before evidence: defects 1 to 3 failed in `BadReplyTest` on the device; defect 4 was reproduced
on the device with `am kill`. Defect 5 was not run before the fix.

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

## Results after the fixes

| Check | Result |
|---|---|
| `assembleDebug`, `lintDebug` | Passed |
| Unit tests | 26 passed |
| `connectedDebugAndroidTest` | 20 passed on Android 13 |

`NetworkTest` is an integration test of the real HTTP code against a server on the computer.
The live API was only read (health and the empty route list).

## Not done

1. **Minimum API 26 and target API 36:** no emulator image is installed.
2. Real small and large devices or emulators; only the layout size was imitated.
3. Rotation was not tried by hand.
4. API repository tests: its Python packages are not installed on this computer.
5. The journey with live data.
6. TalkBack and color contrast.

## Remaining risks

- A server that sends data very slowly, but steadily, has no overall time limit.
- Pages are fetched by offset, so a record can be missed if data changes between requests.
- Upgrade behavior only covers an app with no stored data. `versionCode` is still 1.
- `allowBackup` is still on (F-22).
