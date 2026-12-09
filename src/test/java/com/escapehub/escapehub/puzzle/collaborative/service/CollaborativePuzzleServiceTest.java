
package com.escapehub.escapehub.puzzle.collaborative.service;

import com.escapehub.escapehub.evidence.repository.EvidenceRepository;
import com.escapehub.escapehub.evidence.session.SessionEvidenceDiscoveryRepository;
import com.escapehub.escapehub.mission.map.entity.MissionNode;
import com.escapehub.escapehub.mission.map.repository.MissionNodeRepository;
import com.escapehub.escapehub.mission.progression.service.RoomProgressService;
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
import com.escapehub.escapehub.puzzle.entity.Puzzle;
import com.escapehub.escapehub.puzzle.entity.PuzzleType;
import com.escapehub.escapehub.puzzle.entity.SessionPuzzleProgress;
import com.escapehub.escapehub.puzzle.repository.PuzzleRepository;
import com.escapehub.escapehub.puzzle.repository.SessionPuzzleProgressRepository;
import com.escapehub.escapehub.mission.resolution.service.MissionResolutionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CollaborativePuzzleServiceTest {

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
    private final UUID teamId = UUID.randomUUID();

    private final UUID userA = UUID.randomUUID();
    private final UUID userB = UUID.randomUUID();

    private MissionSession session;
    private SessionMember memberA;
    private SessionMember memberB;
    private MissionNode node;
    private Puzzle puzzle;

    private PuzzleContribution contributionA;
    private PuzzleContribution contributionB;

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

        session = new MissionSession(
                missionVersionId,
                SessionMode.TEAM,
                teamId,
                userA
        );
        session.setId(sessionId);

        memberA = new SessionMember(sessionId, userA);
        memberA.setCurrentNodeId(nodeId);

        memberB = new SessionMember(sessionId, userB);
        memberB.setCurrentNodeId(nodeId);

        node = new MissionNode();
        node.setId(nodeId);
        node.setMissionVersionId(missionVersionId);

        puzzle = new Puzzle(
                nodeId,
                "team-investigation",
                "Work together to investigate.",
                null,
                false
        );
        puzzle.setId(puzzleId);
        puzzle.setType(PuzzleType.COLLABORATIVE);
        puzzle.setRequiredPlayers(2);

        contributionA = contribution(
                "ledger",
                "What year appears in the ledger?",
                "1894",
                0
        );

        contributionB = contribution(
                "letter",
                "What surname appears in the letter?",
                "Blackwood",
                1
        );
    }

    private PuzzleContribution contribution(
            String key,
            String question,
            String answer,
            int displayOrder
    ) {
        PuzzleContribution contribution = new PuzzleContribution(
                puzzleId,
                key,
                question,
                answer,
                displayOrder
        );

        setGeneratedId(contribution, UUID.randomUUID());

        return contribution;
    }

    private void setGeneratedId(Object entity, UUID id) {
        try {
            Field field = entity.getClass().getDeclaredField("id");
            field.setAccessible(true);
            field.set(entity, id);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(
                    "Could not initialize test entity ID.",
                    exception
            );
        }
    }

    private void givenPlayerAccess(
            UUID userId,
            SessionMember member
    ) {
        when(sessionRepository.findByIdForUpdate(sessionId))
                .thenReturn(Optional.of(session));

        when(memberRepository.findBySessionIdAndUserId(
                sessionId,
                userId
        )).thenReturn(Optional.of(member));

        when(puzzleRepository.findById(puzzleId))
                .thenReturn(Optional.of(puzzle));

        when(nodeRepository.findById(nodeId))
                .thenReturn(Optional.of(node));

        when(contributionRepository
                .findByPuzzleIdOrderByDisplayOrderAsc(puzzleId))
                .thenReturn(List.of(contributionA, contributionB));
    }

    private SessionPuzzleAssignment assignmentA() {
        return new SessionPuzzleAssignment(
                sessionId,
                puzzleId,
                contributionA.getId(),
                userA
        );
    }

    private SessionPuzzleAssignment assignmentB() {
        return new SessionPuzzleAssignment(
                sessionId,
                puzzleId,
                contributionB.getId(),
                userB
        );
    }

    @Test
    void automaticallyAssignsDifferentContributionsToDifferentPlayers() {
        givenPlayerAccess(userA, memberA);

        when(assignmentRepository
                .findBySessionIdAndPuzzleIdAndUserId(
                        sessionId,
                        puzzleId,
                        userA
                )).thenReturn(Optional.empty());

        when(assignmentRepository.findBySessionIdAndPuzzleId(
                sessionId,
                puzzleId
        )).thenReturn(List.of());

        when(memberRepository.findBySessionId(sessionId))
                .thenReturn(List.of(memberA, memberB));

        List<SessionPuzzleAssignment> savedAssignments =
                new ArrayList<>();

        doAnswer(invocation -> {
            Iterable<SessionPuzzleAssignment> assignments =
                    invocation.getArgument(0);

            assignments.forEach(savedAssignments::add);
            return savedAssignments;
        }).when(assignmentRepository).saveAll(any());

        SessionPuzzleAssignment result =
                service.getOrCreateAssignmentForPlayer(
                        sessionId,
                        puzzleId,
                        userA
                );

        assertNotNull(result);
        assertEquals(userA, result.getUserId());
        assertEquals(2, savedAssignments.size());

        assertNotEquals(
                savedAssignments.get(0).getUserId(),
                savedAssignments.get(1).getUserId()
        );

        assertNotEquals(
                savedAssignments.get(0).getContributionId(),
                savedAssignments.get(1).getContributionId()
        );

        assertTrue(savedAssignments.stream()
                .anyMatch(a -> a.getUserId().equals(userA)));

        assertTrue(savedAssignments.stream()
                .anyMatch(a -> a.getUserId().equals(userB)));

        verify(sessionRepository).save(session);
        verify(sessionRepository).findByIdForUpdate(sessionId);
    }

    @Test
    void insufficientPlayersPreventAssignment() {
        givenPlayerAccess(userA, memberA);

        when(assignmentRepository
                .findBySessionIdAndPuzzleIdAndUserId(
                        sessionId,
                        puzzleId,
                        userA
                )).thenReturn(Optional.empty());

        when(assignmentRepository.findBySessionIdAndPuzzleId(
                sessionId,
                puzzleId
        )).thenReturn(List.of());

        when(memberRepository.findBySessionId(sessionId))
                .thenReturn(List.of(memberA));

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.getOrCreateAssignmentForPlayer(
                        sessionId,
                        puzzleId,
                        userA
                )
        );

        assertEquals(
                SessionException.Reason.NOT_ENOUGH_PARTICIPANTS,
                exception.getReason()
        );

        verify(assignmentRepository, never()).saveAll(any());
        verify(sessionRepository, never()).save(any());
    }

    @Test
    void soloModeCannotAccessCollaborativePuzzle() {
        session = new MissionSession(
                missionVersionId,
                SessionMode.SOLO,
                null,
                userA
        );
        session.setId(sessionId);

        when(sessionRepository.findByIdForUpdate(sessionId))
                .thenReturn(Optional.of(session));

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.getOrCreateAssignmentForPlayer(
                        sessionId,
                        puzzleId,
                        userA
                )
        );

        assertEquals(
                SessionException.Reason.FORBIDDEN_ACTION,
                exception.getReason()
        );

        verifyNoInteractions(assignmentRepository);
        verifyNoInteractions(contributionRepository);
    }

    @Test
    void existingAssignmentIsRecoveredEvenWhenMemberIsInactive() {
        givenPlayerAccess(userA, memberA);

        memberA.setParticipationStatus(ParticipationStatus.LEFT);

        SessionPuzzleAssignment existing = assignmentA();

        when(assignmentRepository
                .findBySessionIdAndPuzzleIdAndUserId(
                        sessionId,
                        puzzleId,
                        userA
                )).thenReturn(Optional.of(existing));

        SessionPuzzleAssignment result =
                service.getOrCreateAssignmentForPlayer(
                        sessionId,
                        puzzleId,
                        userA
                );

        assertSame(existing, result);
        assertEquals(contributionA.getId(), result.getContributionId());
        assertEquals(userA, result.getUserId());

        verify(assignmentRepository, never()).saveAll(any());
    }

    @Test
    void getContributionReturnsOnlyPlayersAssignedContribution() {
        givenPlayerAccess(userA, memberA);

        SessionPuzzleAssignment assignment = assignmentA();
        SessionPuzzleAssignment teammateAssignment = assignmentB();

        when(assignmentRepository
                .findBySessionIdAndPuzzleIdAndUserId(
                        sessionId,
                        puzzleId,
                        userA
                )).thenReturn(Optional.of(assignment));

        when(assignmentRepository.findBySessionIdAndPuzzleId(
                sessionId,
                puzzleId
        )).thenReturn(List.of(assignment, teammateAssignment));

        when(contributionRepository.findById(contributionA.getId()))
                .thenReturn(Optional.of(contributionA));

        when(progressRepository.findBySessionIdAndPuzzleId(
                sessionId,
                puzzleId
        )).thenReturn(Optional.empty());

        var response = service.getContributionForPlayer(
                sessionId,
                puzzleId,
                userA
        );

        assertEquals(puzzleId, response.puzzleId());
        assertEquals(
                contributionA.getId(),
                response.contribution().id()
        );
        assertEquals(
                "ledger",
                response.contribution().key()
        );
        assertEquals(
                "What year appears in the ledger?",
                response.contribution().question()
        );

        assertEquals(0, response.attemptsUsed());
        assertFalse(response.solved());
        assertEquals(2, response.totalContributions());
        assertEquals(0, response.completedContributions());
        assertFalse(response.puzzleSolved());

        // The returned contribution contains no expected answer.
        verify(contributionRepository).findById(contributionA.getId());
    }

    @Test
    void unauthorizedPlayerCannotAccessCollaborativeAssignment() {
        UUID outsiderId = UUID.randomUUID();

        when(sessionRepository.findByIdForUpdate(sessionId))
                .thenReturn(Optional.of(session));

        when(memberRepository.findBySessionIdAndUserId(
                sessionId,
                outsiderId
        )).thenReturn(Optional.empty());

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.getOrCreateAssignmentForPlayer(
                        sessionId,
                        puzzleId,
                        outsiderId
                )
        );

        assertEquals(
                SessionException.Reason.NOT_A_SESSION_MEMBER,
                exception.getReason()
        );

        verify(assignmentRepository, never()).saveAll(any());
        verifyNoInteractions(puzzleRepository, nodeRepository, contributionRepository);
    }

    @Test
    void wrongAnswerOnlyIncrementsSubmittingPlayersAttempts() {
        givenPlayerAccess(userA, memberA);

        SessionPuzzleAssignment assignmentA = assignmentA();
        SessionPuzzleAssignment assignmentB = assignmentB();

        when(assignmentRepository
                .findBySessionIdAndPuzzleIdAndUserId(
                        sessionId,
                        puzzleId,
                        userA
                )).thenReturn(Optional.of(assignmentA));

        when(contributionRepository.findById(contributionA.getId()))
                .thenReturn(Optional.of(contributionA));

        when(assignmentRepository.findBySessionIdAndPuzzleId(
                sessionId,
                puzzleId
        )).thenReturn(List.of(assignmentA, assignmentB));

        SessionPuzzleProgress progress =
                new SessionPuzzleProgress(sessionId, puzzleId);

        when(progressRepository.findBySessionIdAndPuzzleId(
                sessionId,
                puzzleId
        )).thenReturn(Optional.of(progress));

        var response = service.submitContribution(
                sessionId,
                puzzleId,
                "Wrong year",
                userA
        );

        assertFalse(response.correct());
        assertFalse(response.contributionSolved());
        assertFalse(response.puzzleSolved());
        assertEquals(1, response.attemptsUsed());
        assertEquals(0, response.completedContributions());

        assertEquals(1, assignmentA.getAttemptsUsed());
        assertEquals(0, assignmentB.getAttemptsUsed());

        assertFalse(assignmentA.isSolved());
        assertFalse(assignmentB.isSolved());

        assertEquals(1, progress.getAttemptsUsed());
        assertFalse(progress.isSolved());

        verify(roomProgressService, never())
                .onPuzzleSolved(any(), any());

        verify(missionSessionService, never())
                .completeSession(any());
    }

    @Test
    void finalSuccessfulContributionCompletesPuzzleAndNotifiesProgressionOnce() {
        givenPlayerAccess(userB, memberB);

        SessionPuzzleAssignment assignmentA = assignmentA();
        assignmentA.recordAttempt();
        assignmentA.markSolved();

        SessionPuzzleAssignment assignmentB = assignmentB();

        when(assignmentRepository
                .findBySessionIdAndPuzzleIdAndUserId(
                        sessionId,
                        puzzleId,
                        userB
                )).thenReturn(Optional.of(assignmentB));

        when(contributionRepository.findById(contributionB.getId()))
                .thenReturn(Optional.of(contributionB));

        when(assignmentRepository.findBySessionIdAndPuzzleId(
                sessionId,
                puzzleId
        )).thenReturn(List.of(assignmentA, assignmentB));

        SessionPuzzleProgress progress =
                new SessionPuzzleProgress(sessionId, puzzleId);

        when(progressRepository.findBySessionIdAndPuzzleId(
                sessionId,
                puzzleId
        )).thenReturn(Optional.of(progress));

        var response = service.submitContribution(
                sessionId,
                puzzleId,
                " Blackwood ",
                userB
        );

        assertTrue(response.correct());
        assertTrue(response.contributionSolved());
        assertTrue(response.puzzleSolved());
        assertFalse(response.missionCompleted());

        assertEquals(1, response.attemptsUsed());
        assertEquals(2, response.totalContributions());
        assertEquals(2, response.completedContributions());

        assertTrue(assignmentA.isSolved());
        assertTrue(assignmentB.isSolved());
        assertTrue(progress.isSolved());

        verify(roomProgressService, times(1))
                .onPuzzleSolved(sessionId, nodeId);

        verify(missionSessionService, never())
                .completeSession(any());

        verify(sessionRepository, atLeastOnce()).save(session);
    }

    @Test
    void alreadySolvedContributionDoesNotCountAnotherAttempt() {
        givenPlayerAccess(userA, memberA);

        SessionPuzzleAssignment assignment = assignmentA();
        assignment.recordAttempt();
        assignment.markSolved();

        when(assignmentRepository
                .findBySessionIdAndPuzzleIdAndUserId(
                        sessionId,
                        puzzleId,
                        userA
                )).thenReturn(Optional.of(assignment));
        when(contributionRepository.findById(contributionA.getId()))
                .thenReturn(Optional.of(contributionA));

        when(assignmentRepository.findBySessionIdAndPuzzleId(
                sessionId,
                puzzleId
        )).thenReturn(List.of(assignment, assignmentB()));

        SessionPuzzleProgress progress =
                new SessionPuzzleProgress(sessionId, puzzleId);

        when(progressRepository.findBySessionIdAndPuzzleId(
                sessionId,
                puzzleId
        )).thenReturn(Optional.of(progress));

        var response = service.submitContribution(
                sessionId,
                puzzleId,
                "anything",
                userA
        );

        assertTrue(response.contributionSolved());
        assertEquals(1, response.attemptsUsed());
        assertEquals(0, progress.getAttemptsUsed());

        verify(assignmentRepository, never()).saveAndFlush(any());
        verify(roomProgressService, never()).onPuzzleSolved(any(), any());
    }
}
