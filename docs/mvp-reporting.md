# MVP step 4: "Still true" and "Wrong"

Branch `feature/mvp-reporting` (stacked on `feature/google-sign-in`). Uses
`POST /api/reports/{report}/responses` with `{"kind": "confirm"}` ("Still true") or
`{"kind": "dispute"}` ("Wrong"). No API change was needed.

## What is built

- Each live card with a report shows **Still true** and **Wrong**. Each button has a longer
  screen-reader label that names the card, for example "Still true: Seats available".
- Not signed in: the card says to sign in from the Account tab. Privacy notice not accepted:
  it says to accept it. Suspended or deleting accounts, and stale entries, show nothing.
- After a response the card shows "Thanks. You said this is ..." and the buttons go away.
- Reasons the server can give are shown in words: your own report, too old, you said the
  opposite, report gone, consent needed. Network and other server problems keep the buttons so
  the rider can try again.
- An expired session signs in silently once and retries; if Google will not, the rider is
  signed out with a message.
- What the rider said is kept in memory only and is lost when the app closes or on sign out.

## Verified

| Check | Result |
|---|---|
| Unit tests | 68 passed |
| Instrumented tests, API 26 emulator | 48 of 48 |
| Instrumented tests, Infinix X6837 (Android 13) | 48 of 48 |
| Debug and release build, lint | OK |

## Not verified

- Against the real API: sign-in is not deployed yet, and the database has no reports.
- In demo mode two sample entries have made-up report ids, so the buttons can be tried.
  Sign-in is still real; those answers stay in the app and nothing is sent.
- API 36, TalkBack, contrast.

## Not built

- Sending a **new** report (arrival, occupancy, fare). It needs the rider's location or a stop
  choice, a stop picker, rate-limit messages and a queue for poor signal.
- "Flag" (a third response kind), and showing a rider's earlier answer after the app restarts.
