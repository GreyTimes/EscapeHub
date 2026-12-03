package com.escapehub.escapehub.mission.acceptance;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Tag("acceptance")
class NonLinearMissionAcceptanceTest extends AcceptanceTestSupport {

    private ImportedMission mission;

    @BeforeEach
    void setUpMission() {
        externalApisReturnFixtures();
        mission = importNewMission();
    }

    @Test
    void completesMissionExploringWestArchiveFirst() throws Exception {
        UUID player = UUID.randomUUID();
        UUID sessionId = startSoloSession(mission, player);

        FinalState state = playWestArchiveFirst(sessionId, player);

        assertMissionCompleted(state);
        assertEquals(List.of("Archive Ledger", "Curator's Letter"), state.journalTitles());
    }

    @Test
    void completesMissionExploringEastStudyFirst() throws Exception {
        UUID player = UUID.randomUUID();
        UUID sessionId = startSoloSession(mission, player);

        FinalState state = playEastStudyFirst(sessionId, player);

        assertMissionCompleted(state);
        assertEquals(List.of("Curator's Letter", "Archive Ledger"), state.journalTitles());
    }

    @Test
    void bothExplorationOrdersReachTheSameFinalState() throws Exception {
        UUID westPlayer = UUID.randomUUID();
        UUID eastPlayer = UUID.randomUUID();

        UUID westSession = startSoloSession(mission, westPlayer);
        UUID eastSession = startSoloSession(mission, eastPlayer);

        FinalState west = playWestArchiveFirst(westSession, westPlayer);
        FinalState east = playEastStudyFirst(eastSession, eastPlayer);

        assertEquals(west.status(), east.status());
        assertEquals(west.nodeStates(), east.nodeStates());
        assertEquals(Set.copyOf(west.journalTitles()), Set.copyOf(east.journalTitles()));
        assertEquals(west.solvedPuzzleCount(), east.solvedPuzzleCount());
        assertEquals(west.discoveredEvidenceCount(), east.discoveredEvidenceCount());
    }

