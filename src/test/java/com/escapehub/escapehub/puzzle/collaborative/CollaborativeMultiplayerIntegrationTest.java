package com.escapehub.escapehub.puzzle.collaborative;

import com.escapehub.escapehub.mission.map.entity.MissionNode;
import com.escapehub.escapehub.mission.progression.entity.NodeProgressStatus;
import com.escapehub.escapehub.mission.session.service.SessionException;
import com.escapehub.escapehub.puzzle.collaborative.entity.SessionPuzzleAssignment;
import com.escapehub.escapehub.puzzle.collaborative.entity.SessionPuzzleAssignmentStatus;
import com.escapehub.escapehub.puzzle.dto.CollaborativeContributionAnswerResponse;
import com.escapehub.escapehub.puzzle.dto.CollaborativeContributionResponse;
import com.escapehub.escapehub.puzzle.entity.SessionPuzzleProgress;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class CollaborativeMultiplayerIntegrationTest extends CollaborativeIntegrationSupport {

    @Test
    void assignsExactlyTheRequiredNumberOfPlayersInALargerTeam() {
        Fixture fixture = teamFixture(4, 3);

        activate(fixture);

        List<SessionPuzzleAssignment> assignments = assignments(fixture);

        assertEquals(3, assignments.size());
        assertEquals(3, assignments.stream()
                .map(SessionPuzzleAssignment::getUserId)
                .distinct()
                .count());
        assertEquals(
                fixture.contributions().stream()
                        .map(contribution -> contribution.getId())
                        .collect(Collectors.toSet()),
                assignments.stream()
                        .map(SessionPuzzleAssignment::getContributionId)
                        .collect(Collectors.toSet())
        );
        assertTrue(assignments.stream().allMatch(assignment ->
                assignment.getStatus() == SessionPuzzleAssignmentStatus.ASSIGNED
                        && assignment.getAttemptsUsed() == 0
        ));
    }

    @Test
    void playerLeftOutOfAFullAssignmentCannotTakeAContribution() {
        Fixture fixture = teamFixture(4, 3);

        activate(fixture);

        Set<UUID> assignedPlayers = assignments(fixture).stream()
                .map(SessionPuzzleAssignment::getUserId)
                .collect(Collectors.toSet());

        UUID unassigned = fixture.players().stream()
                .filter(player -> !assignedPlayers.contains(player))
                .findFirst()
                .orElseThrow();

        assertRejected(
                SessionException.Reason.FORBIDDEN_ACTION,
                () -> contributionOf(fixture, unassigned)
        );
        assertRejected(
                SessionException.Reason.FORBIDDEN_ACTION,
                () -> submit(fixture, unassigned, "1894")
        );

        assertEquals(3, assignments(fixture).size());
        assertTrue(assignmentOf(fixture, unassigned).isEmpty());
        assertTrue(progress(fixture).isEmpty());
    }

    @Test
    void requestingPlayerAlwaysReceivesAContribution() {
        for (int index = 0; index < 3; index++) {
            Fixture fresh = teamFixture(3, 2);
            UUID requester = fresh.player(index);

            CollaborativeContributionResponse response = contributionOf(fresh, requester);

            assertNotNull(response.contribution());
            assertEquals(
                    requireAssignment(fresh, requester).getContributionId(),
                    response.contribution().id()
            );
            assertEquals(2, assignments(fresh).size());
        }
    }

    @Test
    void eachPlayerOnlySeesTheirOwnContribution() {
        Fixture fixture = teamFixture(3, 3);

        List<CollaborativeContributionResponse> responses = fixture.players().stream()
                .map(player -> contributionOf(fixture, player))
                .toList();

        assertEquals(3, responses.stream()
                .map(response -> response.contribution().id())
                .distinct()
                .count());

        for (int i = 0; i < fixture.players().size(); i++) {
            UUID player = fixture.player(i);

            assertEquals(
                    requireAssignment(fixture, player).getContributionId(),
                    responses.get(i).contribution().id()
            );
        }
    }

    @Test
    void wrongAnswerIsRejectedWithoutAffectingTeammates() {
        Fixture fixture = teamFixture(2, 2);
        activate(fixture);

        UUID playerA = fixture.player(0);
        UUID playerB = fixture.player(1);

        CollaborativeContributionAnswerResponse response =
                submit(fixture, playerA, correctAnswerOfAnotherPlayer(fixture, playerA));

        assertFalse(response.correct());
        assertFalse(response.contributionSolved());
        assertFalse(response.puzzleSolved());
        assertEquals(1, response.attemptsUsed());
        assertEquals(0, response.completedContributions());
        assertEquals("Wrong answer. Try again.", response.message());

        assertFalse(requireAssignment(fixture, playerA).isSolved());
        assertEquals(1, requireAssignment(fixture, playerA).getAttemptsUsed());
        assertEquals(0, requireAssignment(fixture, playerB).getAttemptsUsed());
        assertFalse(requireAssignment(fixture, playerB).isSolved());

        SessionPuzzleProgress progress = progress(fixture).orElseThrow();
        assertFalse(progress.isSolved());
        assertEquals(1, progress.getAttemptsUsed());
        assertTrue(roomStatus(fixture).isEmpty());
    }

    @Test
    void playersRetryIndependently() {
        Fixture fixture = teamFixture(2, 2);
        activate(fixture);

        UUID playerA = fixture.player(0);
        UUID playerB = fixture.player(1);

        submit(fixture, playerA, "first guess");
        submit(fixture, playerA, "second guess");

        CollaborativeContributionAnswerResponse responseB = submitCorrect(fixture, playerB);

        assertTrue(responseB.correct());
        assertEquals(1, responseB.attemptsUsed());
        assertFalse(responseB.puzzleSolved());

        CollaborativeContributionAnswerResponse responseA = submitCorrect(fixture, playerA);

        assertTrue(responseA.correct());
        assertEquals(3, responseA.attemptsUsed());
        assertTrue(responseA.puzzleSolved());

        assertEquals(3, requireAssignment(fixture, playerA).getAttemptsUsed());
        assertEquals(1, requireAssignment(fixture, playerB).getAttemptsUsed());
        assertEquals(4, progress(fixture).orElseThrow().getAttemptsUsed());
    }

    @Test
    void solvedContributionStaysSolvedAfterLaterSubmissions() {
        Fixture fixture = teamFixture(2, 2);
        activate(fixture);

        UUID playerA = fixture.player(0);

        submitCorrect(fixture, playerA);

        SessionPuzzleAssignment solved = requireAssignment(fixture, playerA);
        Instant solvedAt = solved.getSolvedAt();

        CollaborativeContributionAnswerResponse repeated =
                submit(fixture, playerA, "a completely different answer");

        assertTrue(repeated.correct());
        assertTrue(repeated.contributionSolved());
        assertEquals(1, repeated.attemptsUsed());
        assertEquals("Your contribution is already solved.", repeated.message());

        SessionPuzzleAssignment afterRepeat = requireAssignment(fixture, playerA);

        assertEquals(SessionPuzzleAssignmentStatus.SOLVED, afterRepeat.getStatus());
        assertEquals(1, afterRepeat.getAttemptsUsed());
        assertNotNull(solvedAt);
        assertEquals(solvedAt, afterRepeat.getSolvedAt());
        assertEquals(1, progress(fixture).orElseThrow().getAttemptsUsed());
    }

    @Test
    void puzzleStaysOpenWhileContributionsArePending() {
        Fixture fixture = teamFixture(3, 3);
        activate(fixture);

        CollaborativeContributionAnswerResponse first = submitCorrect(fixture, fixture.player(0));
        CollaborativeContributionAnswerResponse second = submitCorrect(fixture, fixture.player(1));

        assertFalse(first.puzzleSolved());
        assertFalse(second.puzzleSolved());
        assertEquals(2, second.completedContributions());
        assertEquals(3, second.totalContributions());
        assertEquals("Correct! Your contribution is complete.", second.message());

        assertFalse(progress(fixture).orElseThrow().isSolved());
        assertFalse(requireAssignment(fixture, fixture.player(2)).isSolved());
        assertTrue(roomStatus(fixture).isEmpty());
    }

    @Test
    void puzzleCompletesOnlyWhenTheLastContributionIsSolved() {
        Fixture fixture = teamFixture(3, 3);
        activate(fixture);

        submitCorrect(fixture, fixture.player(0));
        submitCorrect(fixture, fixture.player(1));

        CollaborativeContributionAnswerResponse last = submitCorrect(fixture, fixture.player(2));

        assertTrue(last.puzzleSolved());
        assertFalse(last.missionCompleted());
        assertEquals(3, last.completedContributions());
        assertEquals("Correct! Your team completed the collaborative puzzle.", last.message());

        SessionPuzzleProgress progress = progress(fixture).orElseThrow();
        assertTrue(progress.isSolved());
        assertNull(progress.getSolvedByUserId());
        assertNotNull(progress.getSolvedAt());
        assertEquals(NodeProgressStatus.COMPLETED, roomStatus(fixture).orElseThrow());
        assertTrue(reloadSession(fixture).isActive());
    }

    @Test
    void allPlayersSeeTheSameSharedProgress() {
        Fixture fixture = teamFixture(3, 3);
        activate(fixture);

        submitCorrect(fixture, fixture.player(1));

        for (UUID player : fixture.players()) {
            CollaborativeContributionResponse view = contributionOf(fixture, player);

            assertEquals(3, view.totalContributions());
            assertEquals(1, view.completedContributions());
            assertFalse(view.puzzleSolved());
            assertEquals(player.equals(fixture.player(1)), view.solved());
        }

        submitCorrect(fixture, fixture.player(0));
        submitCorrect(fixture, fixture.player(2));

        for (UUID player : fixture.players()) {
            CollaborativeContributionResponse view = contributionOf(fixture, player);

            assertEquals(3, view.completedContributions());
            assertTrue(view.solved());
            assertTrue(view.puzzleSolved());
        }
    }

    @Test
    void everySharedChangeAdvancesTheSessionStateVersion() {
        Fixture fixture = teamFixture(2, 2);

        long initial = reloadSession(fixture).getStateVersion();

        activate(fixture);
        long afterActivation = reloadSession(fixture).getStateVersion();

        contributionOf(fixture, fixture.player(1));
        long afterRecovery = reloadSession(fixture).getStateVersion();

        submit(fixture, fixture.player(0), "wrong");
        long afterWrongAnswer = reloadSession(fixture).getStateVersion();

        submitCorrect(fixture, fixture.player(0));
        long afterCorrectAnswer = reloadSession(fixture).getStateVersion();

        assertEquals(initial + 1, afterActivation);
        assertEquals(afterActivation, afterRecovery);
        assertEquals(afterRecovery + 1, afterWrongAnswer);
        assertEquals(afterWrongAnswer + 1, afterCorrectAnswer);
    }

    @Test
    void outsiderCannotReadOrSubmitContributions() {
        Fixture fixture = teamFixture(2, 2);
        UUID outsider = UUID.randomUUID();

        assertRejected(
                SessionException.Reason.NOT_A_SESSION_MEMBER,
                () -> contributionOf(fixture, outsider)
        );
        assertRejected(
                SessionException.Reason.NOT_A_SESSION_MEMBER,
                () -> submit(fixture, outsider, "1894")
        );

        assertTrue(assignments(fixture).isEmpty());
        assertTrue(progress(fixture).isEmpty());
    }

    @Test
    void missingUserIsRejected() {
        Fixture fixture = teamFixture(2, 2);

        assertRejected(
                SessionException.Reason.MISSING_CURRENT_USER,
                () -> submit(fixture, null, "1894")
        );

        assertTrue(assignments(fixture).isEmpty());
    }

    @Test
    void playerOutsideThePuzzleRoomCannotSubmit() {
        Fixture fixture = teamFixture(2, 2);
        activate(fixture);

        UUID playerB = fixture.player(1);
        String answer = correctAnswerFor(fixture, playerB);

        MissionNode hallway = createNode(
                fixture.session().getMissionVersionId(),
                "hallway",
                false
        );
        moveTo(fixture, playerB, hallway.getId());

        assertRejected(
                SessionException.Reason.NOT_IN_PUZZLE_ROOM,
                () -> submit(fixture, playerB, answer)
        );

        assertEquals(0, requireAssignment(fixture, playerB).getAttemptsUsed());
        assertFalse(requireAssignment(fixture, playerB).isSolved());
        assertTrue(progress(fixture).isEmpty());
    }

    @Test
    void puzzleOfAnotherMissionIsNotFound() {
        Fixture fixture = teamFixture(2, 2);
        Fixture otherMission = teamFixture(2, 2);

        assertRejected(
                SessionException.Reason.PUZZLE_NOT_FOUND,
                () -> service.submitContribution(
                        fixture.sessionId(),
                        otherMission.puzzleId(),
                        "1894",
                        fixture.player(0)
                )
        );

        assertTrue(assignmentRepository.findBySessionIdAndPuzzleId(
                fixture.sessionId(),
                otherMission.puzzleId()
        ).isEmpty());
    }

    @Test
    void notEnoughPlayersInTheSessionBlocksActivation() {
        Fixture fixture = teamFixture(2, 3);

        assertRejected(
                SessionException.Reason.NOT_ENOUGH_PARTICIPANTS,
                () -> contributionOf(fixture, fixture.player(0))
        );
        assertRejected(
                SessionException.Reason.NOT_ENOUGH_PARTICIPANTS,
                () -> submit(fixture, fixture.player(1), "1894")
        );

        assertTrue(assignments(fixture).isEmpty());
        assertTrue(progress(fixture).isEmpty());
    }

    @Test
    void responsesNeverContainExpectedAnswers() {
        Fixture fixture = teamFixture(3, 3);

        Set<String> expectedAnswers = fixture.contributions().stream()
                .map(contribution -> contribution.getCorrectAnswer())
                .collect(Collectors.toSet());

        for (UUID player : fixture.players()) {
            CollaborativeContributionResponse view = contributionOf(fixture, player);

            assertTrue(DtoValues.strings(view).stream().noneMatch(expectedAnswers::contains));
        }

        CollaborativeContributionAnswerResponse wrong = submit(fixture, fixture.player(0), "nope");
        CollaborativeContributionAnswerResponse correct = submitCorrect(fixture, fixture.player(0));

        assertTrue(DtoValues.strings(wrong).stream().noneMatch(expectedAnswers::contains));
        assertTrue(DtoValues.strings(correct).stream().noneMatch(expectedAnswers::contains));
    }
}
