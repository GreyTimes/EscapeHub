package com.escapehub.escapehub.puzzle.collaborative.service;

import com.escapehub.escapehub.evidence.repository.EvidenceRepository;
import com.escapehub.escapehub.evidence.session.SessionEvidenceDiscoveryRepository;
import com.escapehub.escapehub.mission.map.entity.MissionNode;
import com.escapehub.escapehub.mission.map.repository.MissionNodeRepository;
import com.escapehub.escapehub.mission.progression.service.RoomProgressService;
import com.escapehub.escapehub.mission.resolution.service.MissionResolutionService;
import com.escapehub.escapehub.mission.session.entity.MissionSession;
import com.escapehub.escapehub.mission.session.entity.MissionSessionStatus;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ContributionAssignmentTest {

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
    private final UUID userC = UUID.randomUUID();
    private final UUID userD = UUID.randomUUID();

    private MissionSession session;
    private Puzzle puzzle;
    private List<SessionMember> members;
    private List<PuzzleContribution> contributions;
    private List<SessionPuzzleAssignment> savedAssignments;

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

        MissionNode node = new MissionNode();
        node.setId(nodeId);
        node.setMissionVersionId(missionVersionId);

        puzzle = new Puzzle(nodeId, "team-investigation", "Work together.", null, false);
        puzzle.setId(puzzleId);
        puzzle.setType(PuzzleType.COLLABORATIVE);

        members = new ArrayList<>();
        savedAssignments = new ArrayList<>();

        when(sessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.of(session));
        when(puzzleRepository.findById(puzzleId)).thenReturn(Optional.of(puzzle));
        when(nodeRepository.findById(nodeId)).thenReturn(Optional.of(node));
        when(memberRepository.findBySessionIdAndUserId(eq(sessionId), any()))
                .thenAnswer(invocation -> members.stream()
                        .filter(member -> member.getUserId().equals(invocation.getArgument(1)))
                        .findFirst());
        when(memberRepository.findBySessionId(sessionId)).thenAnswer(invocation -> List.copyOf(members));
        when(assignmentRepository.findBySessionIdAndPuzzleId(sessionId, puzzleId))
                .thenReturn(List.of());
        when(assignmentRepository.findBySessionIdAndPuzzleIdAndUserId(eq(sessionId), eq(puzzleId), any()))
                .thenReturn(Optional.empty());

        doAnswer(invocation -> {
            Iterable<SessionPuzzleAssignment> assignments = invocation.getArgument(0);
            assignments.forEach(savedAssignments::add);
            return savedAssignments;
        }).when(assignmentRepository).saveAll(any());
    }

    private void givenPuzzleNeeding(int requiredPlayers) {
        puzzle.setRequiredPlayers(requiredPlayers);
        givenContributions(requiredPlayers);
    }

    private void givenContributions(int count) {
        contributions = new ArrayList<>();

        for (int i = 0; i < count; i++) {
            PuzzleContribution contribution = new PuzzleContribution(
                    puzzleId,
                    "part-" + i,
                    "Question " + i,
                    "answer-" + i,
                    i
            );
            setId(contribution, UUID.randomUUID());
            contributions.add(contribution);
        }

        when(contributionRepository.findByPuzzleIdOrderByDisplayOrderAsc(puzzleId))
                .thenReturn(contributions);
    }

    private SessionMember givenMember(UUID userId, ParticipationStatus status) {
        SessionMember member = new SessionMember(sessionId, userId);
        member.setCurrentNodeId(nodeId);
        member.setParticipationStatus(status);
        members.add(member);
        return member;
    }

    private void givenExistingAssignments(SessionPuzzleAssignment... assignments) {
        when(assignmentRepository.findBySessionIdAndPuzzleId(sessionId, puzzleId))
                .thenReturn(List.of(assignments));
    }

    private SessionPuzzleAssignment assignment(int contributionIndex, UUID userId) {
        return new SessionPuzzleAssignment(
                sessionId,
                puzzleId,
                contributions.get(contributionIndex).getId(),
                userId
        );
    }

    private SessionPuzzleAssignment requestAssignment(UUID userId) {
        return service.getOrCreateAssignmentForPlayer(sessionId, puzzleId, userId);
    }

    private SessionException.Reason rejectionReason(UUID userId) {
        return assertThrows(SessionException.class, () -> requestAssignment(userId)).getReason();
    }

    private void assertNothingSaved() {
        verify(assignmentRepository, never()).saveAll(any());
        verify(sessionRepository, never()).save(any());
    }

    private static void setId(Object entity, UUID id) {
        try {
            Field field = entity.getClass().getDeclaredField("id");
            field.setAccessible(true);
            field.set(entity, id);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
    }

    @Test
    void assignsOneContributionToEachRequiredPlayer() {
        givenPuzzleNeeding(3);
        givenMember(userA, ParticipationStatus.ACTIVE);
        givenMember(userB, ParticipationStatus.ACTIVE);
        givenMember(userC, ParticipationStatus.ACTIVE);
        givenMember(userD, ParticipationStatus.ACTIVE);

        SessionPuzzleAssignment result = requestAssignment(userA);

        assertEquals(userA, result.getUserId());
        assertEquals(3, savedAssignments.size());
        assertEquals(3, savedAssignments.stream().map(SessionPuzzleAssignment::getUserId).distinct().count());
        assertEquals(
                contributions.stream().map(PuzzleContribution::getId).collect(Collectors.toSet()),
                savedAssignments.stream().map(SessionPuzzleAssignment::getContributionId).collect(Collectors.toSet())
        );
        assertTrue(savedAssignments.stream().allMatch(assignment ->
                assignment.getSessionId().equals(sessionId)
                        && assignment.getPuzzleId().equals(puzzleId)
                        && assignment.getAttemptsUsed() == 0
                        && !assignment.isSolved()
        ));
        verify(assignmentRepository, times(1)).saveAll(any());
        verify(sessionRepository).save(session);
    }

    @Test
    void requesterIsIncludedEvenWhenOtherPlayersJoinedFirst() {
        givenPuzzleNeeding(2);
        givenMember(userA, ParticipationStatus.ACTIVE);
        givenMember(userB, ParticipationStatus.ACTIVE);
        givenMember(userC, ParticipationStatus.ACTIVE);

        SessionPuzzleAssignment result = requestAssignment(userC);

        assertEquals(userC, result.getUserId());
        assertEquals(2, savedAssignments.size());
        assertTrue(savedAssignments.stream().anyMatch(assignment -> assignment.getUserId().equals(userC)));
    }

    @Test
    void creatingAssignmentsAdvancesTheSessionStateVersion() {
        givenPuzzleNeeding(2);
        givenMember(userA, ParticipationStatus.ACTIVE);
        givenMember(userB, ParticipationStatus.ACTIVE);

        long before = session.getStateVersion();

        requestAssignment(userA);

        assertEquals(before + 1, session.getStateVersion());
    }

    @Test
    void inactiveTeammatesAreNotEligible() {
        givenPuzzleNeeding(2);
        givenMember(userA, ParticipationStatus.ACTIVE);
        givenMember(userB, ParticipationStatus.LEFT);
        givenMember(userC, ParticipationStatus.ACTIVE);

        requestAssignment(userA);

        assertEquals(
                Set.of(userA, userC),
                savedAssignments.stream().map(SessionPuzzleAssignment::getUserId).collect(Collectors.toSet())
        );
    }

    @Test
    void notEnoughMembersPreventsAssignment() {
        givenPuzzleNeeding(3);
        givenMember(userA, ParticipationStatus.ACTIVE);
        givenMember(userB, ParticipationStatus.ACTIVE);

        assertEquals(SessionException.Reason.NOT_ENOUGH_PARTICIPANTS, rejectionReason(userA));
        assertNothingSaved();
    }

    @Test
    void notEnoughActiveMembersPreventsAssignment() {
        givenPuzzleNeeding(2);
        givenMember(userA, ParticipationStatus.ACTIVE);
        givenMember(userB, ParticipationStatus.LEFT);
        givenMember(userC, ParticipationStatus.FINISHED);

        assertEquals(SessionException.Reason.NOT_ENOUGH_PARTICIPANTS, rejectionReason(userA));
        assertNothingSaved();
    }

    @Test
    void inactiveMemberWithoutAssignmentCannotReceiveOne() {
        givenPuzzleNeeding(2);
        givenMember(userA, ParticipationStatus.LEFT);
        givenMember(userB, ParticipationStatus.ACTIVE);
        givenMember(userC, ParticipationStatus.ACTIVE);

        assertEquals(SessionException.Reason.FORBIDDEN_ACTION, rejectionReason(userA));
        assertNothingSaved();
    }

    @Test
    void fillsOnlyTheContributionsThatAreStillFree() {
        givenPuzzleNeeding(3);
        givenMember(userA, ParticipationStatus.ACTIVE);
        givenMember(userB, ParticipationStatus.ACTIVE);
        givenMember(userC, ParticipationStatus.ACTIVE);
        givenExistingAssignments(assignment(0, userB));

        SessionPuzzleAssignment result = requestAssignment(userA);

        assertEquals(userA, result.getUserId());
        assertEquals(2, savedAssignments.size());
        assertTrue(savedAssignments.stream().noneMatch(assignment -> assignment.getUserId().equals(userB)));
        assertTrue(savedAssignments.stream()
                .noneMatch(assignment -> assignment.getContributionId().equals(contributions.get(0).getId())));
    }

    @Test
    void lateMemberCannotTakeAContributionWhenAllAreAssigned() {
        givenPuzzleNeeding(2);
        givenMember(userA, ParticipationStatus.ACTIVE);
        givenMember(userB, ParticipationStatus.ACTIVE);
        givenMember(userC, ParticipationStatus.ACTIVE);
        givenExistingAssignments(assignment(0, userA), assignment(1, userB));

        assertEquals(SessionException.Reason.FORBIDDEN_ACTION, rejectionReason(userC));
        assertNothingSaved();
    }

    @Test
    void existingAssignmentIsReturnedWithoutCreatingNewOnes() {
        givenPuzzleNeeding(2);
        givenMember(userA, ParticipationStatus.ACTIVE);
        givenMember(userB, ParticipationStatus.ACTIVE);

        SessionPuzzleAssignment existing = assignment(1, userA);

        when(assignmentRepository.findBySessionIdAndPuzzleIdAndUserId(sessionId, puzzleId, userA))
                .thenReturn(Optional.of(existing));

        assertSame(existing, requestAssignment(userA));
        assertNothingSaved();
    }

    @Test
    void duplicatePlayerAssignmentsAreDetected() {
        givenPuzzleNeeding(3);
        givenMember(userA, ParticipationStatus.ACTIVE);
        givenMember(userB, ParticipationStatus.ACTIVE);
        givenMember(userC, ParticipationStatus.ACTIVE);
        givenExistingAssignments(assignment(0, userB), assignment(1, userB));

        IllegalStateException exception =
                assertThrows(IllegalStateException.class, () -> requestAssignment(userA));

        assertEquals("Collaborative puzzle contains duplicate assignments.", exception.getMessage());
        assertNothingSaved();
    }

    @Test
    void duplicateContributionAssignmentsAreDetected() {
        givenPuzzleNeeding(3);
        givenMember(userA, ParticipationStatus.ACTIVE);
        givenMember(userB, ParticipationStatus.ACTIVE);
        givenMember(userC, ParticipationStatus.ACTIVE);
        givenExistingAssignments(assignment(0, userB), assignment(0, userC));

        IllegalStateException exception =
                assertThrows(IllegalStateException.class, () -> requestAssignment(userA));

        assertEquals("Collaborative puzzle contains duplicate assignments.", exception.getMessage());
        assertNothingSaved();
    }

    @Test
    void assignmentForAnUnknownContributionIsDetected() {
        givenPuzzleNeeding(2);
        givenMember(userA, ParticipationStatus.ACTIVE);
        givenMember(userB, ParticipationStatus.ACTIVE);
        givenExistingAssignments(new SessionPuzzleAssignment(sessionId, puzzleId, UUID.randomUUID(), userB));

        assertThrows(IllegalStateException.class, () -> requestAssignment(userA));
        assertNothingSaved();
    }

    @Test
    void contributionCountMustMatchRequiredPlayers() {
        puzzle.setRequiredPlayers(3);
        givenContributions(2);
        givenMember(userA, ParticipationStatus.ACTIVE);
        givenMember(userB, ParticipationStatus.ACTIVE);
        givenMember(userC, ParticipationStatus.ACTIVE);

        assertThrows(IllegalStateException.class, () -> requestAssignment(userA));
        assertNothingSaved();
    }

    @Test
    void puzzleNeedingFewerThanTwoPlayersIsInvalid() {
        givenPuzzleNeeding(1);
        givenMember(userA, ParticipationStatus.ACTIVE);

        assertThrows(IllegalStateException.class, () -> requestAssignment(userA));
        assertNothingSaved();
    }

    @Test
    void nonCollaborativePuzzleIsNotFound() {
        givenPuzzleNeeding(2);
        puzzle.setType(PuzzleType.QUESTION);
        givenMember(userA, ParticipationStatus.ACTIVE);
        givenMember(userB, ParticipationStatus.ACTIVE);

        assertEquals(SessionException.Reason.PUZZLE_NOT_FOUND, rejectionReason(userA));
        assertNothingSaved();
    }

    @Test
    void puzzleRemovedByMissionResolutionIsNotAvailable() {
        givenPuzzleNeeding(2);
        givenMember(userA, ParticipationStatus.ACTIVE);
        givenMember(userB, ParticipationStatus.ACTIVE);

        when(missionResolutionService.hasResolution(sessionId)).thenReturn(true);
        when(missionResolutionService.findResolvedPuzzle(session, puzzleId)).thenReturn(Optional.empty());

        assertEquals(SessionException.Reason.PUZZLE_NOT_AVAILABLE_IN_SESSION, rejectionReason(userA));
        assertNothingSaved();
    }

    @Test
    void playerInAnotherRoomCannotActivateThePuzzle() {
        givenPuzzleNeeding(2);
        givenMember(userA, ParticipationStatus.ACTIVE).setCurrentNodeId(UUID.randomUUID());
        givenMember(userB, ParticipationStatus.ACTIVE);

        assertEquals(SessionException.Reason.NOT_IN_PUZZLE_ROOM, rejectionReason(userA));
        assertNothingSaved();
    }

    @Test
    void outsiderCannotActivateThePuzzle() {
        givenPuzzleNeeding(2);
        givenMember(userA, ParticipationStatus.ACTIVE);
        givenMember(userB, ParticipationStatus.ACTIVE);

        assertEquals(SessionException.Reason.NOT_A_SESSION_MEMBER, rejectionReason(userD));
        assertNothingSaved();
    }

    @Test
    void inactiveSessionIsRejected() {
        givenPuzzleNeeding(2);
        givenMember(userA, ParticipationStatus.ACTIVE);
        givenMember(userB, ParticipationStatus.ACTIVE);
        session.setStatus(MissionSessionStatus.COMPLETED);

        assertEquals(SessionException.Reason.SESSION_NOT_ACTIVE, rejectionReason(userA));
        assertNothingSaved();
    }

    @Test
    void missingUserIsRejectedBeforeAnyLookup() {
        givenPuzzleNeeding(2);

        assertEquals(SessionException.Reason.MISSING_CURRENT_USER, rejectionReason(null));
        verify(sessionRepository, never()).findByIdForUpdate(any());
        assertNothingSaved();
    }

    @Test
    void soloSessionCannotActivateThePuzzle() {
        givenPuzzleNeeding(2);
        givenMember(userA, ParticipationStatus.ACTIVE);

        MissionSession solo = new MissionSession(missionVersionId, SessionMode.SOLO, null, userA);
        solo.setId(sessionId);
        when(sessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.of(solo));

        assertEquals(SessionException.Reason.FORBIDDEN_ACTION, rejectionReason(userA));
        verify(assignmentRepository, never()).findBySessionIdAndPuzzleId(any(), any());
        assertNothingSaved();
    }
}
