# Collaborative Puzzle Tests

## Purpose

These tests check the Collaborative Puzzle mechanism in multiplayer conditions:
contribution assignment, answer validation, shared progress, disconnects and reconnects,
Solo Mode and concurrent submissions. They do not change any production code.

## How to run

Unit tests need nothing else. Integration tests use the Spring `test` profile and the
`escapehub_test` PostgreSQL database, like the other integration tests, so PostgreSQL must
be running and `.env` must contain `TEST_POSTGRES_USER` and `TEST_POSTGRES_PASSWORD`.

    ./gradlew test --tests "com.escapehub.escapehub.puzzle.collaborative.*"

`./gradlew test` and CI run them together with every other test.

## Test classes

All classes are in `src/test/java/com/escapehub/escapehub/puzzle/collaborative/`.

| Class | Type | What it covers |
|---|---|---|
| `service/ContributionAssignmentTest` | Unit (Mockito) | Assignment rules of `getOrCreateAssignmentForPlayer` |
| `service/ContributionSubmissionTest` | Unit (Mockito) | Validation and result of `submitContribution` |
| `CollaborativeDtoExposureTest` | Unit | Frontend-facing DTOs carry no expected answers |
| `CollaborativeMultiplayerIntegrationTest` | Integration | Several players in one session, shared progress, rejections |
| `CollaborativeSessionProgressionIntegrationTest` | Integration | Solo Mode, final puzzle, rollback, other puzzle types |
| `CollaborativeConcurrentSubmissionTest` | Integration | Simultaneous requests from several threads |
| `CollaborativeSessionReconnectionTest` | Integration | Disconnect and reconnect of players |
| `CollaborativeIntegrationSupport` | Helper | Fixtures (session, room, members, puzzle, contributions) and the concurrency runner |
| `DtoValues` | Helper | Reads record components and their string values |

The existing `CollaborativePuzzleServiceTest`, `CollaborativePuzzleIntegrationTest` and
`CollaborativePuzzleControllerTest` are unchanged.

## Coverage of the issue checklist

| Requirement | Tests |
|---|---|
| Contributions go to the required number of players | `assignsOneContributionToEachRequiredPlayer`, `assignsExactlyTheRequiredNumberOfPlayersInALargerTeam`, `requesterIsIncludedEvenWhenOtherPlayersJoinedFirst` |
| No duplicate player assignments | `duplicatePlayerAssignmentsAreDetected`, `simultaneousFirstAccessByThreePlayersCreatesOneAssignmentSet`, existing `databaseRejectsDuplicatePlayerAssignments` |
| No duplicate contribution assignments | `duplicateContributionAssignmentsAreDetected`, `fillsOnlyTheContributionsThatAreStillFree`, existing `databaseRejectsDuplicateContributionAssignments` |
| Not enough eligible players | `notEnoughMembersPreventsAssignment`, `notEnoughActiveMembersPreventsAssignment`, `notEnoughPlayersInTheSessionBlocksActivation`, `activationWaitsUntilEnoughPlayersAreConnected` |
| Unauthorised submissions are rejected | `outsiderCannotSubmit`, `memberWithoutAnAssignmentCannotSubmit`, `playerInAnotherRoomCannotSubmit`, `outsiderCannotReadOrSubmitContributions`, `playerLeftOutOfAFullAssignmentCannotTakeAContribution`, `puzzleOfAnotherMissionIsNotFound` |
| Wrong answers are rejected | `wrongAnswerIsRecordedButChangesNothingElse`, `teammatesAnswerIsWrongForThisContribution`, `wrongAnswerIsRejectedWithoutAffectingTeammates` |
| Independent retries | `repeatedWrongAnswersKeepCounting`, `playersRetryIndependently`, `manyRetriesAtOnceAreAllCounted` |
| Solved contributions are kept | `solvedContributionIgnoresFurtherAnswers`, `solvedContributionStaysSolvedAfterLaterSubmissions` |
| Puzzle completes when every contribution is solved | `lastContributionSolvesPuzzleWithoutCreditingOnePlayer`, `puzzleCompletesOnlyWhenTheLastContributionIsSolved` |
| No completion while contributions are pending | `correctAnswerWithPendingTeammateKeepsPuzzleOpen`, `puzzleStaysOpenWhileContributionsArePending`, `finalPuzzleIsNotCompletedWhileContributionsArePending` |
| Progress is kept after a disconnect | `disconnectedPlayerKeepsSolvedContributionAndTeamProgress`, `teammateCanFinishThePuzzleAfterAPlayerDisconnects` |
| Assignments are restored after a reconnect | `reconnectedPlayerRecoversTheSameAssignmentAndAttempts`, `reconnectingWithoutAStatusChangeReturnsTheStoredAssignment`, `disconnectedPlayerCannotSubmitUntilReconnected` |
| No collaborative completion in Solo Mode | `soloSessionCannotActivateThePuzzle`, `soloSessionCannotSubmitContributions`, `soloSessionCannotActivateOrSolveCollaborativePuzzle` |
| Concurrent submissions | every test in `CollaborativeConcurrentSubmissionTest` |
| Shared progress is consistent for every player | `allPlayersSeeTheSameSharedProgress`, `everySharedChangeAdvancesTheSessionStateVersion` |
| Expected answers are hidden | `CollaborativeDtoExposureTest`, `responsesNeverContainExpectedAnswers` |
| Existing puzzle types are not affected | `ordinaryPuzzlesInATeamRoomKeepTheirOwnFlow`, `soloSessionStillSolvesOrdinaryPuzzlesInTheSameRoom` |
| Transactional behaviour | `failedFirstSubmissionRollsBackAssignmentCreation`, `missingEvidenceDoesNotConsumeContributionAttempts`, `duplicateSimultaneousSubmissionsFromOnePlayerCountOneAttempt` |
| Session progression | `puzzleCompletesOnlyWhenTheLastContributionIsSolved` (room completed), `finalCollaborativePuzzleCompletesTheMissionForTheWholeTeam`, `simultaneousLastAnswersOnTheFinalPuzzleCompleteTheMissionOnce` |

## How disconnects are simulated

The backend has no separate connection state for a player. A disconnect is simulated by
setting the member's participation status to `LEFT`, and a reconnect by setting it back to
`ACTIVE`. A client that simply comes back later and requests its contribution again is
covered by `reconnectingWithoutAStatusChangeReturnsTheStoredAssignment`.

## How concurrency is tested

`CollaborativeIntegrationSupport.runConcurrently` starts every task on its own thread and
releases them together with a latch. Each call goes through the Spring proxy, so each one
runs in its own transaction against PostgreSQL. The service locks the session row first,
so the tests check that the final state is the same as if the requests had run one after
the other: one assignment set, one completion, one mission completion and every attempt
counted.

## Observations

- A player who was inactive when the assignments were made cannot get a contribution later,
  even after reconnecting, if all contributions are already taken
  (`playerWhoLeftBeforeActivationIsNotGivenAContribution`). This is the current design.
- A player who left keeps their assignment and can still read it, but can only submit again
  after becoming `ACTIVE`.
