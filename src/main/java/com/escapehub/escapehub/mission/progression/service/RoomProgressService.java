package com.escapehub.escapehub.mission.progression.service;

import com.escapehub.escapehub.evidence.entity.Evidence;
import com.escapehub.escapehub.evidence.repository.EvidenceRepository;
import com.escapehub.escapehub.evidence.session.SessionEvidenceDiscovery;
import com.escapehub.escapehub.evidence.session.SessionEvidenceDiscoveryRepository;
import com.escapehub.escapehub.mission.map.entity.MissionNode;
import com.escapehub.escapehub.mission.progression.entity.NodeProgressStatus;
import com.escapehub.escapehub.mission.progression.entity.SessionNodeProgress;
import com.escapehub.escapehub.mission.progression.repository.SessionNodeProgressRepository;
import com.escapehub.escapehub.mission.progression.rules.UnlockConditionEvaluator;
import com.escapehub.escapehub.mission.resolution.service.MissionResolutionService;
import com.escapehub.escapehub.puzzle.entity.Puzzle;
import com.escapehub.escapehub.puzzle.entity.SessionPuzzleProgress;
import com.escapehub.escapehub.puzzle.repository.PuzzleRepository;
import com.escapehub.escapehub.puzzle.repository.SessionPuzzleProgressRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class RoomProgressService {

    private final SessionNodeProgressRepository nodeProgressRepository;
    private final PuzzleRepository puzzleRepository;
    private final SessionPuzzleProgressRepository puzzleProgressRepository;
    private final EvidenceRepository evidenceRepository;
    private final SessionEvidenceDiscoveryRepository evidenceDiscoveryRepository;
    private final UnlockConditionEvaluator unlockConditionEvaluator;
    private final MissionResolutionService missionResolutionService;

    public RoomProgressService(
            SessionNodeProgressRepository nodeProgressRepository,
            PuzzleRepository puzzleRepository,
            SessionPuzzleProgressRepository puzzleProgressRepository,
            EvidenceRepository evidenceRepository,
            SessionEvidenceDiscoveryRepository evidenceDiscoveryRepository,
            UnlockConditionEvaluator unlockConditionEvaluator,
            MissionResolutionService missionResolutionService
    ) {
        this.nodeProgressRepository = nodeProgressRepository;
        this.puzzleRepository = puzzleRepository;
        this.puzzleProgressRepository = puzzleProgressRepository;
        this.evidenceRepository = evidenceRepository;
        this.evidenceDiscoveryRepository = evidenceDiscoveryRepository;
        this.unlockConditionEvaluator = unlockConditionEvaluator;
        this.missionResolutionService = missionResolutionService;
    }

    @Transactional
    public SessionNodeProgress recordNodeVisit(UUID sessionId, UUID nodeId) {
        return evaluateAndUpdateProgress(sessionId, nodeId);
    }

    @Transactional
    public SessionNodeProgress onPuzzleSolved(UUID sessionId, UUID nodeId) {
        return evaluateAndUpdateProgress(sessionId, nodeId);
    }

    @Transactional
    public SessionNodeProgress onEvidenceDiscovered(UUID sessionId, UUID nodeId) {
        return evaluateAndUpdateProgress(sessionId, nodeId);
    }

    @Transactional(readOnly = true)
    public NodeProgressStatus getNodeStatus(UUID sessionId, UUID nodeId) {
        return nodeProgressRepository.findBySessionIdAndNodeId(sessionId, nodeId)
                .map(SessionNodeProgress::getStatus)
                .orElse(NodeProgressStatus.NOT_VISITED);
    }

    @Transactional(readOnly = true)
    public Map<UUID, NodeProgressStatus> getNodeStatuses(UUID sessionId, Collection<UUID> nodeIds) {
        Map<UUID, NodeProgressStatus> statuses = new HashMap<>();
        if (nodeIds == null || nodeIds.isEmpty()) {
            return statuses;
        }

        for (UUID nodeId : nodeIds) {
            statuses.put(nodeId, NodeProgressStatus.NOT_VISITED);
        }

        for (SessionNodeProgress progress : nodeProgressRepository.findBySessionId(sessionId)) {
            if (statuses.containsKey(progress.getNodeId())) {
                statuses.put(progress.getNodeId(), progress.getStatus());
            }
        }

        return statuses;
    }

    @Transactional(readOnly = true)
    public boolean isNodeUnlocked(UUID sessionId, UUID missionVersionId, UUID targetNodeId) {
        return unlockConditionEvaluator.isNodeUnlocked(sessionId, missionVersionId, targetNodeId);
    }

    @Transactional(readOnly = true)
    public Map<UUID, Boolean> getNodeUnlockStatuses(
            UUID sessionId,
            UUID missionVersionId,
            List<MissionNode> nodes
    ) {
        return unlockConditionEvaluator.evaluateUnlockStatuses(sessionId, missionVersionId, nodes);
    }

    private SessionNodeProgress evaluateAndUpdateProgress(UUID sessionId, UUID nodeId) {
        if (sessionId == null || nodeId == null) {
            return null;
        }

        SessionNodeProgress progress = nodeProgressRepository
                .findBySessionIdAndNodeId(sessionId, nodeId)
                .orElseGet(() -> new SessionNodeProgress(sessionId, nodeId, NodeProgressStatus.NOT_VISITED));

        if (progress.isCompleted()) {
            return progress;
        }

        Instant now = Instant.now();
        if (progress.getStartedAt() == null) {
            progress.setStartedAt(now);
        }

        if (areCompletionRequirementsMet(sessionId, nodeId)) {
            progress.setStatus(NodeProgressStatus.COMPLETED);
            progress.setCompletedAt(now);
        } else {
            progress.setStatus(NodeProgressStatus.IN_PROGRESS);
        }

        return nodeProgressRepository.save(progress);
    }

    private boolean areCompletionRequirementsMet(UUID sessionId, UUID nodeId) {
        if (missionResolutionService.isNodeBlockedForCompletion(sessionId, nodeId)) {
            return false;
        }
        return areAllPuzzlesSolved(sessionId, nodeId)
                && isAllEvidenceDiscovered(sessionId, nodeId);
    }

    private boolean areAllPuzzlesSolved(UUID sessionId, UUID nodeId) {
        List<UUID> puzzleIds;
        if (missionResolutionService.hasResolution(sessionId)) {
            puzzleIds = missionResolutionService.getResolvedPuzzleIdsForNode(sessionId, nodeId);
        } else {
            puzzleIds = puzzleRepository.findByNodeId(nodeId).stream()
                    .filter(puzzle -> !puzzle.isAlternativeOnly())
                    .map(Puzzle::getId)
                    .toList();
        }

        if (puzzleIds.isEmpty()) {
            return true;
        }

        Set<UUID> solvedPuzzleIds = puzzleProgressRepository
                .findBySessionIdAndPuzzleIdIn(sessionId, puzzleIds).stream()
                .filter(SessionPuzzleProgress::isSolved)
                .map(SessionPuzzleProgress::getPuzzleId)
                .collect(Collectors.toSet());

        return solvedPuzzleIds.containsAll(puzzleIds);
    }

    private boolean isAllEvidenceDiscovered(UUID sessionId, UUID nodeId) {
        List<Evidence> evidences = evidenceRepository.findByNodeId(nodeId);
        if (evidences.isEmpty()) {
            return true;
        }

        Set<UUID> discoveredEvidenceIds = evidenceDiscoveryRepository
                .findAllBySessionIdOrderByDiscoveredAtAsc(sessionId).stream()
                .map(SessionEvidenceDiscovery::getEvidenceId)
                .collect(Collectors.toSet());

        return evidences.stream()
                .map(Evidence::getId)
                .allMatch(discoveredEvidenceIds::contains);
    }
}