package com.escapehub.escapehub.puzzle.collaborative;

import com.escapehub.escapehub.mission.progression.entity.NodeProgressStatus;
import com.escapehub.escapehub.mission.session.entity.ParticipationStatus;
import com.escapehub.escapehub.mission.session.service.SessionException;
import com.escapehub.escapehub.puzzle.collaborative.entity.SessionPuzzleAssignment;
import com.escapehub.escapehub.puzzle.dto.CollaborativeContributionAnswerResponse;
import com.escapehub.escapehub.puzzle.dto.CollaborativeContributionResponse;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class CollaborativeSessionReconnectionTest extends CollaborativeIntegrationSupport {

    @Test
    void disconnectedPlayerKeepsSolvedContributionAndTeamProgress() {
        Fixture fixture = teamFixture(2, 2);
        activate(fixture);

        UUID playerA = fixture.player(0);
        UUID playerB = fixture.player(1);

        submit(fixture, playerA, "wrong");
        submitCorrect(fixture, playerA);
        setParticipation(fixture, playerA, ParticipationStatus.LEFT);

        SessionPuzzleAssignment assignmentA = requireAssignment(fixture, playerA);

        assertTrue(assignmentA.isSolved());
        assertEquals(2, assignmentA.getAttemptsUsed());

        CollaborativeContributionResponse teammateView = contributionOf(fixture, playerB);

        assertEquals(1, teammateView.completedContributions());
        assertFalse(teammateView.puzzleSolved());
        assertEquals(2, assignments(fixture).size());
    }

    @Test
    void teammateCanFinishThePuzzleAfterAPlayerDisconnects() {
        Fixture fixture = teamFixture(2, 2);
        activate(fixture);

        UUID playerA = fixture.player(0);
        UUID playerB = fixture.player(1);

        submitCorrect(fixture, playerA);
        setParticipation(fixture, playerA, ParticipationStatus.LEFT);

        CollaborativeContributionAnswerResponse last = submitCorrect(fixture, playerB);

        assertTrue(last.puzzleSolved());
        assertTrue(progress(fixture).orElseThrow().isSolved());
        assertEquals(NodeProgressStatus.COMPLETED, roomStatus(fixture).orElseThrow());
    }

    @Test
    void disconnectedPlayerCannotSubmitUntilReconnected() {
        Fixture fixture = teamFixture(2, 2);
        activate(fixture);

        UUID playerA = fixture.player(0);
        String answer = correctAnswerFor(fixture, playerA);

        setParticipation(fixture, playerA, ParticipationStatus.LEFT);

        assertRejected(
                SessionException.Reason.FORBIDDEN_ACTION,
                () -> submit(fixture, playerA, answer)
        );

        assertEquals(0, requireAssignment(fixture, playerA).getAttemptsUsed());
        assertTrue(progress(fixture).isEmpty());

        setParticipation(fixture, playerA, ParticipationStatus.ACTIVE);

        CollaborativeContributionAnswerResponse response = submit(fixture, playerA, answer);

        assertTrue(response.correct());
        assertEquals(1, response.attemptsUsed());
    }

    @Test
    void reconnectedPlayerRecoversTheSameAssignmentAndAttempts() {
        Fixture fixture = teamFixture(2, 2);
        activate(fixture);

        UUID playerA = fixture.player(0);
        UUID originalContribution = requireAssignment(fixture, playerA).getContributionId();

        submit(fixture, playerA, "first guess");
        submit(fixture, playerA, "second guess");
        setParticipation(fixture, playerA, ParticipationStatus.LEFT);

        CollaborativeContributionResponse whileAway = contributionOf(fixture, playerA);

        assertEquals(originalContribution, whileAway.contribution().id());
        assertEquals(2, whileAway.attemptsUsed());
        assertFalse(whileAway.solved());

        setParticipation(fixture, playerA, ParticipationStatus.ACTIVE);

        CollaborativeContributionResponse afterReconnect = contributionOf(fixture, playerA);

        assertEquals(originalContribution, afterReconnect.contribution().id());
        assertEquals(2, afterReconnect.attemptsUsed());

        CollaborativeContributionAnswerResponse solved = submitCorrect(fixture, playerA);

        assertTrue(solved.correct());
        assertEquals(3, solved.attemptsUsed());
        assertEquals(originalContribution, solved.contributionId());
        assertEquals(2, assignments(fixture).size());
    }

    @Test
    void reconnectingWithoutAStatusChangeReturnsTheStoredAssignment() {
        Fixture fixture = teamFixture(3, 3);
        activate(fixture);

        Set<UUID> before = assignments(fixture).stream()
                .map(SessionPuzzleAssignment::getId)
                .collect(Collectors.toSet());
        long version = reloadSession(fixture).getStateVersion();

        for (UUID player : fixture.players()) {
            CollaborativeContributionResponse view = contributionOf(fixture, player);

            assertEquals(
                    requireAssignment(fixture, player).getContributionId(),
                    view.contribution().id()
            );
        }

        Set<UUID> after = assignments(fixture).stream()
                .map(SessionPuzzleAssignment::getId)
                .collect(Collectors.toSet());

        assertEquals(before, after);
        assertEquals(version, reloadSession(fixture).getStateVersion());
    }

    @Test
    void playerWhoLeftBeforeActivationIsNotGivenAContribution() {
        Fixture fixture = teamFixture(3, 2);

        UUID playerA = fixture.player(0);
        UUID playerB = fixture.player(1);
        UUID playerC = fixture.player(2);

        setParticipation(fixture, playerC, ParticipationStatus.LEFT);

        contributionOf(fixture, playerA);

        assertEquals(
                Set.of(playerA, playerB),
                assignments(fixture).stream()
                        .map(SessionPuzzleAssignment::getUserId)
                        .collect(Collectors.toSet())
        );

        setParticipation(fixture, playerC, ParticipationStatus.ACTIVE);

        assertRejected(
                SessionException.Reason.FORBIDDEN_ACTION,
                () -> contributionOf(fixture, playerC)
        );
        assertEquals(2, assignments(fixture).size());
    }

    @Test
    void activationWaitsUntilEnoughPlayersAreConnected() {
        Fixture fixture = teamFixture(2, 2);

        UUID playerA = fixture.player(0);
        UUID playerB = fixture.player(1);

        setParticipation(fixture, playerB, ParticipationStatus.LEFT);

        assertRejected(
                SessionException.Reason.NOT_ENOUGH_PARTICIPANTS,
                () -> contributionOf(fixture, playerA)
        );
        assertTrue(assignments(fixture).isEmpty());

        assertRejected(
                SessionException.Reason.FORBIDDEN_ACTION,
                () -> contributionOf(fixture, playerB)
        );

        setParticipation(fixture, playerB, ParticipationStatus.ACTIVE);

        CollaborativeContributionResponse response = contributionOf(fixture, playerA);

        assertNotNull(response.contribution());
        assertEquals(2, assignments(fixture).size());
        assertTrue(assignmentOf(fixture, playerB).isPresent());
    }
}
