package com.escapehub.escapehub.mission.progression.rules;

import com.escapehub.escapehub.evidence.entity.Evidence;
import com.escapehub.escapehub.evidence.repository.EvidenceRepository;
import com.escapehub.escapehub.evidence.session.SessionEvidenceDiscovery;
import com.escapehub.escapehub.evidence.session.SessionEvidenceDiscoveryRepository;
import com.escapehub.escapehub.mission.definition.entity.NodeUnlockCondition;
import com.escapehub.escapehub.mission.definition.entity.NodeUnlockRule;
import com.escapehub.escapehub.mission.definition.entity.UnlockOperator;
import com.escapehub.escapehub.mission.definition.repository.NodeUnlockConditionRepository;
import com.escapehub.escapehub.mission.definition.repository.NodeUnlockRuleRepository;
import com.escapehub.escapehub.mission.map.entity.MissionNode;
import com.escapehub.escapehub.mission.map.repository.MissionNodeRepository;
import com.escapehub.escapehub.mission.progression.entity.NodeProgressStatus;
import com.escapehub.escapehub.mission.progression.entity.SessionNodeProgress;
import com.escapehub.escapehub.mission.progression.repository.SessionNodeProgressRepository;
import com.escapehub.escapehub.mission.resolution.service.MissionResolutionService;
import com.escapehub.escapehub.puzzle.entity.Puzzle;
import com.escapehub.escapehub.puzzle.entity.SessionPuzzleProgress;
import com.escapehub.escapehub.puzzle.repository.PuzzleRepository;
import com.escapehub.escapehub.puzzle.repository.SessionPuzzleProgressRepository;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
public class UnlockConditionEvaluator {

    private final NodeUnlockRuleRepository ruleRepository;
    private final NodeUnlockConditionRepository conditionRepository;
    private final MissionNodeRepository missionNodeRepository;
    private final SessionNodeProgressRepository nodeProgressRepository;
    private final PuzzleRepository puzzleRepository;
    private final SessionPuzzleProgressRepository puzzleProgressRepository;
    private final EvidenceRepository evidenceRepository;
    private final SessionEvidenceDiscoveryRepository evidenceDiscoveryRepository;
    private final MissionResolutionService missionResolutionService;

    public UnlockConditionEvaluator(
            NodeUnlockRuleRepository ruleRepository,
            NodeUnlockConditionRepository conditionRepository,
            MissionNodeRepository missionNodeRepository,
            SessionNodeProgressRepository nodeProgressRepository,
            PuzzleRepository puzzleRepository,
            SessionPuzzleProgressRepository puzzleProgressRepository,
            EvidenceRepository evidenceRepository,
            SessionEvidenceDiscoveryRepository evidenceDiscoveryRepository,
            MissionResolutionService missionResolutionService
    ) {
        this.ruleRepository = ruleRepository;
        this.conditionRepository = conditionRepository;
        this.missionNodeRepository = missionNodeRepository;
        this.nodeProgressRepository = nodeProgressRepository;
        this.puzzleRepository = puzzleRepository;
        this.puzzleProgressRepository = puzzleProgressRepository;
        this.evidenceRepository = evidenceRepository;
        this.evidenceDiscoveryRepository = evidenceDiscoveryRepository;
        this.missionResolutionService = missionResolutionService;
    }

    public boolean isNodeUnlocked(UUID sessionId, UUID missionVersionId, UUID targetNodeId) {
        List<NodeUnlockRule> rules = ruleRepository.findByMissionVersionIdAndTargetNodeId(
                missionVersionId,
                targetNodeId
        );

        if (rules.isEmpty()) {
            return true;
        }

        List<MissionNode> nodes = missionNodeRepository.findByMissionVersionId(missionVersionId);
        SessionEvaluationState state = loadSessionState(sessionId, nodes);
        Map<UUID, List<NodeUnlockCondition>> conditionsByRuleId = loadConditionsByRuleId(rules);

        return areRulesSatisfied(rules, conditionsByRuleId, state);
    }

    public Map<UUID, Boolean> evaluateUnlockStatuses(
            UUID sessionId,
            UUID missionVersionId,
            List<MissionNode> nodes
    ) {
        Map<UUID, Boolean> result = new HashMap<>();
        if (nodes == null || nodes.isEmpty()) {
            return result;
        }

        List<NodeUnlockRule> allRules = ruleRepository.findByMissionVersionId(missionVersionId);
        if (allRules.isEmpty()) {
            for (MissionNode node : nodes) {
                result.put(node.getId(), true);
            }
            return result;
        }

        SessionEvaluationState state = loadSessionState(sessionId, nodes);
        Map<UUID, List<NodeUnlockCondition>> conditionsByRuleId = loadConditionsByRuleId(allRules);
        Map<UUID, List<NodeUnlockRule>> rulesByTargetNodeId = allRules.stream()
                .collect(Collectors.groupingBy(NodeUnlockRule::getTargetNodeId));

        for (MissionNode node : nodes) {
            List<NodeUnlockRule> nodeRules = rulesByTargetNodeId.getOrDefault(node.getId(), List.of());
            boolean unlocked = nodeRules.isEmpty()
                    || areRulesSatisfied(nodeRules, conditionsByRuleId, state);
            result.put(node.getId(), unlocked);
        }

        return result;
    }

