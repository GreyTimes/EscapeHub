# UI/UX Visualisation Improvement (#72)

## Summary

The frontend was reviewed screen by screen and 10 weaknesses were found. The 9 with the
highest impact were implemented. No backend change, no new dependency, and `game.css` is
unchanged: all new styles are in `frontend/src/styles/uiux.css` and use the existing
`--game-*` tokens.

## How the review was done

- A mock API with the Blackwood Case data (4 rooms, 4 puzzles, 2 evidence, 1 item) and a
  team of 3 players.
- Every screen checked at 1440×900 (desktop) and 390×844 (mobile), before and after the
  changes.
- Code review: inline styles, hard-coded colours, components without CSS classes,
  `!important` overrides.

## Findings

| # | Screen | Weakness | Priority | Status |
|---|---|---|---|---|
| 1 | Game | The player cannot see what is left in a room; the room panel content (939px) is hidden behind scroll in a 548px area | High | Done |
| 2 | Game (mobile) | The map overflows the screen and the room panel is not visible at all | High | Done |
| 3 | Play mode, resume, results | No styling: browser default buttons and plain text | High | Done |
| 4 | Evidence Journal | Shows the player's user id instead of a name | High | Done |
| 5 | Lobby | Members are shown as user ids | High | Done |
| 6 | Game | Header shows "Active Mission" instead of the mission title after resuming | Medium | Done |
| 7 | Game | The External Data column takes a third of the screen even when the room has no external puzzle | Medium | Kept: hiding it made the map change size on every move |
| 8 | Home | Developer information ("Environment: Backend Connected") shown to players | Low | Done |
| 9 | Whole frontend | 22 inline styles and `!important` rules that override them (e.g. dark green "Puzzle solved." on a dark background) | Medium | Done for puzzles, teams, lobby, results |
| 10 | Game | Five manual Refresh buttons although automatic sync exists (#77) | Low | For discussion |

## Visual direction

Keep the existing dark investigation theme and apply it everywhere:

1. One design system for every screen (same tokens, cards, buttons, inputs).
2. The player always sees what is left: room objectives with a progress bar.
3. Room objects can be clicked on the map and open the matching section of the room panel.
4. One colour per kind: amber evidence, blue puzzles, teal external research, purple items, green done.
5. Names, never ids: "You", a teammate's name, or "a teammate".
6. Mobile without horizontal scroll: panels stacked below 720px.
7. CSS classes instead of inline styles.

## What was implemented

| Improvement | What the player sees | Files |
|---|---|---|
| Room objectives | Checklist of every puzzle, evidence and item in the current room, ✓ when done, "1 / 3 complete" bar, "Room cleared" message; items are optional; click → jumps to that section | `exploration/RoomObjectives.jsx`, `exploration/useRoomObjectives.js`, `exploration/RoomDetails.jsx` |
| Objects on the map | Icons above the current room, one per kind still open; click → scrolls to and highlights the section; "Room clear" when done; small progress bar inside the room node | `exploration/RoomObjectMarkers.jsx`, `exploration/MapRoom.jsx`, `exploration/InvestigationMap.jsx`, `components/ObjectiveIcon.jsx` |
| Play mode | Two cards (Solo / Team) with icon, description and the mission description | `mission-session/PlayModeSelector.jsx`, `App.jsx` |
| Resume mission | "Investigation in progress" card with mode, start time and Continue | `App.jsx` |
| Results | "Case closed" screen with 4 stats, styled lists and players table, most active player first | `session/MissionResults.jsx` |
| Teams and lobby | Cards, join code in a frame, member names with a Leader badge | `teams/TeamsPage.jsx`, `teams/TeamDetails.jsx`, `lobby/LobbyPage.jsx`, `lobby/LobbyMembers.jsx` |
| Journal names | "Found by Maria" / "Found by You" | `evidence/EvidenceEntry.jsx`, `evidence/EvidenceJournal.jsx`, `session/ActiveSession.jsx` |
| Mission title | Title taken from the mission catalogue when the session has none | `session/ActiveSession.jsx` |
| External Data column | Always shown, so the map keeps the same size when moving between rooms; rooms without an external puzzle show an empty state | `exploration/InvestigationMap.jsx` |
| Puzzle cards | CSS classes instead of inline styles, readable "Puzzle solved." | `puzzle/RoomPuzzles.jsx` |
| Mobile | Panels stacked; inventory sticks to the bottom | `styles/uiux.css` |
| Home | Connection bar only when the backend does not answer | `App.jsx` |

Room objectives are computed in the frontend from existing endpoints (room puzzles,
available evidence, evidence journal, room items) and refresh with the automatic sync.
Correct answers are never shown.

## Before / after

| Screen | Before | After |
|---|---|---|
| Game | Room checklist missing, nothing to click on the map | Room objectives with progress, clickable markers on the map |
| Mobile | Map wider than the screen, room panel hidden | Panels stacked, no horizontal scroll, inventory always visible |
| Play mode | Two plain buttons | Two cards with description, in the game theme |
| Resume mission | Plain text and a button | Resume card with mode and start time |
| Team and lobby | Plain HTML, user ids in the member list | Cards, framed join code, member names with a Leader badge |
| Results | Plain lists | "Case closed" screen with stats, styled lists and a players table |

## Tests

- `npm test`: 145 tests pass (113 existing, unchanged, and 32 new).
- `npm run build`: succeeds.
- New tests: `useRoomObjectives.test.js`, `RoomObjectives.test.jsx`,
  `RoomObjectMarkers.test.jsx`, `EvidenceEntry.test.jsx`, `LobbyMembers.test.jsx`,
  `PlayModeSelector.test.jsx`, `MissionResults.test.jsx`.

## Open points and suggestions

- Locked rooms cannot explain how to unlock them: `GET /map` does not return the unlock
  rules. An `unlockHint` field would allow "Find the Catalogue Card and the Signed Note".
- Objectives for every room on the map need per-room totals in `MapNodeResponse`; today the
  API only exposes puzzles and evidence of the room the player is in.
- The Refresh buttons could become small icons or be removed now that sync is automatic;
  some tests use them, so this needs a team decision.
- `src/components/InvestigationMap.jsx` and `src/components/RoomPuzzles.jsx` are not used
  anywhere and can be removed.
- On very narrow screens the map icons can touch player markers; a minimum map width with
  horizontal scroll inside the map would solve it.
- Login and register pages have their own `auth.css` and were not part of this review.
