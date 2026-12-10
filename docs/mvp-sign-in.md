# MVP step 3: Google Sign-In

Branch `feature/google-sign-in` (stacked on `feature/mvp-live-info`). Design:
`silver-sentinel-specs/Design/auth/google-sign-in.md`. API route: `POST /api/auth/google`
(`silver-sentinel-api`, branch `feature/google-sign-in`).

## What is built

- Account tab (only when the app supplies an account page), signed out / signed in / suspended /
  deletion pending, privacy notice (version `2026-11-30`) with accept, sign out, delete account
  with confirmation.
- Google ID token through Credential Manager. Silent attempt at launch; button for the full sheet.
- The API session token lives in memory only. If it expires, one silent sign-in and one retry.
- `-Psentri.googleWebClientId=...` sets the web client id (empty: "Sign-in is not set up").

## Verified

| Check | Result |
|---|---|
| API tests (faked Google check) | 242 passed |
| Android unit tests | 59 passed |
| Instrumented tests, API 26 emulator | 38 of 38 |
| Instrumented tests, Infinix X6837 (Android 13) | 38 of 38 |
| Debug and release build, lint | OK |
| Phone: Account tab, and no client id gives the "not set up" message | Seen |
| **Real Google sign-in on the Infinix X6837 against the deployed API (AC-35)** | **Worked, 2026-12-09** |

## Not verified

- Sign out and sign in again, the silent sign-in after closing the app, and the account row in
  the database were not recorded separately.
- API 36, TalkBack, contrast.
- `googleid` is pinned to 1.2.0: 1.2.1 needs a newer Kotlin than this project uses.

## Found on the first real sign-in

The API first refused real tokens with `UNAUTHENTICATED`. Cause: decision D6 limited a token's
age to 5 minutes, but Google Play services gives the app the same cached token for up to an hour
(seen: 55 minutes old). The API now relies on Google's own expiry (API PR "Accept cached Google
tokens"; D6 updated in the specs).

## Setup only the team can do

1. Google Cloud: project, OAuth consent screen, a **Web application** client (its id is the server
   audience) and an **Android** client (package `com.dasaka.sentri` + SHA-1 of the signing key;
   debug key now, release key after Milestone 5).
2. Vercel: set `GOOGLE_CLIENT_ID` to the web client id.
3. Build with `-Psentri.googleWebClientId=<web client id>`.
4. Update the web Privacy Policy and data inventory (Google sign-in moves from planned to live).
