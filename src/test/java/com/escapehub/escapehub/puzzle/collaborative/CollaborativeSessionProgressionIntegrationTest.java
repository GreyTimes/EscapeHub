package com.escapehub.escapehub.puzzle.collaborative;

import com.escapehub.escapehub.mission.progression.entity.NodeProgressStatus;
import com.escapehub.escapehub.mission.session.entity.MissionSession;
import com.escapehub.escapehub.mission.session.entity.MissionSessionStatus;
import com.escapehub.escapehub.mission.session.entity.ParticipationStatus;
import com.escapehub.escapehub.mission.session.entity.SessionMode;
import com.escapehub.escapehub.mission.session.service.SessionException;
import com.escapehub.escapehub.puzzle.dto.CollaborativeContributionAnswerResponse;
import com.escapehub.escapehub.puzzle.dto.PuzzleAnswerResponse;
import com.escapehub.escapehub.puzzle.dto.PuzzleResponse;
import com.escapehub.escapehub.puzzle.entity.Puzzle;
import com.escapehub.escapehub.puzzle.entity.PuzzleType;
import com.escapehub.escapehub.puzzle.entity.SessionPuzzleProgress;
import com.escapehub.escapehub.puzzle.service.PuzzleService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class CollaborativeSessionProgressionIntegrationTest extends CollaborativeIntegrationSupport {

    @Autowired
    private PuzzleService puzzleService;

    @Test
    void soloSessionCannotActivateOrSolveCollaborativePuzzle() {
        Fixture fixture = fixture(SessionMode.SOLO, 1, 2, false);
        UUID player = fixture.player(0);
        Puzzle question = createQuestionPuzzle(fixture, "door-word", "Lantern");

        assertRejected(
                SessionException.Reason.FORBIDDEN_ACTION,
                () -> contributionOf(fixture, player)
        );
        assertRejected(
                SessionException.Reason.FORBIDDEN_ACTION,
                () -> submit(fixture, player, "1894")
        );
        assertRejected(
                SessionException.Reason.PUZZLE_NOT_AVAILABLE_IN_SESSION,
                () -> puzzleService.submitAnswer(
                        fixture.sessionId(),
                        fixture.puzzleId(),
                        "1894",
                        player
                )
        );

        List<PuzzleResponse> visible = puzzleService.getPuzzlesForNode(
                fixture.sessionId(),
                fixture.node().getId(),
                player
        );

        assertEquals(List.of(question.getId()), visible.stream().map(PuzzleResponse::id).toList());
        assertTrue(assignments(fixture).isEmpty());
        assertTrue(progress(fixture).isEmpty());
        assertTrue(reloadSession(fixture).isActive());
    }

    @Test
    void soloSessionStillSolvesOrdinaryPuzzlesInTheSameRoom() {
        Fixture fixture = fixture(SessionMode.SOLO, 1, 2, false);
        UUID player = fixture.player(0);
        Puzzle question = createQuestionPuzzle(fixture, "door-word", "Lantern");

        PuzzleAnswerResponse response = puzzleService.submitAnswer(
                fixture.sessionId(),
                question.getId(),
                " lantern ",
                player
        );

        assertTrue(response.correct());
        assertTrue(response.solved());
        assertTrue(progress(fixture).isEmpty());
        assertTrue(assignments(fixture).isEmpty());
    }

    @Test
    void finalCollaborativePuzzleCompletesTheMissionForTheWholeTeam() {
        Fixture fixture = fixture(SessionMode.TEAM, 3, 2, true);
        activate(fixture);

        List<UUID> assigned = assignments(fixture).stream()
                .map(assignment -> assignment.getUserId())
                .toList();

        CollaborativeContributionAnswerResponse first = submitCorrect(fixture, assigned.get(0));

        assertFalse(first.missionCompleted());
        assertTrue(reloadSession(fixture).isActive());

        CollaborativeContributionAnswerResponse last = submitCorrect(fixture, assigned.get(1));

        assertTrue(last.puzzleSolved());
        assertTrue(last.missionCompleted());
        assertEquals("Correct! Your team completed the mission.", last.message());

        MissionSession session = reloadSession(fixture);

        assertEquals(MissionSessionStatus.COMPLETED, session.getStatus());
        assertNotNull(session.getCompletedAt());

        for (UUID player : fixture.players()) {
            assertEquals(
                    ParticipationStatus.FINISHED,
                    member(fixture, player).getParticipationStatus()
            );
        }

        assertEquals(NodeProgressStatus.COMPLETED, roomStatus(fixture).orElseThrow());
        assertRejected(
                SessionException.Reason.SESSION_NOT_ACTIVE,
                () -> contributionOf(fixture, assigned.get(0))
        );
    }

    @Test
    void failedFirstSubmissionRollsBackAssignmentCreation() {
        Fixture fixture = fixture(SessionMode.TEAM, 2, 2, true, Set.of("sealed-ledger"));

        long versionBefore = reloadSession(fixture).getStateVersion();

        assertRejected(
                SessionException.Reason.MISSING_REQUIRED_EVIDENCE,
                () -> submit(fixture, fixture.player(0), "1894")
        );

        assertTrue(assignments(fixture).isEmpty());
        assertTrue(progress(fixture).isEmpty());
        assertEquals(versionBefore, reloadSession(fixture).getStateVersion());
    }

    @Test
    void missingEvidenceDoesNotConsumeContributionAttempts() {
        Fixture fixture = fixture(SessionMode.TEAM, 2, 2, true, Set.of("sealed-ledger"));
        activate(fixture);

        UUID player = fixture.player(0);
        String answer = correctAnswerFor(fixture, player);
        long versionAfterActivation = reloadSession(fixture).getStateVersion();

        assertRejected(
                SessionException.Reason.MISSING_REQUIRED_EVIDENCE,
                () -> submit(fixture, player, answer)
        );

        assertEquals(0, requireAssignment(fixture, player).getAttemptsUsed());
        assertFalse(requireAssignment(fixture, player).isSolved());
        assertTrue(progress(fixture).isEmpty());
        assertEquals(versionAfterActivation, reloadSession(fixture).getStateVersion());
        assertTrue(reloadSession(fixture).isActive());
    }

    @Test
    void ordinaryPuzzlesInATeamRoomKeepTheirOwnFlow() {
        Fixture fixture = teamFixture(2, 2);
        Puzzle question = createQuestionPuzzle(fixture, "door-word", "Lantern");
        UUID playerA = fixture.player(0);

        List<PuzzleResponse> visible = puzzleService.getPuzzlesForNode(
                fixture.sessionId(),
                fixture.node().getId(),
                playerA
        );

        assertEquals(
                Set.of(PuzzleType.QUESTION, PuzzleType.COLLABORATIVE),
                Set.copyOf(visible.stream().map(PuzzleResponse::type).toList())
        );

        ResponseStatusException rejected = assertThrows(
                ResponseStatusException.class,
                () -> puzzleService.submitAnswer(
                        fixture.sessionId(),
                        fixture.puzzleId(),
                        "1894",
                        playerA
                )
        );

        assertEquals(HttpStatus.BAD_REQUEST.value(), rejected.getStatusCode().value());
        assertTrue(progress(fixture).isEmpty());

        PuzzleAnswerResponse wrong = puzzleService.submitAnswer(
                fixture.sessionId(),
                question.getId(),
                "Candle",
                playerA
        );
        PuzzleAnswerResponse correct = puzzleService.submitAnswer(
                fixture.sessionId(),
                question.getId(),
                "Lantern",
                playerA
        );

        assertFalse(wrong.correct());
        assertTrue(correct.correct());
        assertEquals(2, correct.attemptsUsed());
        assertEquals(NodeProgressStatus.IN_PROGRESS, roomStatus(fixture).orElseThrow());

        activate(fixture);
        submit(fixture, playerA, "wrong");
        submitCorrect(fixture, playerA);
        submitCorrect(fixture, fixture.player(1));

        SessionPuzzleProgress questionProgress = progressRepository
                .findBySessionIdAndPuzzleId(fixture.sessionId(), question.getId())
                .orElseThrow();

        assertTrue(questionProgress.isSolved());
        assertEquals(playerA, questionProgress.getSolvedByUserId());
        assertEquals(2, questionProgress.getAttemptsUsed());
        assertEquals(3, progress(fixture).orElseThrow().getAttemptsUsed());
        assertEquals(NodeProgressStatus.COMPLETED, roomStatus(fixture).orElseThrow());
    }
}
