package com.escapehub.escapehub.puzzle.collaborative.service;

import com.escapehub.escapehub.evidence.repository.EvidenceRepository;
import com.escapehub.escapehub.evidence.session.SessionEvidenceDiscoveryRepository;
import com.escapehub.escapehub.mission.map.entity.MissionNode;
import com.escapehub.escapehub.mission.map.repository.MissionNodeRepository;
import com.escapehub.escapehub.mission.progression.service.RoomProgressService;
import com.escapehub.escapehub.mission.resolution.service.MissionResolutionService;
import com.escapehub.escapehub.mission.session.entity.MissionSession;
import com.escapehub.escapehub.mission.session.entity.ParticipationStatus;
import com.escapehub.escapehub.mission.session.entity.SessionMember;
import com.escapehub.escapehub.mission.session.entity.SessionMode;
import com.escapehub.escapehub.mission.session.repository.MissionSessionRepository;
import com.escapehub.escapehub.mission.session.repository.SessionMemberRepository;
import com.escapehub.escapehub.mission.session.service.MissionSessionService;
import com.escapehub.escapehub.mission.session.service.SessionException;
import com.escapehub.escapehub.puzzle.collaborative.entity.PuzzleContribution;
import com.escapehub.escapehub.puzzle.collaborative.entity.SessionPuzzleAssignment;
import com.escapehub.escapehub.puzzle.collaborative.repository.PuzzleContributionRepository;
import com.escapehub.escapehub.puzzle.collaborative.repository.SessionPuzzleAssignmentRepository;
import com.escapehub.escapehub.puzzle.dto.CollaborativeContributionAnswerResponse;
import com.escapehub.escapehub.puzzle.entity.Puzzle;
import com.escapehub.escapehub.puzzle.entity.PuzzleType;
import com.escapehub.escapehub.puzzle.entity.SessionPuzzleProgress;
import com.escapehub.escapehub.puzzle.repository.PuzzleRepository;
import com.escapehub.escapehub.puzzle.repository.SessionPuzzleProgressRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ContributionSubmissionTest {

    @Mock
    private MissionSessionRepository sessionRepository;

    @Mock
    private SessionMemberRepository memberRepository;

    @Mock
    private MissionNodeRepository nodeRepository;

    @Mock
    private PuzzleRepository puzzleRepository;

    @Mock
    private PuzzleContributionRepository contributionRepository;

    @Mock
    private SessionPuzzleAssignmentRepository assignmentRepository;

    @Mock
    private SessionPuzzleProgressRepository progressRepository;

    @Mock
    private EvidenceRepository evidenceRepository;

    @Mock
    private SessionEvidenceDiscoveryRepository discoveryRepository;

    @Mock
    private RoomProgressService roomProgressService;

    @Mock
    private MissionSessionService missionSessionService;

    @Mock
    private MissionResolutionService missionResolutionService;

    private CollaborativePuzzleService service;

    private final UUID sessionId = UUID.randomUUID();
    private final UUID puzzleId = UUID.randomUUID();
    private final UUID missionVersionId = UUID.randomUUID();
    private final UUID nodeId = UUID.randomUUID();

    private final UUID userA = UUID.randomUUID();
    private final UUID userB = UUID.randomUUID();

    private MissionSession session;
    private SessionMember memberA;
    private MissionNode node;
    private Puzzle puzzle;
    private PuzzleContribution contributionA;
    private PuzzleContribution contributionB;
    private SessionPuzzleAssignment assignmentA;
    private SessionPuzzleAssignment assignmentB;
    private SessionPuzzleProgress progress;

    @BeforeEach
    void setUp() {
        service = new CollaborativePuzzleService(
                sessionRepository,
                memberRepository,
                nodeRepository,
                puzzleRepository,
                contributionRepository,
                assignmentRepository,
                progressRepository,
                evidenceRepository,
                discoveryRepository,
                roomProgressService,
                missionSessionService,
                missionResolutionService
        );

        session = new MissionSession(missionVersionId, SessionMode.TEAM, UUID.randomUUID(), userA);
        session.setId(sessionId);

        memberA = new SessionMember(sessionId, userA);
        memberA.setCurrentNodeId(nodeId);

        node = new MissionNode();
        node.setId(nodeId);
        node.setMissionVersionId(missionVersionId);

        puzzle = new Puzzle(nodeId, "team-investigation", "Work together.", null, false);
        puzzle.setId(puzzleId);
        puzzle.setType(PuzzleType.COLLABORATIVE);
        puzzle.setRequiredPlayers(2);

        contributionA = contribution("crest", "Which motto is on the crest?", "Night Owl", 0);
        contributionB = contribution("letter", "Which surname is on the letter?", "Blackwood", 1);

        assignmentA = new SessionPuzzleAssignment(sessionId, puzzleId, contributionA.getId(), userA);
        assignmentB = new SessionPuzzleAssignment(sessionId, puzzleId, contributionB.getId(), userB);
        progress = new SessionPuzzleProgress(sessionId, puzzleId);

        when(sessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.of(session));
        when(memberRepository.findBySessionIdAndUserId(sessionId, userA)).thenReturn(Optional.of(memberA));
        when(puzzleRepository.findById(puzzleId)).thenReturn(Optional.of(puzzle));
        when(nodeRepository.findById(nodeId)).thenReturn(Optional.of(node));
        when(contributionRepository.findByPuzzleIdOrderByDisplayOrderAsc(puzzleId))
                .thenReturn(List.of(contributionA, contributionB));
        when(contributionRepository.findById(contributionA.getId())).thenReturn(Optional.of(contributionA));
        when(contributionRepository.findById(contributionB.getId())).thenReturn(Optional.of(contributionB));
        when(assignmentRepository.findBySessionIdAndPuzzleIdAndUserId(sessionId, puzzleId, userA))
                .thenReturn(Optional.of(assignmentA));
        when(assignmentRepository.findBySessionIdAndPuzzleId(sessionId, puzzleId))
                .thenReturn(List.of(assignmentA, assignmentB));
        when(progressRepository.findBySessionIdAndPuzzleId(sessionId, puzzleId))
                .thenReturn(Optional.of(progress));
    }

    private PuzzleContribution contribution(String key, String question, String answer, int order) {
        PuzzleContribution contribution = new PuzzleContribution(puzzleId, key, question, answer, order);

        try {
            Field field = PuzzleContribution.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(contribution, UUID.randomUUID());
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }

        return contribution;
    }

    private CollaborativeContributionAnswerResponse submitAsA(String answer) {
        return service.submitContribution(sessionId, puzzleId, answer, userA);
    }

    private void assertNoAttemptRecorded() {
        assertEquals(0, assignmentA.getAttemptsUsed());
        assertFalse(assignmentA.isSolved());
        assertEquals(0, progress.getAttemptsUsed());
        verify(assignmentRepository, never()).saveAndFlush(any());
        verify(progressRepository, never()).save(any());
        verify(roomProgressService, never()).onPuzzleSolved(any(), any());
    }

    @Test
    void blankAnswerIsRejectedBeforeAnyLookup() {
        assertThrows(IllegalArgumentException.class, () -> submitAsA("   "));
        assertThrows(IllegalArgumentException.class, () -> submitAsA(null));

        verifyNoInteractions(sessionRepository, assignmentRepository, progressRepository);
    }

    @Test
    void answerIsComparedIgnoringCaseAndExtraSpaces() {
        CollaborativeContributionAnswerResponse response = submitAsA("  nIGHT    owl ");

        assertTrue(response.correct());
        assertTrue(response.contributionSolved());
        assertTrue(assignmentA.isSolved());
    }

    @Test
    void teammatesAnswerIsWrongForThisContribution() {
        CollaborativeContributionAnswerResponse response = submitAsA("Blackwood");

        assertFalse(response.correct());
        assertFalse(response.contributionSolved());
        assertEquals(contributionA.getId(), response.contributionId());
        assertEquals(1, assignmentA.getAttemptsUsed());
        assertEquals(0, assignmentB.getAttemptsUsed());
    }

    @Test
    void wrongAnswerIsRecordedButChangesNothingElse() {
        long versionBefore = session.getStateVersion();

        CollaborativeContributionAnswerResponse response = submitAsA("Barn Owl");

        assertFalse(response.correct());
        assertEquals("Wrong answer. Try again.", response.message());
        assertEquals(1, progress.getAttemptsUsed());
        assertFalse(progress.isSolved());
        assertEquals(versionBefore + 1, session.getStateVersion());

        verify(assignmentRepository).saveAndFlush(assignmentA);
        verify(progressRepository).save(progress);
        verify(roomProgressService, never()).onPuzzleSolved(any(), any());
        verify(missionSessionService, never()).completeSession(any());
    }

    @Test
    void repeatedWrongAnswersKeepCounting() {
        submitAsA("one");
        submitAsA("two");
        CollaborativeContributionAnswerResponse third = submitAsA("three");

        assertEquals(3, third.attemptsUsed());
        assertEquals(3, assignmentA.getAttemptsUsed());
        assertEquals(0, assignmentB.getAttemptsUsed());
        assertEquals(3, progress.getAttemptsUsed());
    }

    @Test
    void correctAnswerWithPendingTeammateKeepsPuzzleOpen() {
        CollaborativeContributionAnswerResponse response = submitAsA("Night Owl");

        assertTrue(response.correct());
        assertTrue(response.contributionSolved());
        assertFalse(response.puzzleSolved());
        assertFalse(response.missionCompleted());
        assertEquals(1, response.completedContributions());
        assertEquals(2, response.totalContributions());
        assertEquals("Correct! Your contribution is complete.", response.message());
        assertFalse(progress.isSolved());

        verify(roomProgressService, never()).onPuzzleSolved(any(), any());
    }

    @Test
    void lastContributionSolvesPuzzleWithoutCreditingOnePlayer() {
        assignmentB.recordAttempt();
        assignmentB.markSolved();

        CollaborativeContributionAnswerResponse response = submitAsA("Night Owl");

        assertTrue(response.puzzleSolved());
        assertTrue(progress.isSolved());
        assertNull(progress.getSolvedByUserId());
        verify(progressRepository).save(progress);
        verify(roomProgressService, times(1)).onPuzzleSolved(sessionId, nodeId);
    }

    @Test
    void lastContributionOfFinalPuzzleCompletesTheMission() {
        puzzle.setFinalPuzzle(true);
        assignmentB.recordAttempt();
        assignmentB.markSolved();

        CollaborativeContributionAnswerResponse response = submitAsA("Night Owl");

        assertTrue(response.puzzleSolved());
        assertTrue(response.missionCompleted());
        assertEquals("Correct! Your team completed the mission.", response.message());
        verify(missionSessionService, times(1)).completeSession(session);
    }

    @Test
    void finalPuzzleIsNotCompletedWhileContributionsArePending() {
        puzzle.setFinalPuzzle(true);

        CollaborativeContributionAnswerResponse response = submitAsA("Night Owl");

        assertFalse(response.puzzleSolved());
        assertFalse(response.missionCompleted());
        verify(missionSessionService, never()).completeSession(any());
    }

    @Test
    void finalPuzzleWithMissingEvidenceDoesNotConsumeAnAttempt() {
        puzzle.setFinalPuzzle(true);
        puzzle.setRequiredEvidenceKeys(Set.of("sealed-ledger"));
        when(nodeRepository.findByMissionVersionId(missionVersionId)).thenReturn(List.of(node));

        SessionException exception = assertThrows(SessionException.class, () -> submitAsA("Night Owl"));

        assertEquals(SessionException.Reason.MISSING_REQUIRED_EVIDENCE, exception.getReason());
        assertNoAttemptRecorded();
        verify(missionSessionService, never()).completeSession(any());
    }

    @Test
    void inactiveMemberCannotSubmitEvenWithAnAssignment() {
        memberA.setParticipationStatus(ParticipationStatus.LEFT);

        SessionException exception = assertThrows(SessionException.class, () -> submitAsA("Night Owl"));

        assertEquals(SessionException.Reason.FORBIDDEN_ACTION, exception.getReason());
        assertNoAttemptRecorded();
    }

    @Test
    void memberWithoutAnAssignmentCannotSubmit() {
        UUID latecomer = UUID.randomUUID();
        SessionMember latecomerMember = new SessionMember(sessionId, latecomer);
        latecomerMember.setCurrentNodeId(nodeId);

        when(memberRepository.findBySessionIdAndUserId(sessionId, latecomer))
                .thenReturn(Optional.of(latecomerMember));
        when(assignmentRepository.findBySessionIdAndPuzzleIdAndUserId(sessionId, puzzleId, latecomer))
                .thenReturn(Optional.empty());

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.submitContribution(sessionId, puzzleId, "Night Owl", latecomer)
        );

        assertEquals(SessionException.Reason.FORBIDDEN_ACTION, exception.getReason());
        assertNoAttemptRecorded();
        verify(assignmentRepository, never()).saveAll(any());
    }

    @Test
    void outsiderCannotSubmit() {
        UUID outsider = UUID.randomUUID();

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.submitContribution(sessionId, puzzleId, "Night Owl", outsider)
        );

        assertEquals(SessionException.Reason.NOT_A_SESSION_MEMBER, exception.getReason());
        assertNoAttemptRecorded();
    }

    @Test
    void playerInAnotherRoomCannotSubmit() {
        memberA.setCurrentNodeId(UUID.randomUUID());

        SessionException exception = assertThrows(SessionException.class, () -> submitAsA("Night Owl"));

        assertEquals(SessionException.Reason.NOT_IN_PUZZLE_ROOM, exception.getReason());
        assertNoAttemptRecorded();
    }

    @Test
    void soloSessionCannotSubmitContributions() {
        MissionSession solo = new MissionSession(missionVersionId, SessionMode.SOLO, null, userA);
        solo.setId(sessionId);
        when(sessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.of(solo));

        SessionException exception = assertThrows(SessionException.class, () -> submitAsA("Night Owl"));

        assertEquals(SessionException.Reason.FORBIDDEN_ACTION, exception.getReason());
        assertNoAttemptRecorded();
        verify(missionSessionService, never()).completeSession(any());
    }

    @Test
    void solvedContributionIgnoresFurtherAnswers() {
        assignmentA.recordAttempt();
        assignmentA.markSolved();

        CollaborativeContributionAnswerResponse response = submitAsA("anything at all");

        assertTrue(response.contributionSolved());
        assertEquals(1, response.attemptsUsed());
        assertEquals(1, assignmentA.getAttemptsUsed());
        assertEquals(0, progress.getAttemptsUsed());
        verify(assignmentRepository, never()).saveAndFlush(any());
        verify(roomProgressService, never()).onPuzzleSolved(any(), any());
        verify(evidenceRepository, never()).findByNodeIdInAndEvidenceKeyIn(any(), any());
        verify(contributionRepository, never()).findById(contributionB.getId());
        verify(missionSessionService, never()).completeSession(any());
        verifyNoMoreInteractions(roomProgressService);
        verify(sessionRepository, never()).save(any());
        verify(progressRepository, never()).save(any());
        verify(assignmentRepository, never()).save(any());
    }
}
