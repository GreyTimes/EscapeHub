# Session Reconnection & State Recovery

## Summary

When the connection drops during a mission, the game now tells the player, keeps
retrying in the background, and restores the latest saved state from the backend as soon
as the connection returns. Answers are never sent again automatically, so an action that
already reached the backend cannot run twice. The backend stays the only source of truth.
No WebSocket, no new dependency and no backend change.

## How it works

    polling OK ──► connection lost ──► Reconnecting ──► (3 failures) Offline
                        │                   │                  │
                        │         retry 3s, 6s, 12s, 15s, 15s... (never stops)
                        │                   │                  │
                        └──────── first successful poll ◄──────┘
                                         │
                              Reconnected: full refresh
                    (map, current room, puzzles, contributions,
                     evidence journal, inventory, session status)

| Part | File | Role |
|---|---|---|
| Connection monitor | `services/connectionMonitor.js` | Shared connection state (`connected`, `reconnecting`, `offline`), failure count, retry delay, which errors count as a lost connection |
| Connection hook | `hooks/useConnectionStatus.js` | Lets any component read the connection state |
| Synchronization | `hooks/useSessionSync.js` | Polls the state, reports failures, retries with a growing delay, listens to the browser `online` / `offline` events, forces a full refresh after reconnecting |
| Banner | `components/ConnectionStatusBanner.jsx` | Shows the state to the player, with a **Retry now** button when offline |
| Game screen | `features/session/ActiveSession.jsx` | Shows the banner and reloads inventory and session status after reconnecting |
| Question puzzles | `features/puzzle/useRoomPuzzles.js` | Offline guard, unconfirmed answers, recovery of the room puzzles |
| Collaborative puzzles | `features/puzzle/CollaborativePuzzle.jsx` | Offline guard, unconfirmed contributions, restored assignment |
| Error banner | `components/GlobalErrorBanner.jsx` | Does not repeat network errors that the connection banner already shows |

## Detecting a lost connection

- Network errors and 5xx answers count as a lost connection. 401, 403, 404 and validation
  errors do not: they keep their normal handling.
- The first failed poll shows **Reconnecting**. After 3 failed polls, or when the browser
  reports `offline`, the banner shows **Offline**.
- The state poll is silent, so the global red error banner is not shown every 3 seconds
  while the network is down.

## Retry behaviour

- Normal polling: every 3 s.
- After a failure: 3 s, 6 s, 12 s, then every 15 s. Polling never stops, so repeated
  failures cannot leave the interface stuck.
- The browser `online` event and the **Retry now** button check immediately.
- Only one request runs at a time.

## Recovery after reconnecting

The first successful poll after a failure always counts as a change, even if the backend
version did not change. This refreshes:

- the map and the player's current room (from `currentNodeId` in the backend),
- the room puzzles, including a room panel that failed to load while offline,
- the collaborative contribution assigned to the player (`GET .../contribution` returns the
  same assignment, so it is restored and not created again),
- the evidence journal,
- the personal inventory,
- the session status, so a mission finished by teammates shows the results.

The selected room and anything the player typed are kept.

## Avoiding duplicate actions

Answers are never sent again automatically. When a submission fails because of the
connection, the player sees that the answer was not confirmed and the answer stays in the
field. After reconnecting, the puzzle is read again from the backend and compared with the
attempt count from before the submission:

| What the backend shows | Message |
|---|---|
| Solved | Your answer was saved before the connection dropped. |
| One more attempt, not solved | Your answer reached the server before the connection dropped, but it was not correct. |
| Same attempts | Your answer did not reach the server. You can send it again. |

While an answer is unconfirmed, a second copy is not sent. While offline, the submit button
is disabled and nothing is sent.

## Local information

Kept in memory during a disconnect: typed answers, the selected room, the last loaded map,
puzzles, journal and inventory. Nothing about the game state is stored in the browser: after
reconnecting everything is read again from the backend.

## Tests

| File | What it checks |
|---|---|
| `test/connectionMonitor.test.js` | States, failure count, recovery, error classification, retry delay |
| `test/useSessionSyncReconnection.test.jsx` | Detection, retry timing, recovery refresh, many failures, 403 vs 503, browser events, Retry now, no overlap, cleanup |
| `test/ConnectionStatusBanner.test.jsx` | Banner for each state and the reconnected notice |
| `test/ActiveSessionReconnection.test.jsx` | Full game screen: offline, recovery of map, journal, inventory and session status; mission finished while offline; repeated failures; Retry now |
| `features/puzzle/CollaborativePuzzleReconnection.test.jsx` | Unconfirmed contribution, no resend, restored assignment, offline guard |
| `features/puzzle/useRoomPuzzlesReconnection.test.jsx` | Unconfirmed answer, no resend, recovery of failed room load, typed answers kept |
| `test/GlobalErrorBannerConnection.test.jsx` | Network errors hidden while offline and cleared after reconnecting |
| `test/sessionStatePolling.test.js` | The state poll is silent |

`npm test`: 163 tests pass (113 existing, unchanged, and 50 new).

## Not included

- No WebSocket reconnection.
- No copy of the game state in the browser.
- No automatic retry of moves, evidence, items or answers.
- Moving between rooms and picking up items while offline still show their normal error.
