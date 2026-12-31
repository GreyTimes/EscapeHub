package com.escapehub.escapehub.mission.resolution.service;

import com.escapehub.escapehub.evidence.entity.Evidence;
import com.escapehub.escapehub.evidence.repository.EvidenceRepository;
import com.escapehub.escapehub.mission.definition.entity.NodeUnlockCondition;
import com.escapehub.escapehub.mission.definition.entity.NodeUnlockRule;
import com.escapehub.escapehub.mission.definition.entity.UnlockConditionType;
import com.escapehub.escapehub.mission.definition.entity.UnlockOperator;
import com.escapehub.escapehub.mission.definition.repository.NodeUnlockConditionRepository;
import com.escapehub.escapehub.mission.definition.repository.NodeUnlockRuleRepository;
import com.escapehub.escapehub.mission.map.entity.MissionNode;
import com.escapehub.escapehub.mission.map.entity.NodeConnection;
import com.escapehub.escapehub.mission.map.repository.MissionNodeRepository;
import com.escapehub.escapehub.mission.map.repository.NodeConnectionRepository;
import com.escapehub.escapehub.mission.resolution.entity.SessionMissionResolution;
import com.escapehub.escapehub.mission.resolution.entity.SessionResolvedPuzzle;
import com.escapehub.escapehub.mission.resolution.model.ResolvedMissionPlan;
import com.escapehub.escapehub.mission.resolution.model.ResolvedMissionPlan.ResolvedPuzzleEntry;
import com.escapehub.escapehub.mission.resolution.repository.SessionMissionResolutionRepository;
import com.escapehub.escapehub.mission.resolution.repository.SessionResolvedPuzzleRepository;
import com.escapehub.escapehub.mission.session.entity.MissionSession;
import com.escapehub.escapehub.mission.session.entity.SessionMode;
import com.escapehub.escapehub.mission.session.service.SessionException;
import com.escapehub.escapehub.puzzle.entity.Puzzle;
import com.escapehub.escapehub.puzzle.entity.PuzzleType;
import com.escapehub.escapehub.puzzle.repository.PuzzleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class MissionResolutionService {

    private final MissionNodeRepository nodeRepository;
    private final NodeConnectionRepository connectionRepository;
    private final PuzzleRepository puzzleRepository;
    private final EvidenceRepository evidenceRepository;
    private final NodeUnlockRuleRepository unlockRuleRepository;
    private final NodeUnlockConditionRepository unlockConditionRepository;
    private final SessionMissionResolutionRepository resolutionRepository;
    private final SessionResolvedPuzzleRepository resolvedPuzzleRepository;

    public MissionResolutionService(
            MissionNodeRepository nodeRepository,
            NodeConnectionRepository connectionRepository,
            PuzzleRepository puzzleRepository,
            EvidenceRepository evidenceRepository,
            NodeUnlockRuleRepository unlockRuleRepository,
            NodeUnlockConditionRepository unlockConditionRepository,
            SessionMissionResolutionRepository resolutionRepository,
            SessionResolvedPuzzleRepository resolvedPuzzleRepository
    ) {
        this.nodeRepository = nodeRepository;
        this.connectionRepository = connectionRepository;
        this.puzzleRepository = puzzleRepository;
        this.evidenceRepository = evidenceRepository;
        this.unlockRuleRepository = unlockRuleRepository;
        this.unlockConditionRepository = unlockConditionRepository;
        this.resolutionRepository = resolutionRepository;
        this.resolvedPuzzleRepository = resolvedPuzzleRepository;
    }

    /**
     * Resolves the mission configuration for a specific game mode before a session is created.
     * Never mutates the underlying MissionVersion JSON or Puzzle definitions.
     */
    @Transactional(readOnly = true)
    public ResolvedMissionPlan resolveForSessionStart(
            UUID missionVersionId,
            SessionMode mode
    ) {
        if (missionVersionId == null) {
            throw new IllegalArgumentException("Mission version ID is required.");
        }
        if (mode == null) {
            throw new IllegalArgumentException("Session mode is required.");
        }

        List<MissionNode> nodes = nodeRepository.findByMissionVersionId(missionVersionId);
        if (nodes.isEmpty()) {
            return new ResolvedMissionPlan(missionVersionId, mode, List.of(), Set.of());
        }

        List<UUID> nodeIds = nodes.stream()
                .map(MissionNode::getId)
                .toList();

        List<Puzzle> allPuzzles = puzzleRepository.findByNodeIdIn(nodeIds);

        if (mode == SessionMode.TEAM) {
            return resolveTeamMode(missionVersionId, allPuzzles);
        }

        return resolveSoloMode(missionVersionId, nodes, allPuzzles);
    }

    @Transactional
    public void saveResolution(UUID sessionId, ResolvedMissionPlan plan) {
        if (sessionId == null || plan == null) {
            return;
        }

        SessionMissionResolution resolution = new SessionMissionResolution(
                sessionId,
                plan.missionVersionId(),
                plan.mode(),
                plan.blockedNodeIds()
        );
        resolutionRepository.save(resolution);

        List<SessionResolvedPuzzle> resolvedPuzzles = plan.puzzles().stream()
                .map(entry -> new SessionResolvedPuzzle(
                        sessionId,
                        entry.puzzleId(),
                        entry.nodeId(),
                        entry.puzzleKey(),
                        entry.replacesPuzzleId(),
                        entry.replacesPuzzleKey(),
                        entry.effectiveFinalPuzzle()
                ))
                .toList();

        if (!resolvedPuzzles.isEmpty()) {
            resolvedPuzzleRepository.saveAll(resolvedPuzzles);
        }
    }
    @Transactional(readOnly = true)
    public boolean hasResolution(UUID sessionId) {
        return sessionId != null && resolutionRepository.existsBySessionId(sessionId);
    }

    @Transactional(readOnly = true)
    public List<UUID> getResolvedPuzzleIdsForNode(UUID sessionId, UUID nodeId) {
        return resolvedPuzzleRepository.findBySessionIdAndNodeId(sessionId, nodeId)
                .stream()
                .map(SessionResolvedPuzzle::getPuzzleId)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<SessionResolvedPuzzle> getResolvedPuzzlesForNode(
            MissionSession session,
            UUID nodeId
    ) {
        if (resolutionRepository.existsBySessionId(session.getId())) {
            return resolvedPuzzleRepository.findBySessionIdAndNodeId(
                    session.getId(),
                    nodeId
            );
        }

        return fallbackResolvedPuzzles(session).stream()
                .filter(entry -> nodeId.equals(entry.getNodeId()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<SessionResolvedPuzzle> getResolvedPuzzlesForSession(
            MissionSession session
    ) {
        if (resolutionRepository.existsBySessionId(session.getId())) {
            return resolvedPuzzleRepository.findBySessionId(session.getId());
        }

        return fallbackResolvedPuzzles(session);
    }

    @Transactional(readOnly = true)
    public Optional<SessionResolvedPuzzle> findResolvedPuzzle(
            MissionSession session,
            UUID puzzleId
    ) {
        if (resolutionRepository.existsBySessionId(session.getId())) {
            return resolvedPuzzleRepository.findBySessionIdAndPuzzleId(
                    session.getId(),
                    puzzleId
            );
        }

        return fallbackResolvedPuzzles(session).stream()
                .filter(entry -> puzzleId.equals(entry.getPuzzleId()))
                .findFirst();
    }

    @Transactional(readOnly = true)
    public boolean isNodeBlockedForCompletion(UUID sessionId, UUID nodeId) {
        if (sessionId == null || nodeId == null) {
            return false;
        }

        return resolutionRepository.findBySessionId(sessionId)
                .map(resolution -> resolution.getBlockedNodeIds().contains(nodeId))
                .orElse(false);
    }

    /**
     * Returns all puzzle keys satisfied by the solved puzzles in this session,
     * including the original collaborative puzzle keys replaced by solved solo alternatives.
     */
    @Transactional(readOnly = true)
    public Set<String> getSatisfiedPuzzleKeys(
            UUID sessionId,
            Collection<UUID> solvedPuzzleIds,
            Collection<Puzzle> allVersionPuzzles
    ) {
        if (solvedPuzzleIds == null || solvedPuzzleIds.isEmpty()) {
            return Set.of();
        }

        Set<UUID> solvedSet = Set.copyOf(solvedPuzzleIds);

        if (resolutionRepository.existsBySessionId(sessionId)) {
            Set<String> keys = new HashSet<>();
            for (SessionResolvedPuzzle resolved : resolvedPuzzleRepository.findBySessionId(sessionId)) {
                if (!solvedSet.contains(resolved.getPuzzleId())) {
                    continue;
                }
                if (resolved.getPuzzleKey() != null) {
                    keys.add(resolved.getPuzzleKey());
                }
                if (resolved.getReplacesPuzzleKey() != null) {
                    keys.add(resolved.getReplacesPuzzleKey());
                }
            }
            return keys;
        }

        return allVersionPuzzles.stream()
                .filter(puzzle -> solvedSet.contains(puzzle.getId()))
                .map(Puzzle::getPuzzleKey)
                .collect(Collectors.toSet());
    }

    /**
     * Returns the effective required evidence keys for a resolved puzzle,
     * inheriting any required evidence defined on a replaced collaborative puzzle.
     */
    @Transactional(readOnly = true)
    public Set<String> getEffectiveRequiredEvidenceKeys(
            Puzzle puzzle,
            SessionResolvedPuzzle resolvedPuzzle
    ) {
        Set<String> keys = new LinkedHashSet<>();

        if (puzzle.getRequiredEvidenceKeys() != null) {
            keys.addAll(puzzle.getRequiredEvidenceKeys());
        }

        if (resolvedPuzzle != null && resolvedPuzzle.getReplacesPuzzleId() != null) {
            puzzleRepository.findById(resolvedPuzzle.getReplacesPuzzleId())
                    .map(Puzzle::getRequiredEvidenceKeys)
                    .ifPresent(keys::addAll);
        }

        return keys;
    }

    /**
     * Returns the effective required puzzle keys for a resolved puzzle,
     * inheriting dependencies from any replaced collaborative puzzle.
     */
    @Transactional(readOnly = true)
    public Set<String> getEffectiveRequiredPuzzleKeys(
            Puzzle puzzle,
            SessionResolvedPuzzle resolvedPuzzle
    ) {
        Set<String> keys = new LinkedHashSet<>();

        if (puzzle.getRequiredPuzzleKeys() != null) {
            keys.addAll(puzzle.getRequiredPuzzleKeys());
        }

        if (resolvedPuzzle != null && resolvedPuzzle.getReplacesPuzzleId() != null) {
            puzzleRepository.findById(resolvedPuzzle.getReplacesPuzzleId())
                    .map(Puzzle::getRequiredPuzzleKeys)
                    .ifPresent(keys::addAll);
        }

        return keys;
    }

    private ResolvedMissionPlan resolveTeamMode(
            UUID missionVersionId,
            List<Puzzle> allPuzzles
    ) {
        List<ResolvedPuzzleEntry> entries = allPuzzles.stream()
                .filter(puzzle -> !puzzle.isAlternativeOnly())
                .map(puzzle -> new ResolvedPuzzleEntry(
                        puzzle.getId(),
                        puzzle.getNodeId(),
                        puzzle.getPuzzleKey(),
                        null,
                        null,
                        puzzle.isFinalPuzzle(),
                        puzzle.getRequiredEvidenceKeys()
                ))
                .toList();

        return new ResolvedMissionPlan(
                missionVersionId,
                SessionMode.TEAM,
                entries,
                Set.of()
        );
    }

    private ResolvedMissionPlan resolveSoloMode(
            UUID missionVersionId,
            List<MissionNode> nodes,
            List<Puzzle> allPuzzles
    ) {
        Map<String, Puzzle> alternativesByKey = new LinkedHashMap<>();
        List<Puzzle> primaryPuzzles = new ArrayList<>();

        for (Puzzle puzzle : allPuzzles) {
            if (puzzle.isAlternativeOnly()) {
                alternativesByKey.put(puzzle.getPuzzleKey(), puzzle);
            } else {
                primaryPuzzles.add(puzzle);
            }
        }

        List<ResolvedPuzzleEntry> resolvedEntries = new ArrayList<>();
        List<Puzzle> unresolvedMandatoryCollaborative = new ArrayList<>();
        Set<UUID> blockedNodeIds = new LinkedHashSet<>();
        Set<UUID> usedAlternativeIds = new HashSet<>();

        for (Puzzle puzzle : primaryPuzzles) {
            if (puzzle.getType() != PuzzleType.COLLABORATIVE) {
                resolvedEntries.add(new ResolvedPuzzleEntry(
                        puzzle.getId(),
                        puzzle.getNodeId(),
                        puzzle.getPuzzleKey(),
                        null,
                        null,
                        puzzle.isFinalPuzzle(),
                        puzzle.getRequiredEvidenceKeys()
                ));
                continue;
            }

            // Collaborative puzzles are never converted automatically to standard puzzles.
            String alternativeKey = puzzle.getSoloAlternativeKey();
            if (alternativeKey != null && !alternativeKey.isBlank()) {
                Puzzle alternative = alternativesByKey.get(alternativeKey.trim());

                if (alternative == null
                        || alternative.getType() == PuzzleType.COLLABORATIVE
                        || !usedAlternativeIds.add(alternative.getId())) {
                    throw new SessionException(
                            SessionException.Reason.SOLO_MODE_NOT_SUPPORTED,
                            "Configured solo alternative '" + alternativeKey
                                    + "' for puzzle '" + puzzle.getPuzzleKey()
                                    + "' is invalid or unavailable."
                    );
                }

                Set<String> effectiveEvidence = new LinkedHashSet<>();
                if (alternative.getRequiredEvidenceKeys() != null) {
                    effectiveEvidence.addAll(alternative.getRequiredEvidenceKeys());
                }
                if (puzzle.getRequiredEvidenceKeys() != null) {
                    effectiveEvidence.addAll(puzzle.getRequiredEvidenceKeys());
                }

                resolvedEntries.add(new ResolvedPuzzleEntry(
                        alternative.getId(),
                        alternative.getNodeId(),
                        alternative.getPuzzleKey(),
                        puzzle.getId(),
                        puzzle.getPuzzleKey(),
                        puzzle.isFinalPuzzle() || alternative.isFinalPuzzle(),
                        effectiveEvidence
                ));
                continue;
            }

            if (puzzle.isOptional()) {
                // Optional collaborative puzzles without an alternative are omitted in Solo Mode.
                continue;
            }

            unresolvedMandatoryCollaborative.add(puzzle);
            blockedNodeIds.add(puzzle.getNodeId());
        }

        if (!unresolvedMandatoryCollaborative.isEmpty()) {
            validateSoloProgressionFeasibility(
                    missionVersionId,
                    nodes,
                    resolvedEntries,
                    blockedNodeIds,
                    unresolvedMandatoryCollaborative
            );
        }

        return new ResolvedMissionPlan(
                missionVersionId,
                SessionMode.SOLO,
                resolvedEntries,
                blockedNodeIds
        );
    }


    private void validateSoloProgressionFeasibility(
            UUID missionVersionId,
            List<MissionNode> nodes,
            List<ResolvedPuzzleEntry> resolvedEntries,
            Set<UUID> blockedNodeIds,
            List<Puzzle> unresolvedMandatoryCollaborative
    ) {
        MissionNode startNode = nodes.stream()
                .filter(MissionNode::isStartingNode)
                .findFirst()
                .orElse(null);

        if (startNode == null) {
            throw soloModeRejected(unresolvedMandatoryCollaborative);
        }

        Map<UUID, MissionNode> nodesById = new HashMap<>();
        for (MissionNode node : nodes) {
            nodesById.put(node.getId(), node);
        }

        List<UUID> nodeIds = nodes.stream()
                .map(MissionNode::getId)
                .toList();

        Set<UUID> validNodeIds = Set.copyOf(nodeIds);

        Map<UUID, Set<UUID>> adjacency = new HashMap<>();
        for (UUID nodeId : nodeIds) {
            adjacency.put(nodeId, new LinkedHashSet<>());
        }

        List<NodeConnection> connections = nodeIds.isEmpty()
                ? List.of()
                : connectionRepository.findBySourceNodeIdIn(nodeIds);

        for (NodeConnection connection : connections) {
            if (validNodeIds.contains(connection.getSourceNodeId())
                    && validNodeIds.contains(connection.getTargetNodeId())) {
                adjacency.get(connection.getSourceNodeId())
                        .add(connection.getTargetNodeId());

                adjacency.get(connection.getTargetNodeId())
                        .add(connection.getSourceNodeId());
            }
        }

        List<Evidence> allEvidence =
                evidenceRepository.findByNodeIdIn(nodeIds);

        Map<UUID, List<Evidence>> evidenceByNode = allEvidence.stream()
                .collect(Collectors.groupingBy(Evidence::getNodeId));

        Map<UUID, List<ResolvedPuzzleEntry>> puzzlesByNode =
                resolvedEntries.stream()
                        .collect(Collectors.groupingBy(ResolvedPuzzleEntry::nodeId));

        /*
         * Build the active Puzzle dependency information.
         *
         * Dependencies belonging to a replaced Collaborative Puzzle
         * are inherited by its Solo Alternative.
         */
        List<Puzzle> allVersionPuzzles = nodeIds.isEmpty()
                ? List.of()
                : puzzleRepository.findByNodeIdIn(nodeIds);

        Map<UUID, Puzzle> puzzlesById = allVersionPuzzles.stream()
                .collect(Collectors.toMap(
                        Puzzle::getId,
                        puzzle -> puzzle,
                        (first, second) -> first
                ));

        // These are the only Puzzle keys that exist in this Solo configuration.
        Set<String> activePuzzleKeys = new HashSet<>();

        for (ResolvedPuzzleEntry entry : resolvedEntries) {
            if (entry.puzzleKey() != null) {
                activePuzzleKeys.add(entry.puzzleKey());
            }

            if (entry.replacesPuzzleKey() != null) {
                activePuzzleKeys.add(entry.replacesPuzzleKey());
            }
        }

        /*
         * Map each resolved Puzzle ID to its effective required Puzzle keys.
         *
         * Requirements that refer to Puzzles omitted from Solo resolution
         * are ignored, so they cannot make Solo progression impossible.
         */
        Map<UUID, Set<String>> requiredPuzzleKeysById = new HashMap<>();

        for (ResolvedPuzzleEntry entry : resolvedEntries) {
            Set<String> requiredKeys = new LinkedHashSet<>();

            Puzzle resolvedPuzzle = puzzlesById.get(entry.puzzleId());

            if (resolvedPuzzle != null
                    && resolvedPuzzle.getRequiredPuzzleKeys() != null) {
                requiredKeys.addAll(resolvedPuzzle.getRequiredPuzzleKeys());
            }

            // Inherit dependencies from the original Collaborative Puzzle.
            if (entry.replacesPuzzleKey() != null) {
                Puzzle originalPuzzle = allVersionPuzzles.stream()
                        .filter(puzzle -> entry.replacesPuzzleKey()
                                .equals(puzzle.getPuzzleKey()))
                        .findFirst()
                        .orElse(null);

                if (originalPuzzle != null
                        && originalPuzzle.getRequiredPuzzleKeys() != null) {
                    requiredKeys.addAll(
                            originalPuzzle.getRequiredPuzzleKeys()
                    );
                }
            }

            // Only dependencies that exist in this resolved Solo mission apply.
            requiredKeys.retainAll(activePuzzleKeys);

            requiredPuzzleKeysById.put(entry.puzzleId(), requiredKeys);
        }

        List<NodeUnlockRule> allRules =
                unlockRuleRepository.findByMissionVersionId(missionVersionId);

        Map<UUID, List<NodeUnlockRule>> rulesByTargetNode =
                allRules.stream()
                        .collect(Collectors.groupingBy(
                                NodeUnlockRule::getTargetNodeId
                        ));

        List<UUID> ruleIds = allRules.stream()
                .map(NodeUnlockRule::getId)
                .toList();

        List<NodeUnlockCondition> allConditions = ruleIds.isEmpty()
                ? List.of()
                : unlockConditionRepository.findByNodeUnlockRuleIdIn(ruleIds);

        Map<UUID, List<NodeUnlockCondition>> conditionsByRuleId =
                allConditions.stream()
                        .collect(Collectors.groupingBy(
                                NodeUnlockCondition::getNodeUnlockRuleId
                        ));

        // Fixed-point simulation of everything reachable and completable in Solo Mode.
        Set<UUID> reachableNodeIds = new LinkedHashSet<>();
        reachableNodeIds.add(startNode.getId());

        Set<UUID> completedNodeIds = new HashSet<>();
        Set<String> completedNodeKeys = new HashSet<>();
        Set<UUID> solvedPuzzleIds = new HashSet<>();
        Set<String> solvedPuzzleKeys = new HashSet<>();
        Set<String> discoveredEvidenceKeys = new HashSet<>();
        Set<UUID> solvableFinalPuzzleIds = new HashSet<>();

        boolean changed = true;

        while (changed) {
            changed = false;

            // 1. Discover all evidence in reachable nodes.
            for (UUID nodeId : reachableNodeIds) {
                for (Evidence evidence :
                        evidenceByNode.getOrDefault(nodeId, List.of())) {

                    if (discoveredEvidenceKeys.add(
                            evidence.getEvidenceKey()
                    )) {
                        changed = true;
                    }
                }
            }

            // 2. Solve all active puzzles whose prerequisites are met.
            for (ResolvedPuzzleEntry entry : resolvedEntries) {
                if (solvedPuzzleIds.contains(entry.puzzleId())) {
                    continue;
                }

                if (!reachableNodeIds.contains(entry.nodeId())) {
                    continue;
                }

                // Check required evidence for final puzzles.
                if (entry.effectiveFinalPuzzle()
                        && !discoveredEvidenceKeys.containsAll(
                        entry.requiredEvidenceKeys()
                )) {
                    continue;
                }

                // Check Puzzle dependencies (AND: all must be solved).
                Set<String> requiredPuzzleKeys =
                        requiredPuzzleKeysById.getOrDefault(
                                entry.puzzleId(),
                                Set.of()
                        );

                if (!solvedPuzzleKeys.containsAll(requiredPuzzleKeys)) {
                    continue;
                }

                solvedPuzzleIds.add(entry.puzzleId());

                if (entry.puzzleKey() != null) {
                    solvedPuzzleKeys.add(entry.puzzleKey());
                }

                if (entry.replacesPuzzleKey() != null) {
                    solvedPuzzleKeys.add(entry.replacesPuzzleKey());
                }

                if (entry.effectiveFinalPuzzle()) {
                    solvableFinalPuzzleIds.add(entry.puzzleId());
                }

                changed = true;
            }

            // 3. Complete reachable non-blocked nodes once all their
            // active puzzles and evidence are done.
            for (UUID nodeId : reachableNodeIds) {
                if (completedNodeIds.contains(nodeId)
                        || blockedNodeIds.contains(nodeId)) {
                    continue;
                }

                boolean allPuzzlesDone =
                        puzzlesByNode.getOrDefault(nodeId, List.of())
                                .stream()
                                .allMatch(entry ->
                                        solvedPuzzleIds.contains(entry.puzzleId())
                                );

                boolean allEvidenceDone =
                        evidenceByNode.getOrDefault(nodeId, List.of())
                                .stream()
                                .allMatch(evidence ->
                                        discoveredEvidenceKeys.contains(
                                                evidence.getEvidenceKey()
                                        )
                                );

                if (allPuzzlesDone && allEvidenceDone) {
                    completedNodeIds.add(nodeId);

                    MissionNode node = nodesById.get(nodeId);

                    if (node != null && node.getNodeKey() != null) {
                        completedNodeKeys.add(node.getNodeKey());
                    }

                    changed = true;
                }
            }

            // 4. Expand to connected neighbors whose unlock rules are satisfied.
            List<UUID> newlyReachable = new ArrayList<>();

            for (UUID nodeId : reachableNodeIds) {
                for (UUID neighborId :
                        adjacency.getOrDefault(nodeId, Set.of())) {

                    if (reachableNodeIds.contains(neighborId)) {
                        continue;
                    }

                    List<NodeUnlockRule> targetRules =
                            rulesByTargetNode.getOrDefault(
                                    neighborId,
                                    List.of()
                            );

                    if (targetRules.isEmpty()
                            || areRulesSatisfied(
                            targetRules,
                            conditionsByRuleId,
                            completedNodeKeys,
                            solvedPuzzleKeys,
                            discoveredEvidenceKeys
                    )) {
                        newlyReachable.add(neighborId);
                    }
                }
            }

            if (reachableNodeIds.addAll(newlyReachable)) {
                changed = true;
            }
        }

        // Mission completion requires at least one reachable, solvable final puzzle.
        if (solvableFinalPuzzleIds.isEmpty()) {
            throw soloModeRejected(unresolvedMandatoryCollaborative);
        }

        // Collect all puzzle keys and node keys participating in unlock rules.
        Set<String> referencedPuzzleKeys = new HashSet<>();
        Set<String> referencedNodeKeys = new HashSet<>();

        for (NodeUnlockCondition condition : allConditions) {
            if (condition.getConditionType()
                    == UnlockConditionType.PUZZLE_SOLVED) {

                referencedPuzzleKeys.add(condition.getReferenceKey());

            } else if (condition.getConditionType()
                    == UnlockConditionType.NODE_COMPLETED) {

                referencedNodeKeys.add(condition.getReferenceKey());
            }
        }

        // Every unresolved mandatory non-final collaborative puzzle must belong
        // to a gated progression branch that was bypassed by an alternative path.
        for (Puzzle mandatory : unresolvedMandatoryCollaborative) {
            if (mandatory.isFinalPuzzle()) {
                // Another reachable, solvable final puzzle already exists.
                continue;
            }

            MissionNode puzzleNode = nodesById.get(mandatory.getNodeId());

            String nodeKey = puzzleNode != null
                    ? puzzleNode.getNodeKey()
                    : null;

            boolean partOfBypassedUnlockBranch =
                    referencedPuzzleKeys.contains(mandatory.getPuzzleKey())
                            || (nodeKey != null
                            && referencedNodeKeys.contains(nodeKey));

            if (!partOfBypassedUnlockBranch) {
                throw soloModeRejected(List.of(mandatory));
            }
        }
    }


    private boolean areRulesSatisfied(
            List<NodeUnlockRule> rules,
            Map<UUID, List<NodeUnlockCondition>> conditionsByRuleId,
            Set<String> completedNodeKeys,
            Set<String> solvedPuzzleKeys,
            Set<String> discoveredEvidenceKeys
    ) {
        return rules.stream().anyMatch(rule -> {
            List<NodeUnlockCondition> conditions =
                    conditionsByRuleId.getOrDefault(rule.getId(), List.of());

            if (conditions.isEmpty()) {
                return false;
            }

            if (rule.getOperator() == UnlockOperator.OR) {
                return conditions.stream().anyMatch(condition -> isConditionSatisfied(
                        condition,
                        completedNodeKeys,
                        solvedPuzzleKeys,
                        discoveredEvidenceKeys
                ));
            }

            return conditions.stream().allMatch(condition -> isConditionSatisfied(
                    condition,
                    completedNodeKeys,
                    solvedPuzzleKeys,
                    discoveredEvidenceKeys
            ));
        });
    }

    private boolean isConditionSatisfied(
            NodeUnlockCondition condition,
            Set<String> completedNodeKeys,
            Set<String> solvedPuzzleKeys,
            Set<String> discoveredEvidenceKeys
    ) {
        if (condition.getConditionType() == null || condition.getReferenceKey() == null) {
            return false;
        }

        return switch (condition.getConditionType()) {
            case NODE_COMPLETED -> completedNodeKeys.contains(condition.getReferenceKey());
            case PUZZLE_SOLVED -> solvedPuzzleKeys.contains(condition.getReferenceKey());
            case EVIDENCE_DISCOVERED -> discoveredEvidenceKeys.contains(condition.getReferenceKey());
        };
    }

    /**
     * Compatibility fallback for sessions created directly without MissionSessionService
     * (for example legacy rows or direct-entity integration tests).
     */
    private List<SessionResolvedPuzzle> fallbackResolvedPuzzles(MissionSession session) {
        List<MissionNode> nodes = nodeRepository.findByMissionVersionId(session.getMissionVersionId());
        if (nodes.isEmpty()) {
            return List.of();
        }

        List<UUID> nodeIds = nodes.stream().map(MissionNode::getId).toList();
        List<Puzzle> allPuzzles = puzzleRepository.findByNodeIdIn(nodeIds);

        if (session.getMode() == SessionMode.TEAM) {
            return allPuzzles.stream()
                    .filter(puzzle -> !puzzle.isAlternativeOnly())
                    .map(puzzle -> new SessionResolvedPuzzle(
                            session.getId(),
                            puzzle.getId(),
                            puzzle.getNodeId(),
                            puzzle.getPuzzleKey(),
                            null,
                            null,
                            puzzle.isFinalPuzzle()
                    ))
                    .toList();
        }

        Map<String, Puzzle> alternativesByKey = allPuzzles.stream()
                .filter(Puzzle::isAlternativeOnly)
                .collect(Collectors.toMap(
                        Puzzle::getPuzzleKey,
                        puzzle -> puzzle,
                        (first, second) -> first
                ));

        List<SessionResolvedPuzzle> result = new ArrayList<>();
        for (Puzzle puzzle : allPuzzles) {
            if (puzzle.isAlternativeOnly()) {
                continue;
            }
            if (puzzle.getType() != PuzzleType.COLLABORATIVE) {
                result.add(new SessionResolvedPuzzle(
                        session.getId(),
                        puzzle.getId(),
                        puzzle.getNodeId(),
                        puzzle.getPuzzleKey(),
                        null,
                        null,
                        puzzle.isFinalPuzzle()
                ));
            } else if (puzzle.getSoloAlternativeKey() != null
                    && !puzzle.getSoloAlternativeKey().isBlank()) {
                Puzzle alt = alternativesByKey.get(puzzle.getSoloAlternativeKey().trim());
                if (alt != null && alt.getType() != PuzzleType.COLLABORATIVE) {
                    result.add(new SessionResolvedPuzzle(
                            session.getId(),
                            alt.getId(),
                            alt.getNodeId(),
                            alt.getPuzzleKey(),
                            puzzle.getId(),
                            puzzle.getPuzzleKey(),
                            puzzle.isFinalPuzzle() || alt.isFinalPuzzle()
                    ));
                }
            }
        }
        return result;
    }

    private SessionException soloModeRejected(List<Puzzle> blockingPuzzles) {
        String puzzleKeys = blockingPuzzles.stream()
                .map(Puzzle::getPuzzleKey)
                .collect(Collectors.joining(", "));

        return new SessionException(
                SessionException.Reason.SOLO_MODE_NOT_SUPPORTED,
                "This mission cannot be started in Solo Mode because required collaborative objective(s) "
                        + "have no valid solo alternative or alternative progression path: "
                        + puzzleKeys + "."
        );
    }
}