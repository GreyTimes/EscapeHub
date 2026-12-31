# Mission Completion & Results (#58)

## 1. Final puzzle prerequisites

A puzzle in the mission JSON can list the evidence that must be discovered
before it can complete the mission:

    {
      "key": "vault-final",
      "node": "vault",
      "question": "Enter the collection year and surname together (YEAR-SURNAME).",
      "correctAnswer": "1894-BLACKWOOD",
      "finalPuzzle": true,
      "requiredEvidence": ["catalogue-card", "signed-note"]
    }

- `requiredEvidence` is optional and contains evidence keys of the same mission.
  The importer rejects unknown keys.
- The evidence is shared by the whole session: it may have been discovered by any player.
- If evidence is missing, the answer endpoint returns 409 with the missing evidence titles.
  This does not count as a wrong answer and does not consume an attempt.
- The session becomes COMPLETED only after a correct final answer with all prerequisites.
  `completedAt` is stored once. Final answers of the same session are serialized with a
  database lock, so the mission cannot be completed twice.

The Blackwood Case now uses `missions/blackwood-case-v3.json` (version 3).
Versions 1 and 2 stay in the database unchanged; the catalogue shows the latest version.

## 2. Results endpoint

    GET /api/v1/sessions/{sessionId}/results

Available only to members of the session and only after it is COMPLETED.

Response 200:

    {
      "sessionId": "<UUID>",
      "missionVersionId": "<UUID>",
      "mode": "TEAM",
      "status": "COMPLETED",
      "startedAt": "2026-11-30T10:00:00Z",
      "completedAt": "2026-11-30T10:25:30Z",
      "totalDurationSeconds": 1530,
      "solvedPuzzles": [
        {
          "puzzleId": "<UUID>",
          "question": "...",
          "finalPuzzle": true,
          "attemptsUsed": 2,
          "solvedByUserId": "<UUID>",
          "solvedByDisplayName": "Player One",
          "solvedAt": "..."
        }
      ],
      "discoveredEvidence": [
        {
          "evidenceId": "<UUID>",
          "title": "Catalogue Card",
          "discoveredByUserId": "<UUID>",
          "discoveredByDisplayName": "Player Two",
          "discoveredAt": "..."
        }
      ],
      "playerContributions": [
        { "userId": "<UUID>", "displayName": "Player One", "puzzlesSolved": 4, "evidenceDiscovered": 1 }
      ]
    }

| Status | When |
|---|---|
| 401 | No current user |
| 403 | The user is not a member of the session |
| 404 | The session does not exist |
| 409 | The session is not COMPLETED |

## 3. Frontend

- `features/session/MissionResults.jsx` shows the time, solved puzzles, discovered evidence
  and each player's contribution.
- `ActiveSession.jsx` switches to the results screen when the session becomes COMPLETED:
  immediately for the player who solved the final puzzle, and within about 10 seconds
  (status refresh) for the other team members.
