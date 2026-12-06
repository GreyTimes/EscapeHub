# Non-linear Mission Acceptance Tests

## Purpose

These tests show that a mission can be completed through different exploration orders,
that unlock rules give the same result whatever the order, and that progress is stored
and shared correctly. They use the real REST endpoints, the real services and a real
PostgreSQL database. Only the HTTP clients for Wikidata and Open Library are mocked.

## How to run

The tests use the Spring `test` profile and the `escapehub_test` database, like the
existing evidence integration tests. PostgreSQL must be running and `.env` must contain
`TEST_POSTGRES_USER` and `TEST_POSTGRES_PASSWORD`.

    ./gradlew acceptanceTest

The tests are tagged `acceptance`:

- `./gradlew test` runs unit and integration tests and skips the acceptance tests.
- `./gradlew acceptanceTest` runs only the acceptance tests.
- `./gradlew build` (and CI) runs both, because `check` depends on `acceptanceTest`.

CI uses the `escapehub_test` database and runs on pushes and pull requests to `master`.

## Test mission

`../../../src/test/resources/missions/non-linear-acceptance-mission.json`

    Museum Foyer (start)
     ├── West Archive ── Sealed Vault
     └── East Study  ──┘

| Room | Puzzle | Evidence | Unlocked when |
|---|---|---|---|
| Museum Foyer | `foyer-plaque` (QUESTION) | — | always |
| West Archive | `archive-author` (EXTERNAL_DATA, Wikidata) | `archive-ledger` | `foyer-plaque` solved |
| East Study | `study-book` (EXTERNAL_DATA, Open Library) | `study-letter` | `foyer-plaque` solved |
| Sealed Vault | `vault-final` (final, needs both evidence) | — | West Archive **and** East Study completed |

A room is completed when all its puzzles are solved and all its evidence is discovered.
Each test imports the mission with a unique mission key, so tests do not affect each other.

## External data fixtures

`../../../src/test/resources/fixtures/acceptance`

| File | Used for |
|---|---|
| `wikidata-search-arthur-conan-doyle.json` | Normal Wikidata search response (contains `Q35610`) |
| `wikidata-search-unrelated.json` | Wikidata response that does not contain the expected answer |
| `openlibrary-search-hound-of-the-baskervilles.json` | Normal Open Library response (author `Arthur Conan Doyle`) |
| `openlibrary-search-empty.json` | Open Library response with no results |

`WikidataClient` and `OpenLibraryClient` are replaced with `@MockitoBean` and return these
fixtures. No test calls a live public API. Snapshots are prepared during the mission import,
as in the application.

## Scenarios

### NonLinearMissionAcceptanceTest

| Test | Exploration order | Checked |
|---|---|---|
| `completesMissionExploringWestArchiveFirst` | Foyer puzzle → Archive (ledger, then puzzle) → Foyer → Study (puzzle, then letter) → Vault → final puzzle | Branches unlock after the foyer puzzle; Vault stays locked after one branch; mission completes; journal order Ledger, Letter |
| `completesMissionExploringEastStudyFirst` | Foyer puzzle → Study (letter, then puzzle) → Foyer → Archive (puzzle, then ledger) → Vault → final puzzle | Same checks; journal order Letter, Ledger |
| `bothExplorationOrdersReachTheSameFinalState` | Both orders above in two sessions of the same mission | Same session status, same room states, same evidence, same number of solved puzzles |
| `progressRemainsStoredAfterTheSessionIsFetchedAgain` | Foyer → Archive completed, then a new client fetches `/sessions/active`, the map and the journal | Map, journal, position and database rows are unchanged |
| `lockedRoomsCannotBeReachedWithDirectRestRequests` | Direct `PATCH /location`, puzzle, answer and discover requests for locked rooms | `403` / `400` / `409`; no position change, no puzzle progress, no evidence; Vault stays locked after only one branch |

### MissionExplorationOrderTest

| Test | Exploration order | Checked |
|---|---|---|
| `sameConditionsUnlockTheVaultWhateverTheOrder` (4 runs) | The four branch actions (ledger, archive puzzle, letter, study puzzle) in four different orders, including mixed orders that move between the branches | After every step, the Vault is unlocked exactly when both branch rooms are completed |
| `teamMembersShareProgressWhileExploringDifferentBranches` | Team session: the leader explores the Archive, the partner explores the Study at the same time, the partner opens the Vault | Unlocks, room progress, positions and the Evidence Journal are visible to both members; results show each member's contribution |

### ExternalDataPuzzleAcceptanceTest

| Test | Situation | Checked |
|---|---|---|
| `failedWikidataRequestDoesNotSolvePuzzleOrUnlockTheVault` | Wikidata fails during import | No snapshot; answers return `503`; no attempt stored; Archive not completed; Vault stays locked |
| `puzzleCanBeSolvedAfterTheSnapshotIsPreparedOnRetry` | Wikidata fails, then the same mission JSON is imported again | Snapshot is created on retry; the puzzle is solved with `attemptsUsed = 1` |
| `answersAreCheckedAgainstStoredSnapshotsWithoutCallingLiveApis` | Both APIs fail after the import | The whole mission is still completed; the API clients are never called during play |
| `wrongExternalAnswerCountsAsAttemptButDoesNotSolveThePuzzle` | Wrong author for the Open Library puzzle | Wrong answer counts as an attempt; the correct answer then solves the puzzle |
| `snapshotWithoutTheExpectedAnswerIsTreatedAsUnavailable` | Wikidata returns unrelated data | `503`, even for a value that is in the snapshot; no attempt stored |
| `emptyOpenLibraryResultsDoNotCreateASnapshotOrSolveThePuzzle` | Open Library returns no results | No snapshot; `503`; puzzle not solved |

## Results

| Requirement | Covered by |
|---|---|
| First exploration order completes the mission | `completesMissionExploringWestArchiveFirst` |
| Different exploration order completes the same mission | `completesMissionExploringEastStudyFirst`, `sameConditionsUnlockTheVaultWhateverTheOrder` |
| Same conditions unlock the same rooms | `bothExplorationOrdersReachTheSameFinalState`, `sameConditionsUnlockTheVaultWhateverTheOrder` |
| Evidence Journal keeps the same findings | `bothExplorationOrdersReachTheSameFinalState`, `teamMembersShareProgressWhileExploringDifferentBranches` |
| Shared progress for all session members | `teamMembersShareProgressWhileExploringDifferentBranches` |
| Progress stays stored after fetching again | `progressRemainsStoredAfterTheSessionIsFetchedAgain` |
| Locked room not reachable with a direct REST request | `lockedRoomsCannotBeReachedWithDirectRestRequests` |
| Failed external request does not complete a puzzle | all tests in `ExternalDataPuzzleAcceptanceTest` |
| No live public APIs | `@MockitoBean` clients and stored fixtures |