    @Test
    void progressRemainsStoredAfterTheSessionIsFetchedAgain() throws Exception {
        UUID player = UUID.randomUUID();
        UUID sessionId = startSoloSession(mission, player);

        answerAndRead(sessionId, player, mission.puzzle(FOYER_PUZZLE), FOYER_ANSWER);
        moveTo(sessionId, player, mission.node(ARCHIVE));
        discoverEvidence(sessionId, player, mission.evidence(LEDGER));
        answerAndRead(sessionId, player, mission.puzzle(ARCHIVE_PUZZLE), ARCHIVE_ANSWER);

        String mapBefore = getMap(sessionId, player);
        List<String> journalBefore = journalTitles(sessionId, player);

        MockMvc freshClient = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();

        String activeSession = freshClient.perform(get("/api/v1/sessions/active").requestAttr(CURRENT_USER, player))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertEquals(sessionId.toString(), JsonPath.<String>read(activeSession, "$.id"));
        assertEquals("ACTIVE", JsonPath.<String>read(activeSession, "$.status"));

        mockMvc = freshClient;

        String mapAfter = getMap(sessionId, player);

        assertEquals(nodeStates(mapBefore), nodeStates(mapAfter));
        assertEquals(journalBefore, journalTitles(sessionId, player));
        assertEquals(mission.node(ARCHIVE), currentNode(sessionId, player));

        Map<String, NodeState> states = nodeStates(mapAfter);
        assertEquals("COMPLETED", states.get(FOYER).progressStatus());
        assertEquals("COMPLETED", states.get(ARCHIVE).progressStatus());
        assertEquals("NOT_VISITED", states.get(STUDY).progressStatus());
        assertTrue(states.get(STUDY).unlocked());
        assertFalse(states.get(VAULT).unlocked());

        Map<UUID, String> stored = storedNodeStatuses(sessionId);
        assertEquals("COMPLETED", stored.get(mission.node(FOYER)));
        assertEquals("COMPLETED", stored.get(mission.node(ARCHIVE)));
        assertFalse(stored.containsKey(mission.node(VAULT)));

        assertTrue(puzzleProgressRepository
                .findBySessionIdAndPuzzleId(sessionId, mission.puzzle(ARCHIVE_PUZZLE))
                .orElseThrow()
                .isSolved());
        assertEquals(Set.of(mission.evidence(LEDGER)), storedDiscoveredEvidence(sessionId));

        getPuzzles(sessionId, player, mission.node(ARCHIVE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].solved").value(true))
                .andExpect(jsonPath("$[0].attemptsUsed").value(1));
    }

    @Test
    void lockedRoomsCannotBeReachedWithDirectRestRequests() throws Exception {
        UUID player = UUID.randomUUID();
        UUID sessionId = startSoloSession(mission, player);

        move(sessionId, player, mission.node(ARCHIVE)).andExpect(status().isForbidden());
        move(sessionId, player, mission.node(STUDY)).andExpect(status().isForbidden());
        move(sessionId, player, mission.node(VAULT)).andExpect(status().isBadRequest());

        getPuzzles(sessionId, player, mission.node(ARCHIVE)).andExpect(status().isForbidden());
        answer(sessionId, player, mission.puzzle(ARCHIVE_PUZZLE), ARCHIVE_ANSWER).andExpect(status().isForbidden());
        answer(sessionId, player, mission.puzzle(FINAL_PUZZLE), FINAL_ANSWER).andExpect(status().isForbidden());
        discover(sessionId, player, mission.evidence(LEDGER)).andExpect(status().isConflict());

        assertEquals(mission.node(FOYER), currentNode(sessionId, player));
        assertTrue(puzzleProgressRepository
                .findBySessionIdAndPuzzleId(sessionId, mission.puzzle(ARCHIVE_PUZZLE))
                .isEmpty());
        assertTrue(storedDiscoveredEvidence(sessionId).isEmpty());

        answerAndRead(sessionId, player, mission.puzzle(FOYER_PUZZLE), FOYER_ANSWER);
        moveTo(sessionId, player, mission.node(ARCHIVE));
        discoverEvidence(sessionId, player, mission.evidence(LEDGER));
        answerAndRead(sessionId, player, mission.puzzle(ARCHIVE_PUZZLE), ARCHIVE_ANSWER);

        assertEquals("COMPLETED", nodeState(sessionId, player, ARCHIVE).progressStatus());
        assertFalse(isUnlocked(sessionId, player, VAULT));

        move(sessionId, player, mission.node(VAULT))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(
                        "This room is locked. Complete the required unlock conditions first."
                ));

        answer(sessionId, player, mission.puzzle(FINAL_PUZZLE), FINAL_ANSWER).andExpect(status().isForbidden());

        assertEquals(mission.node(ARCHIVE), currentNode(sessionId, player));
        assertEquals("ACTIVE", sessionStatus(sessionId, player));
        assertTrue(puzzleProgressRepository
                .findBySessionIdAndPuzzleId(sessionId, mission.puzzle(FINAL_PUZZLE))
                .isEmpty());
    }

    private FinalState playWestArchiveFirst(UUID sessionId, UUID player) throws Exception {
        assertStartState(sessionId, player);

        answerAndRead(sessionId, player, mission.puzzle(FOYER_PUZZLE), FOYER_ANSWER);
        assertBranchesUnlocked(sessionId, player);

        moveTo(sessionId, player, mission.node(ARCHIVE));
        discoverEvidence(sessionId, player, mission.evidence(LEDGER));
        answerAndRead(sessionId, player, mission.puzzle(ARCHIVE_PUZZLE), ARCHIVE_ANSWER);

        assertEquals("COMPLETED", nodeState(sessionId, player, ARCHIVE).progressStatus());
        assertFalse(isUnlocked(sessionId, player, VAULT));

        moveTo(sessionId, player, mission.node(FOYER));
        moveTo(sessionId, player, mission.node(STUDY));
        answerAndRead(sessionId, player, mission.puzzle(STUDY_PUZZLE), STUDY_ANSWER);
        discoverEvidence(sessionId, player, mission.evidence(LETTER));

        assertEquals("COMPLETED", nodeState(sessionId, player, STUDY).progressStatus());
        assertTrue(isUnlocked(sessionId, player, VAULT));

        moveTo(sessionId, player, mission.node(VAULT));

        return solveFinalPuzzle(sessionId, player);
    }

