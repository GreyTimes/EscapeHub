package com.escapehub.escapehub.puzzle.collaborative;

import com.escapehub.escapehub.mission.progression.entity.NodeProgressStatus;
import com.escapehub.escapehub.mission.session.entity.MissionSession;
import com.escapehub.escapehub.mission.session.entity.MissionSessionStatus;
import com.escapehub.escapehub.mission.session.entity.SessionMode;
import com.escapehub.escapehub.puzzle.collaborative.entity.SessionPuzzleAssignment;
import com.escapehub.escapehub.puzzle.dto.CollaborativeContributionAnswerResponse;
import com.escapehub.escapehub.puzzle.dto.CollaborativeContributionResponse;
import com.escapehub.escapehub.puzzle.entity.SessionPuzzleProgress;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class CollaborativeConcurrentSubmissionTest extends CollaborativeIntegrationSupport {

    @Test
    void simultaneousFirstAccessByThreePlayersCreatesOneAssignmentSet()
            throws Exception {

        Fixture fixture = teamFixture(3, 3);
        long versionBefore = reloadSession(fixture).getStateVersion();

        List<Callable<CollaborativeContributionResponse>> tasks = new ArrayList<>();

        for (UUID player : fixture.players()) {
            tasks.add(() -> contributionOf(fixture, player));
        }

        List<CollaborativeContributionResponse> responses = valuesOf(runConcurrently(tasks));

        assertEquals(3, responses.stream()
                .map(response -> response.contribution().id())
                .distinct()
                .count());

        List<SessionPuzzleAssignment> assignments = assignments(fixture);

        assertEquals(3, assignments.size());
        assertEquals(3, assignments.stream()
                .map(SessionPuzzleAssignment::getUserId)
                .distinct()
                .count());
        assertEquals(3, assignments.stream()
                .map(SessionPuzzleAssignment::getContributionId)
                .distinct()
                .count());
        assertEquals(versionBefore + 1, reloadSession(fixture).getStateVersion());
    }

    @Test
    void threePlayersSubmittingAtOnceCompleteThePuzzleExactlyOnce()
            throws Exception {

        Fixture fixture = teamFixture(3, 3);
        activate(fixture);

        long versionBefore = reloadSession(fixture).getStateVersion();
        List<Callable<CollaborativeContributionAnswerResponse>> tasks = new ArrayList<>();

        for (UUID player : fixture.players()) {
            String answer = correctAnswerFor(fixture, player);
            tasks.add(() -> submit(fixture, player, answer));
        }

        List<CollaborativeContributionAnswerResponse> responses = valuesOf(runConcurrently(tasks));

        assertTrue(responses.stream().allMatch(CollaborativeContributionAnswerResponse::correct));
        assertTrue(responses.stream().allMatch(CollaborativeContributionAnswerResponse::contributionSolved));
        assertEquals(1, responses.stream()
                .filter(CollaborativeContributionAnswerResponse::puzzleSolved)
                .count());
        assertEquals(
                List.of(1, 2, 3),
                responses.stream()
                        .map(CollaborativeContributionAnswerResponse::completedContributions)
                        .sorted()
                        .toList()
        );

        SessionPuzzleProgress progress = progress(fixture).orElseThrow();

        assertTrue(progress.isSolved());
        assertEquals(3, progress.getAttemptsUsed());
        assertTrue(assignments(fixture).stream().allMatch(SessionPuzzleAssignment::isSolved));
        assertEquals(NodeProgressStatus.COMPLETED, roomStatus(fixture).orElseThrow());
        assertEquals(versionBefore + 3, reloadSession(fixture).getStateVersion());
    }

    @Test
    void duplicateSimultaneousSubmissionsFromOnePlayerCountOneAttempt()
            throws Exception {

        Fixture fixture = teamFixture(2, 2);
        activate(fixture);

        UUID player = fixture.player(0);
        String answer = correctAnswerFor(fixture, player);

        List<CollaborativeContributionAnswerResponse> responses = valuesOf(runConcurrently(List.of(
                () -> submit(fixture, player, answer),
                () -> submit(fixture, player, answer)
        )));

        assertTrue(responses.stream().allMatch(CollaborativeContributionAnswerResponse::contributionSolved));
        assertTrue(responses.stream().allMatch(response -> response.attemptsUsed() == 1));
        assertEquals(1, responses.stream()
                .filter(response -> response.message().equals("Your contribution is already solved."))
                .count());

        assertEquals(1, requireAssignment(fixture, player).getAttemptsUsed());
        assertEquals(1, progress(fixture).orElseThrow().getAttemptsUsed());
        assertFalse(progress(fixture).orElseThrow().isSolved());
    }

    @Test
    void simultaneousWrongAndCorrectAnswersStayIndependent()
            throws Exception {

        Fixture fixture = teamFixture(2, 2);
        activate(fixture);

        UUID playerA = fixture.player(0);
        UUID playerB = fixture.player(1);
        String answerB = correctAnswerFor(fixture, playerB);

        List<CollaborativeContributionAnswerResponse> responses = valuesOf(runConcurrently(List.of(
                () -> submit(fixture, playerA, "not even close"),
                () -> submit(fixture, playerB, answerB)
        )));

        assertFalse(responses.get(0).correct());
        assertTrue(responses.get(1).correct());

        SessionPuzzleAssignment assignmentA = requireAssignment(fixture, playerA);
        SessionPuzzleAssignment assignmentB = requireAssignment(fixture, playerB);

        assertEquals(1, assignmentA.getAttemptsUsed());
        assertFalse(assignmentA.isSolved());
        assertEquals(1, assignmentB.getAttemptsUsed());
        assertTrue(assignmentB.isSolved());

        SessionPuzzleProgress progress = progress(fixture).orElseThrow();

        assertEquals(2, progress.getAttemptsUsed());
        assertFalse(progress.isSolved());
        assertTrue(roomStatus(fixture).isEmpty());
    }

    @Test
    void manyRetriesAtOnceAreAllCounted() throws Exception {
        Fixture fixture = teamFixture(2, 2);
        activate(fixture);

        UUID playerA = fixture.player(0);
        UUID playerB = fixture.player(1);
        List<Callable<CollaborativeContributionAnswerResponse>> tasks = new ArrayList<>();

        for (int i = 0; i < 4; i++) {
            String guessA = "guess A " + i;
            String guessB = "guess B " + i;
            tasks.add(() -> submit(fixture, playerA, guessA));
            tasks.add(() -> submit(fixture, playerB, guessB));
        }

        List<CollaborativeContributionAnswerResponse> responses = valuesOf(runConcurrently(tasks));

        assertTrue(responses.stream().noneMatch(CollaborativeContributionAnswerResponse::correct));
        assertEquals(4, requireAssignment(fixture, playerA).getAttemptsUsed());
        assertEquals(4, requireAssignment(fixture, playerB).getAttemptsUsed());
        assertEquals(8, progress(fixture).orElseThrow().getAttemptsUsed());
    }

    @Test
    void simultaneousLastAnswersOnTheFinalPuzzleCompleteTheMissionOnce()
            throws Exception {

        Fixture fixture = fixture(SessionMode.TEAM, 2, 2, true);
        activate(fixture);

        UUID playerA = fixture.player(0);
        UUID playerB = fixture.player(1);
        String answerA = correctAnswerFor(fixture, playerA);
        String answerB = correctAnswerFor(fixture, playerB);

        List<CollaborativeContributionAnswerResponse> responses = valuesOf(runConcurrently(List.of(
                () -> submit(fixture, playerA, answerA),
                () -> submit(fixture, playerB, answerB)
        )));

        assertEquals(1, responses.stream()
                .filter(CollaborativeContributionAnswerResponse::missionCompleted)
                .count());

        MissionSession session = reloadSession(fixture);

        assertEquals(MissionSessionStatus.COMPLETED, session.getStatus());
        assertTrue(progress(fixture).orElseThrow().isSolved());
    }
}
