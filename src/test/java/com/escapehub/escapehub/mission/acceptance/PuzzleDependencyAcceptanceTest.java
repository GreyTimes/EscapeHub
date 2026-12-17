package com.escapehub.escapehub.mission.acceptance;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Tag("acceptance")
class PuzzleDependencyAcceptanceTest extends AcceptanceTestSupport {

    private ImportedMission mission;

    @BeforeEach
    void setUpMission() {
        externalApisReturnFixtures();
        mission = importNewDependencyMission();
    }

    @Test
    void finalPuzzleRemainsLockedUntilAllRequiredPuzzlesAreSolved() throws Exception {
        UUID player = UUID.randomUUID();
        UUID sessionId = startSoloSession(mission, player);

        // Complete the foyer.
        answerAndRead(
                sessionId, player,
                mission.puzzle("foyer-plaque"),
                "1887"
        );

        // Complete the archive branch.
        moveTo(sessionId, player, mission.node("archive"));

        discoverEvidence(sessionId, player, mission.evidence("archive-ledger"));

        answerAndRead(
                sessionId, player,
                mission.puzzle("archive-author"),
                "Q35610"
        );

        // The vault is accessible, but its final puzzle must remain locked.
        moveTo(sessionId, player, mission.node("vault"));

        getPuzzles(sessionId, player, mission.node("vault"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].unlocked").value(false));

        // Direct backend requests must not bypass the dependency.
        answer(
                sessionId, player,
                mission.puzzle("vault-final"),
                "BASKERVILLE-1887"
        ).andExpect(status().isForbidden());

        // Return through the archive to reach the study.
        moveTo(sessionId, player, mission.node("archive"));
        moveTo(sessionId, player, mission.node("foyer"));
        moveTo(sessionId, player, mission.node("study"));

        discoverEvidence(sessionId, player, mission.evidence("study-letter"));

        answerAndRead(
                sessionId, player,
                mission.puzzle("study-book"),
                "Arthur Conan Doyle"
        );

        // Both dependencies are now solved.
        moveTo(sessionId, player, mission.node("vault"));

        getPuzzles(sessionId, player, mission.node("vault"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].unlocked").value(true));

        // The final answer should now be accepted.
        answerAndRead(
                sessionId, player,
                mission.puzzle("vault-final"),
                "BASKERVILLE-1887"
        );
    }

    @Test
    void teamFinalPuzzleUnlocksWhenDifferentPlayersSolveAllDependencies() throws Exception {
        UUID leader = UUID.randomUUID();
        UUID secondPlayer = UUID.randomUUID();

        UUID sessionId = startTeamSession(mission, leader, secondPlayer);

        // Complete the foyer.
        answerAndRead(
                sessionId, leader,
                mission.puzzle("foyer-plaque"),
                "1887"
        );

        // The leader completes the archive branch.
        moveTo(sessionId, leader, mission.node("archive"));

        discoverEvidence(sessionId, leader, mission.evidence("archive-ledger"));

        answerAndRead(
                sessionId, leader,
                mission.puzzle("archive-author"),
                "Q35610"
        );

        // The vault is accessible, but must remain locked
        // because the study puzzle has not been solved yet.
        moveTo(sessionId, leader, mission.node("vault"));

        getPuzzles(sessionId, leader, mission.node("vault"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].unlocked").value(false));

        // The second player completes the study branch.
        moveTo(sessionId, secondPlayer, mission.node("study"));

        discoverEvidence(sessionId, secondPlayer, mission.evidence("study-letter"));

        answerAndRead(
                sessionId, secondPlayer,
                mission.puzzle("study-book"),
                "Arthur Conan Doyle"
        );

        // The leader is still in the vault.
        // Player Two has now solved the second dependency, so the final
        // puzzle should become unlocked without requiring another movement.
        getPuzzles(sessionId, leader, mission.node("vault"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].unlocked").value(true));

        // The leader can now complete the final puzzle.
        answerAndRead(
                sessionId, leader,
                mission.puzzle("vault-final"),
                "BASKERVILLE-1887"
        );
    }
}