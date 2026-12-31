package com.escapehub.escapehub.mission.acceptance;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Tag("acceptance")
class ExternalDataPuzzleAcceptanceTest extends AcceptanceTestSupport {

    private static final String WIKIDATA_SNAPSHOT = "WIKIDATA_SEARCH";
    private static final String OPEN_LIBRARY_SNAPSHOT = "OPEN_LIBRARY_SEARCH";

    @Test
    void failedWikidataRequestDoesNotSolvePuzzleOrUnlockTheVault() throws Exception {
        wikidataIsUnavailable();
        openLibraryReturns(OPEN_LIBRARY_FIXTURE);
        ImportedMission mission = importNewMission();

        assertFalse(hasSnapshot(mission, ARCHIVE_PUZZLE, WIKIDATA_SNAPSHOT));
        assertTrue(hasSnapshot(mission, STUDY_PUZZLE, OPEN_LIBRARY_SNAPSHOT));

        UUID player = UUID.randomUUID();
        UUID sessionId = startSoloSession(mission, player);

        answerAndRead(sessionId, player, mission.puzzle(FOYER_PUZZLE), FOYER_ANSWER);
        moveTo(sessionId, player, mission.node(ARCHIVE));
        discoverEvidence(sessionId, player, mission.evidence(LEDGER));

        answer(sessionId, player, mission.puzzle(ARCHIVE_PUZZLE), ARCHIVE_ANSWER)
                .andExpect(status().isServiceUnavailable());
        answer(sessionId, player, mission.puzzle(ARCHIVE_PUZZLE), ARCHIVE_ANSWER)
                .andExpect(status().isServiceUnavailable());

        assertArchivePuzzleUntouched(mission, sessionId, player);
        assertEquals("IN_PROGRESS", nodeState(sessionId, player, ARCHIVE).progressStatus());

        moveTo(sessionId, player, mission.node(FOYER));
        moveTo(sessionId, player, mission.node(STUDY));
        answerAndRead(sessionId, player, mission.puzzle(STUDY_PUZZLE), STUDY_ANSWER);
        discoverEvidence(sessionId, player, mission.evidence(LETTER));

        assertEquals("COMPLETED", nodeState(sessionId, player, STUDY).progressStatus());
        assertFalse(isUnlocked(sessionId, player, VAULT));
        move(sessionId, player, mission.node(VAULT)).andExpect(status().isForbidden());
        assertEquals("ACTIVE", sessionStatus(sessionId, player));
    }

    @Test
    void puzzleCanBeSolvedAfterTheSnapshotIsPreparedOnRetry() throws Exception {
        wikidataIsUnavailable();
        openLibraryReturns(OPEN_LIBRARY_FIXTURE);
        String missionJson = newMissionJson();
        ImportedMission mission = importMission(missionJson);

        UUID player = UUID.randomUUID();
        UUID sessionId = startSoloSession(mission, player);

        answerAndRead(sessionId, player, mission.puzzle(FOYER_PUZZLE), FOYER_ANSWER);
        moveTo(sessionId, player, mission.node(ARCHIVE));
        discoverEvidence(sessionId, player, mission.evidence(LEDGER));

        answer(sessionId, player, mission.puzzle(ARCHIVE_PUZZLE), ARCHIVE_ANSWER)
                .andExpect(status().isServiceUnavailable());

        wikidataReturns(WIKIDATA_FIXTURE);
        ImportedMission reimported = importMission(missionJson);

        assertEquals(mission.versionId(), reimported.versionId());
        assertTrue(hasSnapshot(mission, ARCHIVE_PUZZLE, WIKIDATA_SNAPSHOT));

        String result = answerAndRead(sessionId, player, mission.puzzle(ARCHIVE_PUZZLE), ARCHIVE_ANSWER);

        assertTrue(JsonPath.<Boolean>read(result, "$.correct"));
        assertTrue(JsonPath.<Boolean>read(result, "$.solved"));
        assertEquals(1, JsonPath.<Integer>read(result, "$.attemptsUsed"));
        assertEquals("COMPLETED", nodeState(sessionId, player, ARCHIVE).progressStatus());
    }

    @Test
    void answersAreCheckedAgainstStoredSnapshotsWithoutCallingLiveApis() throws Exception {
        externalApisReturnFixtures();
        ImportedMission mission = importNewMission();

        clearInvocations(wikidataClient, openLibraryClient);
        wikidataIsUnavailable();
        openLibraryIsUnavailable();

        UUID player = UUID.randomUUID();
        UUID sessionId = startSoloSession(mission, player);

        answerAndRead(sessionId, player, mission.puzzle(FOYER_PUZZLE), FOYER_ANSWER);
        moveTo(sessionId, player, mission.node(ARCHIVE));
        discoverEvidence(sessionId, player, mission.evidence(LEDGER));
        assertTrue(JsonPath.<Boolean>read(
                answerAndRead(sessionId, player, mission.puzzle(ARCHIVE_PUZZLE), ARCHIVE_ANSWER),
                "$.correct"
        ));

        moveTo(sessionId, player, mission.node(FOYER));
        moveTo(sessionId, player, mission.node(STUDY));
        discoverEvidence(sessionId, player, mission.evidence(LETTER));
        assertTrue(JsonPath.<Boolean>read(
                answerAndRead(sessionId, player, mission.puzzle(STUDY_PUZZLE), "sir arthur conan doyle"),
                "$.correct"
        ));

        moveTo(sessionId, player, mission.node(VAULT));
        assertTrue(JsonPath.<Boolean>read(
                answerAndRead(sessionId, player, mission.puzzle(FINAL_PUZZLE), FINAL_ANSWER),
                "$.missionCompleted"
        ));

        verify(wikidataClient, never()).searchEntities(anyString(), anyString(), anyInt());
        verify(openLibraryClient, never()).searchBooks(anyString(), anyInt());
    }

