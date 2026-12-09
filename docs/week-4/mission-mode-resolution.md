# Mission Mode Resolution

## Overview

When a mission session starts, EscapeHub resolves the mission configuration for the selected `SessionMode` (`SOLO` or `TEAM`) **before** persisting the `MissionSession`, without mutating the original `MissionVersion.contentJson` or base `Puzzle` definitions.

The resolved configuration is persisted per session in:
- `session_mission_resolutions` (session mode, mission version, and `blocked_node_ids` via `session_resolution_blocked_nodes`)
- `session_resolved_puzzles` (active puzzles for the session, `replaces_puzzle_id` / `replaces_puzzle_key`, and `effective_final_puzzle`)

## Mission JSON Extensions (Backward-Compatible)

Existing missions without collaborative or alternative puzzles continue to work unchanged.

- On primary entries in `puzzles[]`:
    - `optional` (`boolean`, default `false`): marks a `COLLABORATIVE` puzzle as optional so it is omitted in Solo Mode without blocking room completion.
    - `soloAlternative` (`string`, optional, `COLLABORATIVE` puzzles only): explicit key of an entry defined in `alternativePuzzles[]`.
- Top-level `alternativePuzzles[]` (optional):
    - Defines alternative puzzles (`QUESTION` or `EXTERNAL_DATA` only; never `COLLABORATIVE`).
    - Stored with `alternative_only = true` so they are never exposed in Team Mode.

### Example

```json
{
  "puzzles": [
    {
      "key": "collab-gate",
      "node": "entry",
      "type": "COLLABORATIVE",
      "question": "Team gate puzzle",
      "finalPuzzle": false,
      "soloAlternative": "solo-gate-alt",
      "collaborativeConfig": {
        "requiredPlayers": 2,
        "contributions": [
          { "key": "part-a", "question": "Part A?", "correctAnswer": "A" },
          { "key": "part-b", "question": "Part B?", "correctAnswer": "B" }
        ]
      }
    }
  ],
  "alternativePuzzles": [
    {
      "key": "solo-gate-alt",
      "node": "entry",
      "type": "QUESTION",
      "question": "Solo gate key?",
      "correctAnswer": "SOLO-KEY",
      "finalPuzzle": false
    }
  ]
}
```

## Resolution Rules

- **Team Mode (`TEAM`):**
    - Keeps all original primary puzzles (`alternative_only = false`).
    - Excludes all `alternativePuzzles[]`.
- **Solo Mode (`SOLO`):**
    - Keeps all `QUESTION` and `EXTERNAL_DATA` primary puzzles.
    - Never automatically converts `COLLABORATIVE` puzzles into standard puzzles.
    - If a `COLLABORATIVE` puzzle defines `soloAlternative`, activates the referenced alternative puzzle and links `replacesPuzzleKey` so existing `PUZZLE_SOLVED` unlock rules and `finalPuzzle` completion continue to work.
    - If a `COLLABORATIVE` puzzle has no `soloAlternative` and `optional = true`, omits it.
    - If a `COLLABORATIVE` puzzle has no `soloAlternative` and `optional = false`, marks its room as blocked for `NODE_COMPLETED` and runs a reachability simulation from the starting node:
        - If an alternative progression route can still complete the mission, Solo start succeeds.
        - Otherwise, session initialization is rejected with `409 Conflict` (`SOLO_MODE_NOT_SUPPORTED`).

## Runtime Enforcement

- `PuzzleService` and `CollaborativePuzzleService` expose only resolved session puzzles and reject direct API requests to unavailable puzzles with `403 Forbidden` (`PUZZLE_NOT_AVAILABLE_IN_SESSION`).
- `RoomProgressService` evaluates room completion strictly against the session's resolved puzzles and never completes blocked rooms.
- `UnlockConditionEvaluator` satisfies `PUZZLE_SOLVED` conditions using both `puzzleKey` and `replacesPuzzleKey` of solved resolved puzzles.