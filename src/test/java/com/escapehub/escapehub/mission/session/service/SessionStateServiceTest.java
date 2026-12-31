
package com.escapehub.escapehub.mission.session.service;

import com.escapehub.escapehub.evidence.entity.Evidence;
import com.escapehub.escapehub.evidence.repository.EvidenceRepository;
import com.escapehub.escapehub.evidence.session.SessionEvidenceDiscovery;
import com.escapehub.escapehub.evidence.session.SessionEvidenceDiscoveryRepository;
import com.escapehub.escapehub.mission.progression.entity.NodeProgressStatus;
import com.escapehub.escapehub.mission.progression.entity.SessionNodeProgress;
import com.escapehub.escapehub.mission.progression.repository.SessionNodeProgressRepository;
import com.escapehub.escapehub.mission.session.dto.SessionStateResponse;
import com.escapehub.escapehub.mission.session.entity.MissionSession;
import com.escapehub.escapehub.mission.session.entity.MissionSessionStatus;
import com.escapehub.escapehub.mission.session.entity.SessionMember;
import com.escapehub.escapehub.mission.session.repository.MissionSessionRepository;
import com.escapehub.escapehub.mission.session.repository.SessionMemberRepository;
import com.escapehub.escapehub.puzzle.entity.SessionPuzzleProgress;
import com.escapehub.escapehub.puzzle.repository.SessionPuzzleProgressRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SessionStateServiceTest {

    @Mock
    private MissionSessionRepository sessionRepository;

    @Mock
    private SessionMemberRepository memberRepository;

    @Mock
    private SessionNodeProgressRepository nodeProgressRepository;

    @Mock
    private SessionPuzzleProgressRepository puzzleProgressRepository;

    @Mock
    private SessionEvidenceDiscoveryRepository evidenceDiscoveryRepository;

    @Mock
    private EvidenceRepository evidenceRepository;

    @InjectMocks
    private SessionStateService sessionStateService;

    @Test
    void returnsEmptyStateWhenVersionMatches() {
        UUID sessionId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        MissionSession session = mock(MissionSession.class);

        when(sessionRepository.findById(sessionId))
                .thenReturn(Optional.of(session));

        when(memberRepository.existsBySessionIdAndUserId(sessionId, userId))
                .thenReturn(true);

        when(session.getId()).thenReturn(sessionId);
        when(session.getStateVersion()).thenReturn(3L);
        when(session.getStatus()).thenReturn(MissionSessionStatus.ACTIVE);

        SessionStateResponse response =
                sessionStateService.getSessionState(sessionId, userId, 3L);

        assertEquals(3L, response.stateVersion());
        assertFalse(response.hasChanges());
        assertTrue(response.playerPositions().isEmpty());
        assertTrue(response.roomProgress().isEmpty());
        assertTrue(response.completedPuzzles().isEmpty());
        assertTrue(response.discoveredEvidence().isEmpty());

        verify(nodeProgressRepository, never()).findBySessionId(any());
    }

    @Test
    void returnsFullStateWhenSinceVersionIsOlder() {
        UUID sessionId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        MissionSession session = mock(MissionSession.class);

        when(sessionRepository.findById(sessionId))
                .thenReturn(Optional.of(session));

        when(memberRepository.existsBySessionIdAndUserId(sessionId, userId))
                .thenReturn(true);

        when(session.getId()).thenReturn(sessionId);
        when(session.getStateVersion()).thenReturn(5L);
        when(session.getStatus()).thenReturn(MissionSessionStatus.ACTIVE);

        when(memberRepository.findBySessionId(sessionId))
                .thenReturn(List.of());

        when(nodeProgressRepository.findBySessionId(sessionId))
                .thenReturn(List.of());

        when(puzzleProgressRepository.findBySessionIdAndSolvedTrueOrderBySolvedAtAsc(sessionId))
                .thenReturn(List.of());

        when(evidenceDiscoveryRepository.findAllBySessionIdOrderByDiscoveredAtAsc(sessionId))
                .thenReturn(List.of());

        SessionStateResponse response =
                sessionStateService.getSessionState(sessionId, userId, 3L);

        assertEquals(5L, response.stateVersion());
        assertTrue(response.hasChanges());
        assertTrue(response.playerPositions().isEmpty());
        assertTrue(response.roomProgress().isEmpty());
    }
    @Test
    void rejectsUserWhoIsNotSessionMember() {
        UUID sessionId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        MissionSession session = mock(MissionSession.class);

        when(sessionRepository.findById(sessionId))
                .thenReturn(Optional.of(session));

        when(memberRepository.existsBySessionIdAndUserId(sessionId, userId))
                .thenReturn(false);

        SessionException exception = assertThrows(
                SessionException.class,
                () -> sessionStateService.getSessionState(sessionId, userId, null)
        );

        assertEquals(
                SessionException.Reason.NOT_A_SESSION_MEMBER,
                exception.getReason()
        );

        verifyNoInteractions(nodeProgressRepository);
        verifyNoInteractions(puzzleProgressRepository);
        verifyNoInteractions(evidenceDiscoveryRepository);
    }

    @Test
    void rejectsSinceVersionGreaterThanCurrentVersion() {
        UUID sessionId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        MissionSession session = mock(MissionSession.class);

        when(sessionRepository.findById(sessionId))
                .thenReturn(Optional.of(session));

        when(memberRepository.existsBySessionIdAndUserId(sessionId, userId))
                .thenReturn(true);

        when(session.getStateVersion()).thenReturn(3L);

        assertThrows(
                org.springframework.web.server.ResponseStatusException.class,
                () -> sessionStateService.getSessionState(sessionId, userId, 5L)
        );

        verifyNoInteractions(nodeProgressRepository);
    }

    @Test
    void rejectsNullUserId() {

        UUID sessionId = UUID.randomUUID();

        SessionException exception = assertThrows(
                SessionException.class,
                () -> sessionStateService.getSessionState(sessionId, null, null)
        );

        assertEquals(
                SessionException.Reason.MISSING_CURRENT_USER,
                exception.getReason()
        );

        verifyNoInteractions(sessionRepository);
        verifyNoInteractions(memberRepository);
    }

    @Test
    void returnsPlayerPositions() {
        UUID sessionId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        UUID nodeId = UUID.randomUUID();

        MissionSession session = mock(MissionSession.class);
        SessionMember member = mock(SessionMember.class);

        when(sessionRepository.findById(sessionId))
                .thenReturn(Optional.of(session));
        when(memberRepository.existsBySessionIdAndUserId(sessionId, userId))
                .thenReturn(true);

        when(session.getId()).thenReturn(sessionId);
        when(session.getStateVersion()).thenReturn(2L);
        when(session.getStatus()).thenReturn(MissionSessionStatus.ACTIVE);

        when(memberRepository.findBySessionId(sessionId))
                .thenReturn(List.of(member));
        when(member.getUserId()).thenReturn(playerId);
        when(member.getCurrentNodeId()).thenReturn(nodeId);

        when(nodeProgressRepository.findBySessionId(sessionId))
                .thenReturn(List.of());
        when(puzzleProgressRepository.findBySessionIdAndSolvedTrueOrderBySolvedAtAsc(sessionId))
                .thenReturn(List.of());
        when(evidenceDiscoveryRepository.findAllBySessionIdOrderByDiscoveredAtAsc(sessionId))
                .thenReturn(List.of());

        SessionStateResponse response =
                sessionStateService.getSessionState(sessionId, userId, null);

        assertEquals(1, response.playerPositions().size());
        assertEquals(playerId, response.playerPositions().get(0).userId());
        assertEquals(nodeId, response.playerPositions().get(0).currentNodeId());
    }

    @Test
    void returnsRoomProgress() {
        UUID sessionId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID nodeId = UUID.randomUUID();

        MissionSession session = mock(MissionSession.class);
        SessionNodeProgress progress = mock(SessionNodeProgress.class);

        Instant startedAt = Instant.now();
        Instant completedAt = Instant.now();

        when(sessionRepository.findById(sessionId))
                .thenReturn(Optional.of(session));
        when(memberRepository.existsBySessionIdAndUserId(sessionId, userId))
                .thenReturn(true);

        when(session.getId()).thenReturn(sessionId);
        when(session.getStateVersion()).thenReturn(2L);
        when(session.getStatus()).thenReturn(MissionSessionStatus.ACTIVE);

        when(memberRepository.findBySessionId(sessionId))
                .thenReturn(List.of());

        when(nodeProgressRepository.findBySessionId(sessionId))
                .thenReturn(List.of(progress));

        when(progress.getNodeId()).thenReturn(nodeId);
        when(progress.getStatus()).thenReturn(NodeProgressStatus.COMPLETED);
        when(progress.getStartedAt()).thenReturn(startedAt);
        when(progress.getCompletedAt()).thenReturn(completedAt);

        when(puzzleProgressRepository.findBySessionIdAndSolvedTrueOrderBySolvedAtAsc(sessionId))
                .thenReturn(List.of());
        when(evidenceDiscoveryRepository.findAllBySessionIdOrderByDiscoveredAtAsc(sessionId))
                .thenReturn(List.of());

        SessionStateResponse response =
                sessionStateService.getSessionState(sessionId, userId, null);

        assertEquals(1, response.roomProgress().size());
        assertEquals(nodeId, response.roomProgress().get(0).nodeId());
        assertEquals(NodeProgressStatus.COMPLETED, response.roomProgress().get(0).status());
        assertEquals(startedAt, response.roomProgress().get(0).startedAt());
        assertEquals(completedAt, response.roomProgress().get(0).completedAt());
    }
    @Test
    void returnsCompletedPuzzles() {
        UUID sessionId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID puzzleId = UUID.randomUUID();

        Instant solvedAt = Instant.now();

        MissionSession session = mock(MissionSession.class);
        SessionPuzzleProgress progress = mock(SessionPuzzleProgress.class);

        when(sessionRepository.findById(sessionId))
                .thenReturn(Optional.of(session));
        when(memberRepository.existsBySessionIdAndUserId(sessionId, userId))
                .thenReturn(true);

        when(session.getId()).thenReturn(sessionId);
        when(session.getStateVersion()).thenReturn(2L);
        when(session.getStatus()).thenReturn(MissionSessionStatus.ACTIVE);

        when(memberRepository.findBySessionId(sessionId))
                .thenReturn(List.of());
        when(nodeProgressRepository.findBySessionId(sessionId))
                .thenReturn(List.of());

        when(puzzleProgressRepository.findBySessionIdAndSolvedTrueOrderBySolvedAtAsc(sessionId))
                .thenReturn(List.of(progress));

        when(progress.getPuzzleId()).thenReturn(puzzleId);
        when(progress.isSolved()).thenReturn(true);
        when(progress.getSolvedAt()).thenReturn(solvedAt);

        when(evidenceDiscoveryRepository.findAllBySessionIdOrderByDiscoveredAtAsc(sessionId))
                .thenReturn(List.of());

        SessionStateResponse response =
                sessionStateService.getSessionState(sessionId, userId, null);

        assertEquals(1, response.completedPuzzles().size());
        assertEquals(puzzleId, response.completedPuzzles().get(0).puzzleId());
        assertTrue(response.completedPuzzles().get(0).solved());
        assertEquals(solvedAt, response.completedPuzzles().get(0).solvedAt());
    }
    @Test
    void returnsDiscoveredEvidence() {
        UUID sessionId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID evidenceId = UUID.randomUUID();
        UUID nodeId = UUID.randomUUID();

        Instant discoveredAt = Instant.now();

        MissionSession session = mock(MissionSession.class);
        SessionEvidenceDiscovery discovery = mock(SessionEvidenceDiscovery.class);
        Evidence evidence = mock(Evidence.class);

        when(sessionRepository.findById(sessionId))
                .thenReturn(Optional.of(session));
        when(memberRepository.existsBySessionIdAndUserId(sessionId, userId))
                .thenReturn(true);

        when(session.getId()).thenReturn(sessionId);
        when(session.getStateVersion()).thenReturn(2L);
        when(session.getStatus()).thenReturn(MissionSessionStatus.ACTIVE);

        when(memberRepository.findBySessionId(sessionId))
                .thenReturn(List.of());
        when(nodeProgressRepository.findBySessionId(sessionId))
                .thenReturn(List.of());
        when(puzzleProgressRepository.findBySessionIdAndSolvedTrueOrderBySolvedAtAsc(sessionId))
                .thenReturn(List.of());

        when(evidenceDiscoveryRepository.findAllBySessionIdOrderByDiscoveredAtAsc(sessionId))
                .thenReturn(List.of(discovery));

        when(discovery.getEvidenceId()).thenReturn(evidenceId);
        when(discovery.getDiscoveredAt()).thenReturn(discoveredAt);

        when(evidenceRepository.findByIdIn(List.of(evidenceId)))
                .thenReturn(List.of(evidence));

        when(evidence.getId()).thenReturn(evidenceId);
        when(evidence.getNodeId()).thenReturn(nodeId);

        SessionStateResponse response =
                sessionStateService.getSessionState(sessionId, userId, null);

        assertEquals(1, response.discoveredEvidence().size());
        assertEquals(evidenceId, response.discoveredEvidence().get(0).evidenceId());
        assertEquals(nodeId, response.discoveredEvidence().get(0).nodeId());
        assertEquals(discoveredAt, response.discoveredEvidence().get(0).discoveredAt());
    }
}