    private FinalState playEastStudyFirst(UUID sessionId, UUID player) throws Exception {
        assertStartState(sessionId, player);

        answerAndRead(sessionId, player, mission.puzzle(FOYER_PUZZLE), FOYER_ANSWER);
        assertBranchesUnlocked(sessionId, player);

        moveTo(sessionId, player, mission.node(STUDY));
        discoverEvidence(sessionId, player, mission.evidence(LETTER));
        answerAndRead(sessionId, player, mission.puzzle(STUDY_PUZZLE), STUDY_ANSWER);

        assertEquals("COMPLETED", nodeState(sessionId, player, STUDY).progressStatus());
        assertFalse(isUnlocked(sessionId, player, VAULT));

        moveTo(sessionId, player, mission.node(FOYER));
        moveTo(sessionId, player, mission.node(ARCHIVE));
        answerAndRead(sessionId, player, mission.puzzle(ARCHIVE_PUZZLE), ARCHIVE_ANSWER);
        discoverEvidence(sessionId, player, mission.evidence(LEDGER));

        assertEquals("COMPLETED", nodeState(sessionId, player, ARCHIVE).progressStatus());
        assertTrue(isUnlocked(sessionId, player, VAULT));

        moveTo(sessionId, player, mission.node(VAULT));

        return solveFinalPuzzle(sessionId, player);
    }

    private void assertStartState(UUID sessionId, UUID player) throws Exception {
        Map<String, NodeState> states = nodeStates(getMap(sessionId, player));

        assertEquals(new NodeState("IN_PROGRESS", true), states.get(FOYER));
        assertFalse(states.get(ARCHIVE).unlocked());
        assertFalse(states.get(STUDY).unlocked());
        assertFalse(states.get(VAULT).unlocked());
        assertEquals(mission.node(FOYER), currentNode(sessionId, player));
    }

    private void assertBranchesUnlocked(UUID sessionId, UUID player) throws Exception {
        Map<String, NodeState> states = nodeStates(getMap(sessionId, player));

        assertEquals("COMPLETED", states.get(FOYER).progressStatus());
        assertTrue(states.get(ARCHIVE).unlocked());
        assertTrue(states.get(STUDY).unlocked());
        assertFalse(states.get(VAULT).unlocked());
    }

    private FinalState solveFinalPuzzle(UUID sessionId, UUID player) throws Exception {
        String result = answerAndRead(sessionId, player, mission.puzzle(FINAL_PUZZLE), FINAL_ANSWER);

        assertTrue(JsonPath.<Boolean>read(result, "$.correct"));
        assertTrue(JsonPath.<Boolean>read(result, "$.missionCompleted"));

        String results = getResults(sessionId, player);
        List<Object> solvedPuzzles = JsonPath.read(results, "$.solvedPuzzles");
        List<Object> discoveredEvidence = JsonPath.read(results, "$.discoveredEvidence");

        return new FinalState(
                sessionStatus(sessionId, player),
                nodeStates(getMap(sessionId, player)),
                journalTitles(sessionId, player),
                solvedPuzzles.size(),
                discoveredEvidence.size()
        );
    }

    private void assertMissionCompleted(FinalState state) {
        assertEquals("COMPLETED", state.status());
        assertEquals(4, state.solvedPuzzleCount());
        assertEquals(2, state.discoveredEvidenceCount());

        for (String room : List.of(FOYER, ARCHIVE, STUDY, VAULT)) {
            assertEquals(new NodeState("COMPLETED", true), state.nodeStates().get(room), room);
        }
    }

    private record FinalState(
            String status,
            Map<String, NodeState> nodeStates,
            List<String> journalTitles,
            int solvedPuzzleCount,
            int discoveredEvidenceCount
    ) {
    }
}
