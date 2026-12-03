package com.escapehub.escapehub.mission.acceptance;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Tag("acceptance")
class MissionExplorationOrderTest extends AcceptanceTestSupport {

    private ImportedMission mission;

    @BeforeEach
    void setUpMission() {
        externalApisReturnFixtures();
        mission = importNewMission();
    }

    enum Step {
        DISCOVER_LEDGER(ARCHIVE),
        SOLVE_ARCHIVE_PUZZLE(ARCHIVE),
        DISCOVER_LETTER(STUDY),
        SOLVE_STUDY_PUZZLE(STUDY);

        private final String room;

        Step(String room) {
            this.room = room;
        }

        String room() {
            return room;
        }
    }

    static Stream<List<Step>> explorationOrders() {
        return Stream.of(
                List.of(Step.DISCOVER_LEDGER, Step.SOLVE_ARCHIVE_PUZZLE, Step.DISCOVER_LETTER, Step.SOLVE_STUDY_PUZZLE),
                List.of(Step.SOLVE_STUDY_PUZZLE, Step.DISCOVER_LETTER, Step.SOLVE_ARCHIVE_PUZZLE, Step.DISCOVER_LEDGER),
                List.of(Step.DISCOVER_LEDGER, Step.DISCOVER_LETTER, Step.SOLVE_ARCHIVE_PUZZLE, Step.SOLVE_STUDY_PUZZLE),
                List.of(Step.SOLVE_STUDY_PUZZLE, Step.SOLVE_ARCHIVE_PUZZLE, Step.DISCOVER_LETTER, Step.DISCOVER_LEDGER)
        );
    }

    @ParameterizedTest
    @MethodSource("explorationOrders")
    void sameConditionsUnlockTheVaultWhateverTheOrder(List<Step> order) throws Exception {
        UUID player = UUID.randomUUID();
        UUID sessionId = startSoloSession(mission, player);

        answerAndRead(sessionId, player, mission.puzzle(FOYER_PUZZLE), FOYER_ANSWER);

        Set<Step> done = EnumSet.noneOf(Step.class);
        String currentRoom = FOYER;

        for (Step step : order) {
            currentRoom = goTo(sessionId, player, currentRoom, step.room());
            perform(sessionId, player, step);
            done.add(step);

            boolean archiveDone = done.containsAll(Set.of(Step.DISCOVER_LEDGER, Step.SOLVE_ARCHIVE_PUZZLE));
            boolean studyDone = done.containsAll(Set.of(Step.DISCOVER_LETTER, Step.SOLVE_STUDY_PUZZLE));

            Map<String, NodeState> states = nodeStates(getMap(sessionId, player));

            if (archiveDone) {
                assertEquals("COMPLETED", states.get(ARCHIVE).progressStatus(), "archive after " + done);
            }
            if (studyDone) {
                assertEquals("COMPLETED", states.get(STUDY).progressStatus(), "study after " + done);
            }
            if (!archiveDone && currentRoom.equals(ARCHIVE)) {
                assertEquals("IN_PROGRESS", states.get(ARCHIVE).progressStatus(), "archive after " + done);
            }
            if (!studyDone && currentRoom.equals(STUDY)) {
                assertEquals("IN_PROGRESS", states.get(STUDY).progressStatus(), "study after " + done);
            }

            assertEquals(archiveDone && studyDone, states.get(VAULT).unlocked(), "vault unlocked after " + done);
        }

        moveTo(sessionId, player, mission.node(VAULT));
        String result = answerAndRead(sessionId, player, mission.puzzle(FINAL_PUZZLE), FINAL_ANSWER);

        assertTrue(JsonPath.<Boolean>read(result, "$.missionCompleted"));
        assertEquals("COMPLETED", sessionStatus(sessionId, player));
        assertEquals(
                Set.of("Archive Ledger", "Curator's Letter"),
                Set.copyOf(journalTitles(sessionId, player))
        );
    }