    private boolean areRulesSatisfied(
            List<NodeUnlockRule> rules,
            Map<UUID, List<NodeUnlockCondition>> conditionsByRuleId,
            SessionEvaluationState state
    ) {
        return rules.stream()
                .anyMatch(rule -> isRuleSatisfied(
                        rule,
                        conditionsByRuleId.getOrDefault(rule.getId(), List.of()),
                        state
                ));
    }

    private boolean isRuleSatisfied(
            NodeUnlockRule rule,
            List<NodeUnlockCondition> conditions,
            SessionEvaluationState state
    ) {
        if (conditions.isEmpty()) {
            return false;
        }

        if (rule.getOperator() == UnlockOperator.OR) {
            return conditions.stream().anyMatch(condition -> isConditionSatisfied(condition, state));
        }

        return conditions.stream().allMatch(condition -> isConditionSatisfied(condition, state));
    }

    private boolean isConditionSatisfied(NodeUnlockCondition condition, SessionEvaluationState state) {
        if (condition.getConditionType() == null || condition.getReferenceKey() == null) {
            return false;
        }

        return switch (condition.getConditionType()) {
            case NODE_COMPLETED -> state.completedNodeKeys().contains(condition.getReferenceKey());
            case PUZZLE_SOLVED -> state.solvedPuzzleKeys().contains(condition.getReferenceKey());
            case EVIDENCE_DISCOVERED -> state.discoveredEvidenceKeys().contains(condition.getReferenceKey());
        };
    }

    private Map<UUID, List<NodeUnlockCondition>> loadConditionsByRuleId(List<NodeUnlockRule> rules) {
        List<UUID> ruleIds = rules.stream()
                .map(NodeUnlockRule::getId)
                .toList();

        return conditionRepository.findByNodeUnlockRuleIdIn(ruleIds).stream()
                .collect(Collectors.groupingBy(NodeUnlockCondition::getNodeUnlockRuleId));
    }

    private SessionEvaluationState loadSessionState(UUID sessionId, List<MissionNode> nodes) {
        List<UUID> nodeIds = nodes.stream()
                .map(MissionNode::getId)
                .toList();

        Set<UUID> completedNodeIds = nodeProgressRepository
                .findBySessionIdAndStatus(sessionId, NodeProgressStatus.COMPLETED).stream()
                .map(SessionNodeProgress::getNodeId)
                .collect(Collectors.toSet());

        Set<String> completedNodeKeys = nodes.stream()
                .filter(node -> completedNodeIds.contains(node.getId()))
                .filter(node -> !missionResolutionService.isNodeBlockedForCompletion(sessionId, node.getId()))
                .map(MissionNode::getNodeKey)
                .collect(Collectors.toSet());

        Set<String> solvedPuzzleKeys = Set.of();
        if (!nodeIds.isEmpty()) {
            List<Puzzle> puzzles = puzzleRepository.findByNodeIdIn(nodeIds);
            if (!puzzles.isEmpty()) {
                List<UUID> puzzleIds = puzzles.stream().map(Puzzle::getId).toList();
                Set<UUID> solvedPuzzleIds = puzzleProgressRepository
                        .findBySessionIdAndPuzzleIdIn(sessionId, puzzleIds).stream()
                        .filter(SessionPuzzleProgress::isSolved)
                        .map(SessionPuzzleProgress::getPuzzleId)
                        .collect(Collectors.toSet());

                if (missionResolutionService.hasResolution(sessionId)) {
                    solvedPuzzleKeys = missionResolutionService.getSatisfiedPuzzleKeys(
                            sessionId,
                            solvedPuzzleIds,
                            puzzles
                    );
                } else {
                    solvedPuzzleKeys = puzzles.stream()
                            .filter(puzzle -> solvedPuzzleIds.contains(puzzle.getId()))
                            .map(Puzzle::getPuzzleKey)
                            .collect(Collectors.toSet());
                }
            }
        }

        Set<String> discoveredEvidenceKeys = Set.of();
        if (!nodeIds.isEmpty()) {
            List<Evidence> evidences = evidenceRepository.findByNodeIdIn(nodeIds);
            if (!evidences.isEmpty()) {
                Set<UUID> discoveredEvidenceIds = evidenceDiscoveryRepository
                        .findAllBySessionIdOrderByDiscoveredAtAsc(sessionId).stream()
                        .map(SessionEvidenceDiscovery::getEvidenceId)
                        .collect(Collectors.toSet());

                discoveredEvidenceKeys = evidences.stream()
                        .filter(evidence -> discoveredEvidenceIds.contains(evidence.getId()))
                        .map(Evidence::getEvidenceKey)
                        .collect(Collectors.toSet());
            }
        }

        return new SessionEvaluationState(completedNodeKeys, solvedPuzzleKeys, discoveredEvidenceKeys);
    }

    private record SessionEvaluationState(
            Set<String> completedNodeKeys,
            Set<String> solvedPuzzleKeys,
            Set<String> discoveredEvidenceKeys
    ) {
    }
}