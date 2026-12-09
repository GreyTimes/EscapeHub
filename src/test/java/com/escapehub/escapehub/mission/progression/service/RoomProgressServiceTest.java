package com.escapehub.escapehub.mission.progression.service;

import com.escapehub.escapehub.evidence.entity.Evidence;
import com.escapehub.escapehub.evidence.repository.EvidenceRepository;
import com.escapehub.escapehub.evidence.session.SessionEvidenceDiscovery;
import com.escapehub.escapehub.evidence.session.SessionEvidenceDiscoveryRepository;
import com.escapehub.escapehub.mission.progression.entity.NodeProgressStatus;
import com.escapehub.escapehub.mission.progression.entity.SessionNodeProgress;
import com.escapehub.escapehub.mission.progression.repository.SessionNodeProgressRepository;
import com.escapehub.escapehub.mission.progression.rules.UnlockConditionEvaluator;
import com.escapehub.escapehub.puzzle.entity.Puzzle;
import com.escapehub.escapehub.puzzle.entity.SessionPuzzleProgress;
import com.escapehub.escapehub.puzzle.repository.PuzzleRepository;
import com.escapehub.escapehub.puzzle.repository.SessionPuzzleProgressRepository;
import com.escapehub.escapehub.mission.resolution.service.MissionResolutionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RoomProgressServiceTest {

    @Mock
    private SessionNodeProgressRepository nodeProgressRepository;
    @Mock
    private PuzzleRepository puzzleRepository;
    @Mock
    private SessionPuzzleProgressRepository puzzleProgressRepository;
    @Mock
    private EvidenceRepository evidenceRepository;
    @Mock
    private SessionEvidenceDiscoveryRepository evidenceDiscoveryRepository;
    @Mock
    private UnlockConditionEvaluator unlockConditionEvaluator;
    @Mock
    private MissionResolutionService missionResolutionService;

    private RoomProgressService roomProgressService;

    private final UUID sessionId = UUID.randomUUID();
    private final UUID nodeId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        roomProgressService = new RoomProgressService(
                nodeProgressRepository,
                puzzleRepository,
                puzzleProgressRepository,
                evidenceRepository,
                evidenceDiscoveryRepository,
                unlockConditionEvaluator,
                missionResolutionService
        );
    }

    @Test
    void unvisitedNodeReturnsNotVisitedStatus() {
        when(nodeProgressRepository.findBySessionIdAndNodeId(sessionId, nodeId))
                .thenReturn(Optional.empty());

        assertEquals(NodeProgressStatus.NOT_VISITED, roomProgressService.getNodeStatus(sessionId, nodeId));
    }

    @Test
    void firstVisitToNodeWithUnsolvedPuzzleSetsStatusToInProgress() {
        UUID puzzleId = UUID.randomUUID();
        Puzzle puzzle = new Puzzle(nodeId, "p1", "Question?", "Answer", false);
        puzzle.setId(puzzleId);

        when(nodeProgressRepository.findBySessionIdAndNodeId(sessionId, nodeId))
                .thenReturn(Optional.empty());
        when(puzzleRepository.findByNodeId(nodeId)).thenReturn(List.of(puzzle));
        when(puzzleProgressRepository.findBySessionIdAndPuzzleIdIn(sessionId, List.of(puzzleId)))
                .thenReturn(List.of());
        when(nodeProgressRepository.save(any(SessionNodeProgress.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        SessionNodeProgress progress = roomProgressService.recordNodeVisit(sessionId, nodeId);

        assertEquals(NodeProgressStatus.IN_PROGRESS, progress.getStatus());
        assertNotNull(progress.getStartedAt());
        assertNull(progress.getCompletedAt());
    }

    @Test
    void firstVisitToEmptyNodeMarksItCompletedImmediately() {
        when(nodeProgressRepository.findBySessionIdAndNodeId(sessionId, nodeId))
                .thenReturn(Optional.empty());
        when(puzzleRepository.findByNodeId(nodeId)).thenReturn(List.of());
        when(evidenceRepository.findByNodeId(nodeId)).thenReturn(List.of());
        when(nodeProgressRepository.save(any(SessionNodeProgress.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        SessionNodeProgress progress = roomProgressService.recordNodeVisit(sessionId, nodeId);

        assertEquals(NodeProgressStatus.COMPLETED, progress.getStatus());
        assertNotNull(progress.getStartedAt());
        assertNotNull(progress.getCompletedAt());
    }

    @Test
    void solvingPuzzleWhileEvidenceIsStillUndiscoveredKeepsNodeInProgress() {
        UUID puzzleId = UUID.randomUUID();
        Puzzle puzzle = new Puzzle(nodeId, "p1", "Question?", "Answer", false);
        puzzle.setId(puzzleId);

        SessionPuzzleProgress solvedPuzzle = new SessionPuzzleProgress(sessionId, puzzleId);
        solvedPuzzle.markSolved(userId);

        UUID evidenceId = UUID.randomUUID();
        Evidence evidence = new Evidence(nodeId, "e1", "Clue", "Description");
        evidence.setId(evidenceId);

        SessionNodeProgress existing = new SessionNodeProgress(sessionId, nodeId, NodeProgressStatus.IN_PROGRESS);
        existing.setStartedAt(Instant.now());

        when(nodeProgressRepository.findBySessionIdAndNodeId(sessionId, nodeId))
                .thenReturn(Optional.of(existing));
        when(puzzleRepository.findByNodeId(nodeId)).thenReturn(List.of(puzzle));
        when(puzzleProgressRepository.findBySessionIdAndPuzzleIdIn(sessionId, List.of(puzzleId)))
                .thenReturn(List.of(solvedPuzzle));
        when(evidenceRepository.findByNodeId(nodeId)).thenReturn(List.of(evidence));
        when(evidenceDiscoveryRepository.findAllBySessionIdOrderByDiscoveredAtAsc(sessionId))
                .thenReturn(List.of());
        when(nodeProgressRepository.save(any(SessionNodeProgress.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        SessionNodeProgress result = roomProgressService.onPuzzleSolved(sessionId, nodeId);

        assertEquals(NodeProgressStatus.IN_PROGRESS, result.getStatus());
        assertNull(result.getCompletedAt());
    }

    @Test
    void discoveringLastEvidenceWhenAllPuzzlesAreSolvedCompletesNode() {
        UUID puzzleId = UUID.randomUUID();
        Puzzle puzzle = new Puzzle(nodeId, "p1", "Question?", "Answer", false);
        puzzle.setId(puzzleId);

        SessionPuzzleProgress solvedPuzzle = new SessionPuzzleProgress(sessionId, puzzleId);
        solvedPuzzle.markSolved(userId);

        UUID evidenceId = UUID.randomUUID();
        Evidence evidence = new Evidence(nodeId, "e1", "Clue", "Description");
        evidence.setId(evidenceId);

        SessionNodeProgress existing = new SessionNodeProgress(sessionId, nodeId, NodeProgressStatus.IN_PROGRESS);
        existing.setStartedAt(Instant.now());

        when(nodeProgressRepository.findBySessionIdAndNodeId(sessionId, nodeId))
                .thenReturn(Optional.of(existing));
        when(puzzleRepository.findByNodeId(nodeId)).thenReturn(List.of(puzzle));
        when(puzzleProgressRepository.findBySessionIdAndPuzzleIdIn(sessionId, List.of(puzzleId)))
                .thenReturn(List.of(solvedPuzzle));
        when(evidenceRepository.findByNodeId(nodeId)).thenReturn(List.of(evidence));
        when(evidenceDiscoveryRepository.findAllBySessionIdOrderByDiscoveredAtAsc(sessionId))
                .thenReturn(List.of(new SessionEvidenceDiscovery(sessionId, evidenceId, userId, Instant.now())));
        when(nodeProgressRepository.save(any(SessionNodeProgress.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        SessionNodeProgress result = roomProgressService.onEvidenceDiscovered(sessionId, nodeId);

        assertEquals(NodeProgressStatus.COMPLETED, result.getStatus());
        assertNotNull(result.getCompletedAt());
    }

    @Test
    void alreadyCompletedNodeRemainsCompletedWithoutReSaving() {
        SessionNodeProgress completed = new SessionNodeProgress(sessionId, nodeId, NodeProgressStatus.COMPLETED);
        completed.setStartedAt(Instant.now());
        completed.setCompletedAt(Instant.now());

        when(nodeProgressRepository.findBySessionIdAndNodeId(sessionId, nodeId))
                .thenReturn(Optional.of(completed));

        SessionNodeProgress result = roomProgressService.recordNodeVisit(sessionId, nodeId);

        assertSame(completed, result);
        verify(nodeProgressRepository, never()).save(any());
        verifyNoInteractions(puzzleRepository, evidenceRepository);
    }

    @Test
    void getNodeStatusesDefaultsMissingNodesToNotVisited() {
        UUID visitedNodeId = UUID.randomUUID();
        UUID unvisitedNodeId = UUID.randomUUID();

        SessionNodeProgress inProgress = new SessionNodeProgress(
                sessionId, visitedNodeId, NodeProgressStatus.IN_PROGRESS
        );

        when(nodeProgressRepository.findBySessionId(sessionId)).thenReturn(List.of(inProgress));

        Map<UUID, NodeProgressStatus> statuses = roomProgressService.getNodeStatuses(
                sessionId, List.of(visitedNodeId, unvisitedNodeId)
        );

        assertEquals(NodeProgressStatus.IN_PROGRESS, statuses.get(visitedNodeId));
        assertEquals(NodeProgressStatus.NOT_VISITED, statuses.get(unvisitedNodeId));
    }
}