    @Test
    void wrongExternalAnswerCountsAsAttemptButDoesNotSolveThePuzzle() throws Exception {
        externalApisReturnFixtures();
        ImportedMission mission = importNewMission();

        UUID player = UUID.randomUUID();
        UUID sessionId = startSoloSession(mission, player);

        answerAndRead(sessionId, player, mission.puzzle(FOYER_PUZZLE), FOYER_ANSWER);
        moveTo(sessionId, player, mission.node(STUDY));
        discoverEvidence(sessionId, player, mission.evidence(LETTER));

        String wrong = answerAndRead(sessionId, player, mission.puzzle(STUDY_PUZZLE), "Ian Edginton");

        assertFalse(JsonPath.<Boolean>read(wrong, "$.correct"));
        assertFalse(JsonPath.<Boolean>read(wrong, "$.solved"));
        assertEquals(1, JsonPath.<Integer>read(wrong, "$.attemptsUsed"));
        assertEquals("IN_PROGRESS", nodeState(sessionId, player, STUDY).progressStatus());

        String correct = answerAndRead(sessionId, player, mission.puzzle(STUDY_PUZZLE), STUDY_ANSWER);

        assertTrue(JsonPath.<Boolean>read(correct, "$.solved"));
        assertEquals(2, JsonPath.<Integer>read(correct, "$.attemptsUsed"));
        assertEquals("COMPLETED", nodeState(sessionId, player, STUDY).progressStatus());
    }

    @Test
    void snapshotWithoutTheExpectedAnswerIsTreatedAsUnavailable() throws Exception {
        wikidataReturns(WIKIDATA_UNRELATED_FIXTURE);
        openLibraryReturns(OPEN_LIBRARY_FIXTURE);
        ImportedMission mission = importNewMission();

        assertTrue(hasSnapshot(mission, ARCHIVE_PUZZLE, WIKIDATA_SNAPSHOT));

        UUID player = UUID.randomUUID();
        UUID sessionId = startSoloSession(mission, player);

        answerAndRead(sessionId, player, mission.puzzle(FOYER_PUZZLE), FOYER_ANSWER);
        moveTo(sessionId, player, mission.node(ARCHIVE));
        discoverEvidence(sessionId, player, mission.evidence(LEDGER));

        answer(sessionId, player, mission.puzzle(ARCHIVE_PUZZLE), "William Shakespeare")
                .andExpect(status().isServiceUnavailable());
        answer(sessionId, player, mission.puzzle(ARCHIVE_PUZZLE), ARCHIVE_ANSWER)
                .andExpect(status().isServiceUnavailable());

        assertArchivePuzzleUntouched(mission, sessionId, player);
        assertEquals("IN_PROGRESS", nodeState(sessionId, player, ARCHIVE).progressStatus());
    }

    @Test
    void emptyOpenLibraryResultsDoNotCreateASnapshotOrSolveThePuzzle() throws Exception {
        wikidataReturns(WIKIDATA_FIXTURE);
        openLibraryReturns(OPEN_LIBRARY_EMPTY_FIXTURE);
        ImportedMission mission = importNewMission();

        assertFalse(hasSnapshot(mission, STUDY_PUZZLE, OPEN_LIBRARY_SNAPSHOT));

        UUID player = UUID.randomUUID();
        UUID sessionId = startSoloSession(mission, player);

        answerAndRead(sessionId, player, mission.puzzle(FOYER_PUZZLE), FOYER_ANSWER);
        moveTo(sessionId, player, mission.node(STUDY));

        answer(sessionId, player, mission.puzzle(STUDY_PUZZLE), STUDY_ANSWER)
                .andExpect(status().isServiceUnavailable());

        assertTrue(puzzleProgressRepository
                .findBySessionIdAndPuzzleId(sessionId, mission.puzzle(STUDY_PUZZLE))
                .isEmpty());

        getPuzzles(sessionId, player, mission.node(STUDY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].solved").value(false))
                .andExpect(jsonPath("$[0].attemptsUsed").value(0));
    }

    private boolean hasSnapshot(ImportedMission mission, String puzzleKey, String source) {
        return snapshotRepository.findByMissionVersion_IdAndPuzzle_IdAndSource(
                mission.versionId(),
                mission.puzzle(puzzleKey),
                source
        ).isPresent();
    }

    private void assertArchivePuzzleUntouched(ImportedMission mission, UUID sessionId, UUID player) throws Exception {
        assertTrue(puzzleProgressRepository
                .findBySessionIdAndPuzzleId(sessionId, mission.puzzle(ARCHIVE_PUZZLE))
                .isEmpty());

        getPuzzles(sessionId, player, mission.node(ARCHIVE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].solved").value(false))
                .andExpect(jsonPath("$[0].attemptsUsed").value(0));
    }
}