    @Test
    void teamMembersShareProgressWhileExploringDifferentBranches() throws Exception {
        UUID leader = UUID.randomUUID();
        UUID partner = UUID.randomUUID();
        UUID sessionId = startTeamSession(mission, leader, partner);

        assertFalse(isUnlocked(sessionId, partner, ARCHIVE));
        move(sessionId, partner, mission.node(ARCHIVE)).andExpect(status().isForbidden());

        answerAndRead(sessionId, leader, mission.puzzle(FOYER_PUZZLE), FOYER_ANSWER);

        Map<String, NodeState> partnerView = nodeStates(getMap(sessionId, partner));
        assertEquals("COMPLETED", partnerView.get(FOYER).progressStatus());
        assertTrue(partnerView.get(ARCHIVE).unlocked());
        assertTrue(partnerView.get(STUDY).unlocked());
        assertFalse(partnerView.get(VAULT).unlocked());

        moveTo(sessionId, leader, mission.node(ARCHIVE));
        moveTo(sessionId, partner, mission.node(STUDY));

        List<String> leaderPosition = JsonPath.read(
                getMap(sessionId, partner),
                "$.players[?(@.userId == '" + leader + "')].currentNodeId"
        );
        assertEquals(List.of(mission.node(ARCHIVE).toString()), leaderPosition);

        discoverEvidence(sessionId, leader, mission.evidence(LEDGER));

        String partnerJournal = getJournal(sessionId, partner);
        assertEquals(List.of("Archive Ledger"), JsonPath.<List<String>>read(partnerJournal, "$[*].title"));
        assertEquals(leader.toString(), JsonPath.<String>read(partnerJournal, "$[0].discoveredByUserId"));

        answerAndRead(sessionId, partner, mission.puzzle(STUDY_PUZZLE), STUDY_ANSWER);
        discoverEvidence(sessionId, partner, mission.evidence(LETTER));

        Map<String, NodeState> leaderView = nodeStates(getMap(sessionId, leader));
        assertEquals("COMPLETED", leaderView.get(STUDY).progressStatus());
        assertEquals("IN_PROGRESS", leaderView.get(ARCHIVE).progressStatus());
        assertFalse(leaderView.get(VAULT).unlocked());

        answerAndRead(sessionId, leader, mission.puzzle(ARCHIVE_PUZZLE), ARCHIVE_ANSWER);

        assertTrue(isUnlocked(sessionId, partner, VAULT));
        assertTrue(isUnlocked(sessionId, leader, VAULT));
        assertEquals(nodeStates(getMap(sessionId, leader)), nodeStates(getMap(sessionId, partner)));
        assertEquals(journalTitles(sessionId, leader), journalTitles(sessionId, partner));

        moveTo(sessionId, partner, mission.node(VAULT));
        String result = answerAndRead(sessionId, partner, mission.puzzle(FINAL_PUZZLE), FINAL_ANSWER);
        assertTrue(JsonPath.<Boolean>read(result, "$.missionCompleted"));

        assertEquals("COMPLETED", sessionStatus(sessionId, leader));
        assertEquals("COMPLETED", sessionStatus(sessionId, partner));

        String results = getResults(sessionId, leader);
        assertEquals(List.of(2), JsonPath.<List<Integer>>read(
                results,
                "$.playerContributions[?(@.userId == '" + leader + "')].puzzlesSolved"
        ));
        assertEquals(List.of(2), JsonPath.<List<Integer>>read(
                results,
                "$.playerContributions[?(@.userId == '" + partner + "')].puzzlesSolved"
        ));
        assertEquals(List.of(1), JsonPath.<List<Integer>>read(
                results,
                "$.playerContributions[?(@.userId == '" + leader + "')].evidenceDiscovered"
        ));
        assertEquals(List.of(1), JsonPath.<List<Integer>>read(
                results,
                "$.playerContributions[?(@.userId == '" + partner + "')].evidenceDiscovered"
        ));
    }

    private String goTo(UUID sessionId, UUID player, String currentRoom, String targetRoom) throws Exception {
        if (currentRoom.equals(targetRoom)) {
            return currentRoom;
        }

        if (!currentRoom.equals(FOYER)) {
            moveTo(sessionId, player, mission.node(FOYER));
        }

        moveTo(sessionId, player, mission.node(targetRoom));
        return targetRoom;
    }

    private void perform(UUID sessionId, UUID player, Step step) throws Exception {
        switch (step) {
            case DISCOVER_LEDGER -> discoverEvidence(sessionId, player, mission.evidence(LEDGER));
            case SOLVE_ARCHIVE_PUZZLE -> answerAndRead(sessionId, player, mission.puzzle(ARCHIVE_PUZZLE), ARCHIVE_ANSWER);
            case DISCOVER_LETTER -> discoverEvidence(sessionId, player, mission.evidence(LETTER));
            case SOLVE_STUDY_PUZZLE -> answerAndRead(sessionId, player, mission.puzzle(STUDY_PUZZLE), STUDY_ANSWER);
        }
    }
}
