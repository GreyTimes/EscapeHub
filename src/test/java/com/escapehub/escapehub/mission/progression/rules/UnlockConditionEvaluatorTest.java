package com.escapehub.escapehub.mission.progression.rules;

import com.escapehub.escapehub.evidence.entity.Evidence;
import com.escapehub.escapehub.evidence.repository.EvidenceRepository;
import com.escapehub.escapehub.evidence.session.SessionEvidenceDiscovery;
import com.escapehub.escapehub.evidence.session.SessionEvidenceDiscoveryRepository;
import com.escapehub.escapehub.mission.definition.entity.NodeUnlockCondition;
import com.escapehub.escapehub.mission.definition.entity.NodeUnlockRule;
import com.escapehub.escapehub.mission.definition.entity.UnlockConditionType;
import com.escapehub.escapehub.mission.definition.entity.UnlockOperator;
import com.escapehub.escapehub.mission.definition.repository.NodeUnlockConditionRepository;
import com.escapehub.escapehub.mission.definition.repository.NodeUnlockRuleRepository;
import com.escapehub.escapehub.mission.map.entity.MissionNode;
import com.escapehub.escapehub.mission.map.repository.MissionNodeRepository;
import com.escapehub.escapehub.mission.progression.entity.NodeProgressStatus;
import com.escapehub.escapehub.mission.progression.entity.SessionNodeProgress;
import com.escapehub.escapehub.mission.progression.repository.SessionNodeProgressRepository;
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
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UnlockConditionEvaluatorTest {

    @Mock
    private NodeUnlockRuleRepository ruleRepository;
    @Mock
    private NodeUnlockConditionRepository conditionRepository;
    @Mock
    private MissionNodeRepository missionNodeRepository;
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
    private MissionResolutionService missionResolutionService;
    private UnlockConditionEvaluator evaluator;

    private final UUID sessionId = UUID.randomUUID();
    private final UUID missionVersionId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final UUID entryNodeId = UUID.randomUUID();
    private final UUID libraryNodeId = UUID.randomUUID();
    private final UUID vaultNodeId = UUID.randomUUID();

    private MissionNode entryNode;
    private MissionNode libraryNode;
    private MissionNode vaultNode;

    @BeforeEach
    void setUp() {
        evaluator = new UnlockConditionEvaluator(
                ruleRepository,
                conditionRepository,
                missionNodeRepository,
                nodeProgressRepository,
                puzzleRepository,
                puzzleProgressRepository,
                evidenceRepository,
                evidenceDiscoveryRepository,
                missionResolutionService
        );

        entryNode = createNode(entryNodeId, "entry");
        libraryNode = createNode(libraryNodeId, "library");
        vaultNode = createNode(vaultNodeId, "vault");
    }

    private MissionNode createNode(UUID id, String key) {
        MissionNode node = new MissionNode();
        node.setId(id);
        node.setMissionVersionId(missionVersionId);
        node.setNodeKey(key);
        node.setTitle(key);
        return node;
    }

    private NodeUnlockRule createRule(UUID targetNodeId, UnlockOperator operator) {
        NodeUnlockRule rule = new NodeUnlockRule();
        rule.setId(UUID.randomUUID());
        rule.setMissionVersionId(missionVersionId);
        rule.setTargetNodeId(targetNodeId);
        rule.setOperator(operator);
        return rule;
    }

    private NodeUnlockCondition createCondition(UUID ruleId, UnlockConditionType type, String referenceKey) {
        NodeUnlockCondition condition = new NodeUnlockCondition();
        condition.setId(UUID.randomUUID());
        condition.setNodeUnlockRuleId(ruleId);
        condition.setConditionType(type);
        condition.setReferenceKey(referenceKey);
        return condition;
    }

    @Test
    void nodeWithoutUnlockRulesIsAlwaysUnlocked() {
        when(ruleRepository.findByMissionVersionIdAndTargetNodeId(missionVersionId, entryNodeId))
                .thenReturn(List.of());

        assertTrue(evaluator.isNodeUnlocked(sessionId, missionVersionId, entryNodeId));
    }

    @Test
    void nodeCompletedConditionUnlocksOnlyWhenReferencedNodeIsCompleted() {
        NodeUnlockRule rule = createRule(libraryNodeId, UnlockOperator.AND);
        NodeUnlockCondition condition = createCondition(
                rule.getId(), UnlockConditionType.NODE_COMPLETED, "entry"
        );

        when(ruleRepository.findByMissionVersionIdAndTargetNodeId(missionVersionId, libraryNodeId))
                .thenReturn(List.of(rule));
        when(missionNodeRepository.findByMissionVersionId(missionVersionId))
                .thenReturn(List.of(entryNode, libraryNode));
        when(conditionRepository.findByNodeUnlockRuleIdIn(List.of(rule.getId())))
                .thenReturn(List.of(condition));

        when(nodeProgressRepository.findBySessionIdAndStatus(sessionId, NodeProgressStatus.COMPLETED))
                .thenReturn(List.of());
        assertFalse(evaluator.isNodeUnlocked(sessionId, missionVersionId, libraryNodeId));

        SessionNodeProgress completedEntry = new SessionNodeProgress(
                sessionId, entryNodeId, NodeProgressStatus.COMPLETED
        );
        when(nodeProgressRepository.findBySessionIdAndStatus(sessionId, NodeProgressStatus.COMPLETED))
                .thenReturn(List.of(completedEntry));
        assertTrue(evaluator.isNodeUnlocked(sessionId, missionVersionId, libraryNodeId));
    }

    @Test
    void puzzleSolvedConditionUnlocksAfterPuzzleIsSolved() {
        UUID puzzleId = UUID.randomUUID();
        Puzzle puzzle = new Puzzle(entryNodeId, "archive-code", "Question?", "B", false);
        puzzle.setId(puzzleId);

        NodeUnlockRule rule = createRule(libraryNodeId, UnlockOperator.AND);
        NodeUnlockCondition condition = createCondition(
                rule.getId(), UnlockConditionType.PUZZLE_SOLVED, "archive-code"
        );

        when(ruleRepository.findByMissionVersionIdAndTargetNodeId(missionVersionId, libraryNodeId))
                .thenReturn(List.of(rule));
        when(missionNodeRepository.findByMissionVersionId(missionVersionId))
                .thenReturn(List.of(entryNode, libraryNode));
        when(conditionRepository.findByNodeUnlockRuleIdIn(List.of(rule.getId())))
                .thenReturn(List.of(condition));
        when(puzzleRepository.findByNodeIdIn(List.of(entryNodeId, libraryNodeId)))
                .thenReturn(List.of(puzzle));

        when(puzzleProgressRepository.findBySessionIdAndPuzzleIdIn(sessionId, List.of(puzzleId)))
                .thenReturn(List.of());
        assertFalse(evaluator.isNodeUnlocked(sessionId, missionVersionId, libraryNodeId));

        SessionPuzzleProgress solvedProgress = new SessionPuzzleProgress(sessionId, puzzleId);
        solvedProgress.markSolved(userId);
        when(puzzleProgressRepository.findBySessionIdAndPuzzleIdIn(sessionId, List.of(puzzleId)))
                .thenReturn(List.of(solvedProgress));
        assertTrue(evaluator.isNodeUnlocked(sessionId, missionVersionId, libraryNodeId));
    }

    @Test
    void evidenceDiscoveredConditionUnlocksAfterEvidenceIsDiscovered() {
        UUID evidenceId = UUID.randomUUID();
        Evidence evidence = new Evidence(libraryNodeId, "catalogue-card", "Catalogue Card", "1894");
        evidence.setId(evidenceId);

        NodeUnlockRule rule = createRule(vaultNodeId, UnlockOperator.AND);
        NodeUnlockCondition condition = createCondition(
                rule.getId(), UnlockConditionType.EVIDENCE_DISCOVERED, "catalogue-card"
        );

        when(ruleRepository.findByMissionVersionIdAndTargetNodeId(missionVersionId, vaultNodeId))
                .thenReturn(List.of(rule));
        when(missionNodeRepository.findByMissionVersionId(missionVersionId))
                .thenReturn(List.of(libraryNode, vaultNode));
        when(conditionRepository.findByNodeUnlockRuleIdIn(List.of(rule.getId())))
                .thenReturn(List.of(condition));
        when(evidenceRepository.findByNodeIdIn(List.of(libraryNodeId, vaultNodeId)))
                .thenReturn(List.of(evidence));

        when(evidenceDiscoveryRepository.findAllBySessionIdOrderByDiscoveredAtAsc(sessionId))
                .thenReturn(List.of());
        assertFalse(evaluator.isNodeUnlocked(sessionId, missionVersionId, vaultNodeId));

        SessionEvidenceDiscovery discovery = new SessionEvidenceDiscovery(
                sessionId, evidenceId, userId, Instant.now()
        );
        when(evidenceDiscoveryRepository.findAllBySessionIdOrderByDiscoveredAtAsc(sessionId))
                .thenReturn(List.of(discovery));
        assertTrue(evaluator.isNodeUnlocked(sessionId, missionVersionId, vaultNodeId));
    }

    @Test
    void andRuleRequiresAllConditionsToBeSatisfied() {
        UUID puzzleId = UUID.randomUUID();
        Puzzle puzzle = new Puzzle(entryNodeId, "archive-code", "Question?", "B", false);
        puzzle.setId(puzzleId);

        UUID evidenceId = UUID.randomUUID();
        Evidence evidence = new Evidence(libraryNodeId, "catalogue-card", "Card", "1894");
        evidence.setId(evidenceId);

        NodeUnlockRule andRule = createRule(vaultNodeId, UnlockOperator.AND);
        NodeUnlockCondition puzzleCond = createCondition(
                andRule.getId(), UnlockConditionType.PUZZLE_SOLVED, "archive-code"
        );
        NodeUnlockCondition evidenceCond = createCondition(
                andRule.getId(), UnlockConditionType.EVIDENCE_DISCOVERED, "catalogue-card"
        );

        when(ruleRepository.findByMissionVersionIdAndTargetNodeId(missionVersionId, vaultNodeId))
                .thenReturn(List.of(andRule));
        when(missionNodeRepository.findByMissionVersionId(missionVersionId))
                .thenReturn(List.of(entryNode, libraryNode, vaultNode));
        when(conditionRepository.findByNodeUnlockRuleIdIn(List.of(andRule.getId())))
                .thenReturn(List.of(puzzleCond, evidenceCond));
        when(puzzleRepository.findByNodeIdIn(List.of(entryNodeId, libraryNodeId, vaultNodeId)))
                .thenReturn(List.of(puzzle));
        when(evidenceRepository.findByNodeIdIn(List.of(entryNodeId, libraryNodeId, vaultNodeId)))
                .thenReturn(List.of(evidence));

        SessionPuzzleProgress solvedPuzzle = new SessionPuzzleProgress(sessionId, puzzleId);
        solvedPuzzle.markSolved(userId);
        when(puzzleProgressRepository.findBySessionIdAndPuzzleIdIn(sessionId, List.of(puzzleId)))
                .thenReturn(List.of(solvedPuzzle));

        when(evidenceDiscoveryRepository.findAllBySessionIdOrderByDiscoveredAtAsc(sessionId))
                .thenReturn(List.of());
        assertFalse(evaluator.isNodeUnlocked(sessionId, missionVersionId, vaultNodeId));

        when(evidenceDiscoveryRepository.findAllBySessionIdOrderByDiscoveredAtAsc(sessionId))
                .thenReturn(List.of(new SessionEvidenceDiscovery(sessionId, evidenceId, userId, Instant.now())));
        assertTrue(evaluator.isNodeUnlocked(sessionId, missionVersionId, vaultNodeId));
    }

    @Test
    void orRuleRequiresAtLeastOneConditionToBeSatisfied() {
        UUID puzzleId = UUID.randomUUID();
        Puzzle puzzle = new Puzzle(entryNodeId, "archive-code", "Question?", "B", false);
        puzzle.setId(puzzleId);

        NodeUnlockRule orRule = createRule(libraryNodeId, UnlockOperator.OR);
        NodeUnlockCondition puzzleCond = createCondition(
                orRule.getId(), UnlockConditionType.PUZZLE_SOLVED, "archive-code"
        );
        NodeUnlockCondition nodeCond = createCondition(
                orRule.getId(), UnlockConditionType.NODE_COMPLETED, "entry"
        );

        when(ruleRepository.findByMissionVersionIdAndTargetNodeId(missionVersionId, libraryNodeId))
                .thenReturn(List.of(orRule));
        when(missionNodeRepository.findByMissionVersionId(missionVersionId))
                .thenReturn(List.of(entryNode, libraryNode));
        when(conditionRepository.findByNodeUnlockRuleIdIn(List.of(orRule.getId())))
                .thenReturn(List.of(puzzleCond, nodeCond));
        when(puzzleRepository.findByNodeIdIn(List.of(entryNodeId, libraryNodeId)))
                .thenReturn(List.of(puzzle));
        when(nodeProgressRepository.findBySessionIdAndStatus(sessionId, NodeProgressStatus.COMPLETED))
                .thenReturn(List.of());

        SessionPuzzleProgress solvedPuzzle = new SessionPuzzleProgress(sessionId, puzzleId);
        solvedPuzzle.markSolved(userId);
        when(puzzleProgressRepository.findBySessionIdAndPuzzleIdIn(sessionId, List.of(puzzleId)))
                .thenReturn(List.of(solvedPuzzle));

        assertTrue(evaluator.isNodeUnlocked(sessionId, missionVersionId, libraryNodeId));
    }

    @Test
    void multipleRulesForSameNodeAreEvaluatedWithOrLogic() {
        UUID evidence1Id = UUID.randomUUID();
        UUID evidence2Id = UUID.randomUUID();
        Evidence evidence1 = new Evidence(libraryNodeId, "catalogue-card", "Card", "1894");
        evidence1.setId(evidence1Id);
        Evidence evidence2 = new Evidence(entryNodeId, "signed-note", "Note", "Blackwood");
        evidence2.setId(evidence2Id);

        UUID puzzleId = UUID.randomUUID();
        Puzzle puzzle = new Puzzle(libraryNodeId, "library-year", "Year?", "1894", false);
        puzzle.setId(puzzleId);

        // Rule 1 (AND): requires both evidence items (will be false)
        NodeUnlockRule rule1 = createRule(vaultNodeId, UnlockOperator.AND);
        NodeUnlockCondition r1c1 = createCondition(
                rule1.getId(), UnlockConditionType.EVIDENCE_DISCOVERED, "catalogue-card"
        );
        NodeUnlockCondition r1c2 = createCondition(
                rule1.getId(), UnlockConditionType.EVIDENCE_DISCOVERED, "signed-note"
        );

        // Rule 2 (OR): requires library-year puzzle OR entry completed (will be true)
        NodeUnlockRule rule2 = createRule(vaultNodeId, UnlockOperator.OR);
        NodeUnlockCondition r2c1 = createCondition(
                rule2.getId(), UnlockConditionType.PUZZLE_SOLVED, "library-year"
        );
        NodeUnlockCondition r2c2 = createCondition(
                rule2.getId(), UnlockConditionType.NODE_COMPLETED, "entry"
        );

        List<UUID> allNodeIds = List.of(entryNodeId, libraryNodeId, vaultNodeId);

        when(ruleRepository.findByMissionVersionIdAndTargetNodeId(missionVersionId, vaultNodeId))
                .thenReturn(List.of(rule1, rule2));
        when(missionNodeRepository.findByMissionVersionId(missionVersionId))
                .thenReturn(List.of(entryNode, libraryNode, vaultNode));
        when(conditionRepository.findByNodeUnlockRuleIdIn(List.of(rule1.getId(), rule2.getId())))
                .thenReturn(List.of(r1c1, r1c2, r2c1, r2c2));
        when(nodeProgressRepository.findBySessionIdAndStatus(sessionId, NodeProgressStatus.COMPLETED))
                .thenReturn(List.of());
        when(evidenceRepository.findByNodeIdIn(allNodeIds)).thenReturn(List.of(evidence1, evidence2));
        when(evidenceDiscoveryRepository.findAllBySessionIdOrderByDiscoveredAtAsc(sessionId))
                .thenReturn(List.of(new SessionEvidenceDiscovery(sessionId, evidence1Id, userId, Instant.now())));
        when(puzzleRepository.findByNodeIdIn(allNodeIds)).thenReturn(List.of(puzzle));

        SessionPuzzleProgress solvedPuzzle = new SessionPuzzleProgress(sessionId, puzzleId);
        solvedPuzzle.markSolved(userId);
        when(puzzleProgressRepository.findBySessionIdAndPuzzleIdIn(sessionId, List.of(puzzleId)))
                .thenReturn(List.of(solvedPuzzle));

        assertTrue(evaluator.isNodeUnlocked(sessionId, missionVersionId, vaultNodeId));
    }

    @Test
    void evaluateUnlockStatusesReturnsStatusForEveryNode() {
        NodeUnlockRule libraryRule = createRule(libraryNodeId, UnlockOperator.AND);
        NodeUnlockCondition cond = createCondition(
                libraryRule.getId(), UnlockConditionType.NODE_COMPLETED, "entry"
        );

        when(ruleRepository.findByMissionVersionId(missionVersionId))
                .thenReturn(List.of(libraryRule));
        when(conditionRepository.findByNodeUnlockRuleIdIn(List.of(libraryRule.getId())))
                .thenReturn(List.of(cond));
        when(nodeProgressRepository.findBySessionIdAndStatus(sessionId, NodeProgressStatus.COMPLETED))
                .thenReturn(List.of());

        Map<UUID, Boolean> statuses = evaluator.evaluateUnlockStatuses(
                sessionId, missionVersionId, List.of(entryNode, libraryNode)
        );

        assertTrue(statuses.get(entryNodeId));
        assertFalse(statuses.get(libraryNodeId));
    }
}