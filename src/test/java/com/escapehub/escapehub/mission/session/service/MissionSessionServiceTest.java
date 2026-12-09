package com.escapehub.escapehub.mission.session.service;

import com.escapehub.escapehub.mission.session.entity.MissionSession;
import com.escapehub.escapehub.mission.session.entity.MissionSessionStatus;
import com.escapehub.escapehub.mission.session.entity.ParticipationStatus;
import com.escapehub.escapehub.mission.session.entity.SessionMember;
import com.escapehub.escapehub.mission.session.entity.SessionMode;
import com.escapehub.escapehub.mission.session.repository.MissionSessionRepository;
import com.escapehub.escapehub.mission.session.repository.SessionMemberRepository;
import com.escapehub.escapehub.mission.map.entity.MissionNode;
import com.escapehub.escapehub.mission.map.repository.MissionNodeRepository;
import com.escapehub.escapehub.mission.progression.service.RoomProgressService;
import com.escapehub.escapehub.evidence.entity.Evidence;
import com.escapehub.escapehub.evidence.repository.EvidenceRepository;
import com.escapehub.escapehub.evidence.session.SessionEvidenceDiscovery;
import com.escapehub.escapehub.evidence.session.SessionEvidenceDiscoveryRepository;
import com.escapehub.escapehub.mission.session.dto.MissionResultResponse;
import com.escapehub.escapehub.puzzle.entity.Puzzle;
import com.escapehub.escapehub.puzzle.entity.SessionPuzzleProgress;
import com.escapehub.escapehub.puzzle.repository.PuzzleRepository;
import com.escapehub.escapehub.puzzle.repository.SessionPuzzleProgressRepository;
import com.escapehub.escapehub.user.entity.User;
import com.escapehub.escapehub.user.entity.UserRole;
import com.escapehub.escapehub.user.repository.UserRepository;
import com.escapehub.escapehub.mission.resolution.service.MissionResolutionService;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MissionSessionServiceTest {
    @Mock
    private MissionSessionRepository sessionRepository;

    @Mock
    private SessionMemberRepository memberRepository;

    @Mock
    private MissionNodeRepository missionNodeRepository;

    @Mock
    private RoomProgressService roomProgressService;

    @Mock
    private SessionPuzzleProgressRepository puzzleProgressRepository;

    @Mock
    private PuzzleRepository puzzleRepository;

    @Mock
    private SessionEvidenceDiscoveryRepository evidenceDiscoveryRepository;

    @Mock
    private EvidenceRepository evidenceRepository;

    @Mock
    private MissionResolutionService missionResolutionService;

    @Mock
    private UserRepository userRepository;

    private MissionSessionService service;

    private final UUID userId = UUID.randomUUID();
    private final UUID missionVersionId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new MissionSessionService(
                sessionRepository,
                memberRepository,
                missionNodeRepository,
                roomProgressService,
                puzzleProgressRepository,
                puzzleRepository,
                evidenceDiscoveryRepository,
                evidenceRepository,
                userRepository,
                missionResolutionService
        );
    }

    @Test
    void soloStartCreatesActiveSessionWithOneMember() {
        when(memberRepository.existsByUserIdAndSessionStatus(userId, MissionSessionStatus.ACTIVE))
                .thenReturn(false);
        when(sessionRepository.save(any(MissionSession.class))).thenAnswer(invocation -> {
            MissionSession saved = invocation.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });

        MissionSession session = service.startSession(SessionMode.SOLO, missionVersionId, userId);

        assertNotNull(session.getId());
        assertEquals(SessionMode.SOLO, session.getMode());
        assertEquals(MissionSessionStatus.ACTIVE, session.getStatus());
        assertEquals(missionVersionId, session.getMissionVersionId());
        assertEquals(userId, session.getStartedByUserId());
        assertNull(session.getTeamId());
        assertNull(session.getLobbyId());

        ArgumentCaptor<SessionMember> memberCaptor = ArgumentCaptor.forClass(SessionMember.class);
        verify(memberRepository, times(1)).save(memberCaptor.capture());

        SessionMember member = memberCaptor.getValue();
        assertEquals(session.getId(), member.getSessionId());
        assertEquals(userId, member.getUserId());
        assertEquals(ParticipationStatus.ACTIVE, member.getParticipationStatus());
    }

    @Test
    void soloStartIsRejectedWhenUserAlreadyHasActiveSession() {
        when(memberRepository.existsByUserIdAndSessionStatus(userId, MissionSessionStatus.ACTIVE))
                .thenReturn(true);

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.startSession(SessionMode.SOLO, missionVersionId, userId)
        );

        assertEquals(SessionException.Reason.ACTIVE_SESSION_EXISTS, exception.getReason());
        verify(sessionRepository, never()).save(any());
        verify(memberRepository, never()).save(any());
    }

    @Test
    void teamModeIsRejectedBecauseItStartsFromLobby() {
        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.startSession(SessionMode.TEAM, missionVersionId, userId)
        );

        assertEquals(SessionException.Reason.TEAM_MODE_REQUIRES_LOBBY, exception.getReason());
        verifyNoInteractions(sessionRepository);
        verify(memberRepository, never()).save(any());
    }

    @Test
    void startWithoutCurrentUserIsRejected() {
        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.startSession(SessionMode.SOLO, missionVersionId, null)
        );

        assertEquals(SessionException.Reason.MISSING_CURRENT_USER, exception.getReason());
        verifyNoInteractions(sessionRepository, memberRepository);
    }

    @Test
    void memberCanViewTheirSession() {
        UUID sessionId = UUID.randomUUID();
        MissionSession session = new MissionSession(missionVersionId, SessionMode.SOLO, null, userId);
        session.setId(sessionId);

        when(sessionRepository.findById(sessionId)).thenReturn(Optional.of(session));
        when(memberRepository.existsBySessionIdAndUserId(sessionId, userId)).thenReturn(true);

        assertSame(session, service.getSessionForUser(sessionId, userId));
    }

    @Test
    void nonMemberCannotViewSession() {
        UUID sessionId = UUID.randomUUID();
        UUID otherUserId = UUID.randomUUID();
        MissionSession session = new MissionSession(missionVersionId, SessionMode.SOLO, null, userId);
        session.setId(sessionId);

        when(sessionRepository.findById(sessionId)).thenReturn(Optional.of(session));
        when(memberRepository.existsBySessionIdAndUserId(sessionId, otherUserId)).thenReturn(false);

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.getSessionForUser(sessionId, otherUserId)
        );

        assertEquals(SessionException.Reason.NOT_A_SESSION_MEMBER, exception.getReason());
    }

    @Test
    void unknownSessionIsReportedAsNotFound() {
        UUID sessionId = UUID.randomUUID();
        when(sessionRepository.findById(sessionId)).thenReturn(Optional.empty());

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.getSessionForUser(sessionId, userId)
        );

        assertEquals(SessionException.Reason.SESSION_NOT_FOUND, exception.getReason());
    }

    @Test
    void soloSessionCannotHaveTeamAndTeamSessionNeedsTeam() {
        UUID teamId = UUID.randomUUID();

        assertThrows(
                IllegalArgumentException.class,
                () -> new MissionSession(missionVersionId, SessionMode.SOLO, teamId, userId)
        );
        assertThrows(
                IllegalArgumentException.class,
                () -> new MissionSession(missionVersionId, SessionMode.TEAM, null, userId)
        );
        assertDoesNotThrow(
                () -> new MissionSession(missionVersionId, SessionMode.TEAM, teamId, userId)
        );
    }
    @Test
    void soloStartPlacesMemberAtStartingNode() {
        UUID startingNodeId = UUID.randomUUID();
        MissionNode startNode = new MissionNode();
        startNode.setId(startingNodeId);
        startNode.setStartingNode(true);

        when(memberRepository.existsByUserIdAndSessionStatus(userId, MissionSessionStatus.ACTIVE))
                .thenReturn(false);
        when(sessionRepository.save(any(MissionSession.class))).thenAnswer(invocation -> {
            MissionSession saved = invocation.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });
        when(missionNodeRepository.findByMissionVersionId(missionVersionId))
                .thenReturn(List.of(startNode));

        service.startSession(SessionMode.SOLO, missionVersionId, userId);

        ArgumentCaptor<SessionMember> memberCaptor = ArgumentCaptor.forClass(SessionMember.class);
        verify(memberRepository).save(memberCaptor.capture());
        assertEquals(startingNodeId, memberCaptor.getValue().getCurrentNodeId());
        verify(roomProgressService).recordNodeVisit(any(), eq(startingNodeId));
    }

    @Test
    void teamStartCreatesSessionAndPlacesAllMembersAtStartingNode() {
        UUID teamId = UUID.randomUUID();
        UUID lobbyId = UUID.randomUUID();
        UUID secondUserId = UUID.randomUUID();
        UUID startingNodeId = UUID.randomUUID();

        MissionNode startNode = new MissionNode();
        startNode.setId(startingNodeId);
        startNode.setStartingNode(true);

        when(sessionRepository.existsByTeamIdAndStatus(teamId, MissionSessionStatus.ACTIVE))
                .thenReturn(false);
        when(memberRepository.existsByUserIdAndSessionStatus(any(), eq(MissionSessionStatus.ACTIVE)))
                .thenReturn(false);
        when(sessionRepository.save(any(MissionSession.class))).thenAnswer(invocation -> {
            MissionSession saved = invocation.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });
        when(missionNodeRepository.findByMissionVersionId(missionVersionId))
                .thenReturn(List.of(startNode));

        MissionSession session = service.startTeamSession(
                missionVersionId,
                teamId,
                lobbyId,
                userId,
                List.of(userId, secondUserId)
        );

        assertEquals(SessionMode.TEAM, session.getMode());
        assertEquals(teamId, session.getTeamId());
        assertEquals(lobbyId, session.getLobbyId());

        ArgumentCaptor<SessionMember> memberCaptor = ArgumentCaptor.forClass(SessionMember.class);
        verify(memberRepository, times(2)).save(memberCaptor.capture());
        assertTrue(memberCaptor.getAllValues().stream()
                .allMatch(member -> startingNodeId.equals(member.getCurrentNodeId())));
        verify(roomProgressService).recordNodeVisit(session.getId(), startingNodeId);
    }

    @Test
    void ownerCanAbandonActiveSession() {
        UUID sessionId = UUID.randomUUID();
        MissionSession session = new MissionSession(missionVersionId, SessionMode.SOLO, null, userId);
        session.setId(sessionId);

        SessionMember member = new SessionMember(sessionId, userId);

        when(sessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.of(session));
        when(memberRepository.findBySessionId(sessionId)).thenReturn(List.of(member));

        MissionSession abandoned = service.abandonSession(sessionId, userId);

        assertEquals(MissionSessionStatus.ABANDONED, abandoned.getStatus());
        assertNotNull(abandoned.getAbandonedAt());
        assertEquals(ParticipationStatus.FINISHED, member.getParticipationStatus());
        verify(sessionRepository).save(session);
        verify(memberRepository).saveAll(List.of(member));
    }

    @Test
    void nonOwnerCannotAbandonSession() {
        UUID sessionId = UUID.randomUUID();
        UUID otherUserId = UUID.randomUUID();
        MissionSession session = new MissionSession(missionVersionId, SessionMode.SOLO, null, userId);
        session.setId(sessionId);

        when(sessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.of(session));

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.abandonSession(sessionId, otherUserId)
        );

        assertEquals(SessionException.Reason.FORBIDDEN_ACTION, exception.getReason());
        verify(sessionRepository, never()).save(any());
    }

    @Test
    void inactiveSessionCannotBeAbandoned() {
        UUID sessionId = UUID.randomUUID();
        MissionSession session = new MissionSession(missionVersionId, SessionMode.SOLO, null, userId);
        session.setId(sessionId);
        session.setStatus(MissionSessionStatus.ABANDONED);

        when(sessionRepository.findByIdForUpdate(sessionId)).thenReturn(Optional.of(session));

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.abandonSession(sessionId, userId)
        );

        assertEquals(SessionException.Reason.SESSION_NOT_ACTIVE, exception.getReason());
        verify(sessionRepository, never()).save(any());
    }

    @Test
    void completeSessionMarksSessionCompletedAndMembersFinished() {
        UUID sessionId = UUID.randomUUID();
        MissionSession session = new MissionSession(missionVersionId, SessionMode.SOLO, null, userId);
        session.setId(sessionId);
        SessionMember member = new SessionMember(sessionId, userId);

        when(memberRepository.findBySessionId(sessionId)).thenReturn(List.of(member));

        service.completeSession(session);

        assertEquals(MissionSessionStatus.COMPLETED, session.getStatus());
        assertNotNull(session.getCompletedAt());
        assertEquals(ParticipationStatus.FINISHED, member.getParticipationStatus());
        verify(sessionRepository).save(session);
        verify(memberRepository).saveAll(List.of(member));
    }

    @Test
    void inactiveSessionCannotBeCompleted() {
        MissionSession session = new MissionSession(missionVersionId, SessionMode.SOLO, null, userId);
        session.setId(UUID.randomUUID());
        session.setStatus(MissionSessionStatus.ABANDONED);

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.completeSession(session)
        );

        assertEquals(SessionException.Reason.SESSION_NOT_ACTIVE, exception.getReason());
        verify(sessionRepository, never()).save(any());
    }

    @Test
    void completedSessionCannotBeCompletedTwice() {
        MissionSession session = new MissionSession(missionVersionId, SessionMode.SOLO, null, userId);
        session.setId(UUID.randomUUID());
        when(memberRepository.findBySessionId(session.getId())).thenReturn(List.of());

        service.completeSession(session);
        Instant firstCompletion = session.getCompletedAt();

        assertThrows(SessionException.class, () -> service.completeSession(session));
        assertEquals(firstCompletion, session.getCompletedAt());
        verify(sessionRepository, times(1)).save(session);
    }

    private MissionSession completedTeamSession(UUID sessionId) {
        MissionSession session = new MissionSession(missionVersionId, SessionMode.TEAM, UUID.randomUUID(), userId);
        session.setId(sessionId);
        session.setStartedAt(Instant.parse("2026-11-30T10:00:00Z"));
        session.setCompletedAt(Instant.parse("2026-11-30T10:25:30Z"));
        session.setStatus(MissionSessionStatus.COMPLETED);
        return session;
    }

    private User user(UUID id, String name) {
        User user = new User(name, UserRole.PLAYER);
        user.setId(id);
        return user;
    }

    @Test
    void memberCanSeeResultsOfCompletedSession() {
        UUID sessionId = UUID.randomUUID();
        UUID teammateId = UUID.randomUUID();
        MissionSession session = completedTeamSession(sessionId);

        Puzzle finalPuzzle = new Puzzle(UUID.randomUUID(), "vault-final", "Final question", "X", true);
        finalPuzzle.setId(UUID.randomUUID());
        SessionPuzzleProgress progress = new SessionPuzzleProgress(sessionId, finalPuzzle.getId());
        progress.recordAttempt();
        progress.recordAttempt();
        progress.markSolved(userId);

        Evidence card = new Evidence(UUID.randomUUID(), "catalogue-card", "Catalogue Card", "");
        card.setId(UUID.randomUUID());
        SessionEvidenceDiscovery discovery =
                new SessionEvidenceDiscovery(sessionId, card.getId(), teammateId, Instant.parse("2026-11-30T10:10:00Z"));

        when(sessionRepository.findById(sessionId)).thenReturn(Optional.of(session));
        when(memberRepository.existsBySessionIdAndUserId(sessionId, userId)).thenReturn(true);
        when(puzzleProgressRepository.findBySessionIdAndSolvedTrueOrderBySolvedAtAsc(sessionId))
                .thenReturn(List.of(progress));
        when(evidenceDiscoveryRepository.findAllBySessionIdOrderByDiscoveredAtAsc(sessionId))
                .thenReturn(List.of(discovery));
        when(memberRepository.findBySessionId(sessionId)).thenReturn(List.of(
                new SessionMember(sessionId, userId),
                new SessionMember(sessionId, teammateId)
        ));
        when(puzzleRepository.findAllById(any())).thenReturn(List.of(finalPuzzle));
        when(evidenceRepository.findAllById(any())).thenReturn(List.of(card));
        when(userRepository.findAllById(any())).thenReturn(List.of(
                user(userId, "Player One"),
                user(teammateId, "Player Two")
        ));

        MissionResultResponse results = service.getResults(sessionId, userId);

        assertEquals(sessionId, results.sessionId());
        assertEquals(MissionSessionStatus.COMPLETED, results.status());
        assertEquals(1530, results.totalDurationSeconds());

        assertEquals(1, results.solvedPuzzles().size());
        assertTrue(results.solvedPuzzles().get(0).finalPuzzle());
        assertEquals(2, results.solvedPuzzles().get(0).attemptsUsed());
        assertEquals("Player One", results.solvedPuzzles().get(0).solvedByDisplayName());

        assertEquals(1, results.discoveredEvidence().size());
        assertEquals("Catalogue Card", results.discoveredEvidence().get(0).title());
        assertEquals("Player Two", results.discoveredEvidence().get(0).discoveredByDisplayName());

        assertEquals(2, results.playerContributions().size());
        MissionResultResponse.PlayerContribution one = results.playerContributions().get(0);
        MissionResultResponse.PlayerContribution two = results.playerContributions().get(1);
        assertEquals(userId, one.userId());
        assertEquals(1, one.puzzlesSolved());
        assertEquals(0, one.evidenceDiscovered());
        assertEquals(teammateId, two.userId());
        assertEquals(0, two.puzzlesSolved());
        assertEquals(1, two.evidenceDiscovered());
    }

    @Test
    void userOfAnotherSessionCannotSeeResults() {
        UUID sessionId = UUID.randomUUID();
        UUID outsiderId = UUID.randomUUID();
        MissionSession session = completedTeamSession(sessionId);

        when(sessionRepository.findById(sessionId)).thenReturn(Optional.of(session));
        when(memberRepository.existsBySessionIdAndUserId(sessionId, outsiderId)).thenReturn(false);

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.getResults(sessionId, outsiderId)
        );

        assertEquals(SessionException.Reason.NOT_A_SESSION_MEMBER, exception.getReason());
        verifyNoInteractions(puzzleProgressRepository, evidenceDiscoveryRepository);
    }

    @Test
    void resultsAreNotAvailableBeforeCompletion() {
        UUID sessionId = UUID.randomUUID();
        MissionSession session = new MissionSession(missionVersionId, SessionMode.SOLO, null, userId);
        session.setId(sessionId);

        when(sessionRepository.findById(sessionId)).thenReturn(Optional.of(session));
        when(memberRepository.existsBySessionIdAndUserId(sessionId, userId)).thenReturn(true);

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.getResults(sessionId, userId)
        );

        assertEquals(SessionException.Reason.SESSION_NOT_COMPLETED, exception.getReason());
    }
}
