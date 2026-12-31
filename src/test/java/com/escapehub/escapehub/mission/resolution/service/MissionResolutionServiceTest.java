package com.escapehub.escapehub.mission.resolution.service;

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
import com.escapehub.escapehub.mission.resolution.model.ResolvedMissionPlan;
import com.escapehub.escapehub.mission.resolution.repository.SessionMissionResolutionRepository;
import com.escapehub.escapehub.mission.resolution.repository.SessionResolvedPuzzleRepository;
import com.escapehub.escapehub.mission.session.entity.SessionMode;
import com.escapehub.escapehub.mission.session.service.SessionException;
import com.escapehub.escapehub.puzzle.entity.Puzzle;
import com.escapehub.escapehub.puzzle.entity.PuzzleType;
import com.escapehub.escapehub.puzzle.repository.PuzzleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MissionResolutionServiceTest {

    @Mock
    private MissionNodeRepository nodeRepository;
    @Mock
    private NodeConnectionRepository connectionRepository;
    @Mock
    private PuzzleRepository puzzleRepository;
    @Mock
    private EvidenceRepository evidenceRepository;
    @Mock
    private NodeUnlockRuleRepository unlockRuleRepository;
    @Mock
    private NodeUnlockConditionRepository unlockConditionRepository;
    @Mock
    private SessionMissionResolutionRepository resolutionRepository;
    @Mock
    private SessionResolvedPuzzleRepository resolvedPuzzleRepository;

    private MissionResolutionService service;

    private final UUID missionVersionId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new MissionResolutionService(
                nodeRepository,
                connectionRepository,
                puzzleRepository,
                evidenceRepository,
                unlockRuleRepository,
                unlockConditionRepository,
                resolutionRepository,
                resolvedPuzzleRepository
        );
    }

    @Test
    void teamModeKeepsOriginalConfigurationAndExcludesAlternativePuzzles() {
        MissionNode entry = node("entry", true);
        Puzzle standard = questionPuzzle(entry.getId(), "std", false, false);
        Puzzle collaborative = collaborativePuzzle(entry.getId(), "collab", false, false, "solo-alt");
        Puzzle soloAlt = questionPuzzle(entry.getId(), "solo-alt", false, true);

        when(nodeRepository.findByMissionVersionId(missionVersionId))
                .thenReturn(List.of(entry));
        when(puzzleRepository.findByNodeIdIn(List.of(entry.getId())))
                .thenReturn(List.of(standard, collaborative, soloAlt));

        ResolvedMissionPlan plan = service.resolveForSessionStart(missionVersionId, SessionMode.TEAM);

        assertEquals(SessionMode.TEAM, plan.mode());
        assertEquals(2, plan.puzzles().size());
        assertTrue(plan.puzzles().stream().anyMatch(p -> p.puzzleId().equals(standard.getId())));
        assertTrue(plan.puzzles().stream().anyMatch(p -> p.puzzleId().equals(collaborative.getId())));
        assertFalse(plan.puzzles().stream().anyMatch(p -> p.puzzleId().equals(soloAlt.getId())));
        assertTrue(plan.blockedNodeIds().isEmpty());
    }

    @Test
    void soloModeUsesExplicitSoloAlternativeAndPreservesReplacementMetadata() {
        MissionNode entry = node("entry", true);
        Puzzle collaborative = collaborativePuzzle(entry.getId(), "collab-final", true, false, "solo-final");
        Puzzle soloAlt = questionPuzzle(entry.getId(), "solo-final", false, true);

        when(nodeRepository.findByMissionVersionId(missionVersionId))
                .thenReturn(List.of(entry));
        when(puzzleRepository.findByNodeIdIn(List.of(entry.getId())))
                .thenReturn(List.of(collaborative, soloAlt));

        ResolvedMissionPlan plan = service.resolveForSessionStart(missionVersionId, SessionMode.SOLO);

        assertEquals(SessionMode.SOLO, plan.mode());
        assertEquals(1, plan.puzzles().size());
        var entryPlan = plan.puzzles().getFirst();
        assertEquals(soloAlt.getId(), entryPlan.puzzleId());
        assertEquals(collaborative.getId(), entryPlan.replacesPuzzleId());
        assertEquals("collab-final", entryPlan.replacesPuzzleKey());
        assertTrue(entryPlan.effectiveFinalPuzzle());
        assertTrue(plan.blockedNodeIds().isEmpty());
    }

    @Test
    void soloModeOmitsOptionalCollaborativePuzzleWithoutAlternative() {
        MissionNode entry = node("entry", true);
        Puzzle standard = questionPuzzle(entry.getId(), "final-q", true, false);
        Puzzle optionalCollab = collaborativePuzzle(entry.getId(), "bonus-collab", false, true, null);

        when(nodeRepository.findByMissionVersionId(missionVersionId))
                .thenReturn(List.of(entry));
        when(puzzleRepository.findByNodeIdIn(List.of(entry.getId())))
                .thenReturn(List.of(standard, optionalCollab));

        ResolvedMissionPlan plan = service.resolveForSessionStart(missionVersionId, SessionMode.SOLO);

        assertEquals(1, plan.puzzles().size());
        assertEquals(standard.getId(), plan.puzzles().getFirst().puzzleId());
        assertTrue(plan.blockedNodeIds().isEmpty());
    }

    @Test
    void soloModeRejectsMandatoryCollaborativePuzzleWithoutAlternativeOrBypassPath() {
        MissionNode entry = node("entry", true);
        MissionNode vault = node("vault", false);

        Puzzle mandatoryCollab = collaborativePuzzle(entry.getId(), "gate-collab", false, false, null);
        Puzzle finalPuzzle = questionPuzzle(vault.getId(), "vault-final", true, false);

        NodeUnlockRule rule = unlockRule(vault.getId(), UnlockOperator.AND);
        NodeUnlockCondition condition = unlockCondition(rule.getId(), UnlockConditionType.PUZZLE_SOLVED, "gate-collab");

        when(nodeRepository.findByMissionVersionId(missionVersionId))
                .thenReturn(List.of(entry, vault));
        when(puzzleRepository.findByNodeIdIn(List.of(entry.getId(), vault.getId())))
                .thenReturn(List.of(mandatoryCollab, finalPuzzle));
        when(connectionRepository.findBySourceNodeIdIn(List.of(entry.getId(), vault.getId())))
                .thenReturn(List.of(connection(entry.getId(), vault.getId())));
        when(evidenceRepository.findByNodeIdIn(List.of(entry.getId(), vault.getId())))
                .thenReturn(List.of());
        when(unlockRuleRepository.findByMissionVersionId(missionVersionId))
                .thenReturn(List.of(rule));
        when(unlockConditionRepository.findByNodeUnlockRuleIdIn(List.of(rule.getId())))
                .thenReturn(List.of(condition));

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.resolveForSessionStart(missionVersionId, SessionMode.SOLO)
        );

        assertEquals(SessionException.Reason.SOLO_MODE_NOT_SUPPORTED, exception.getReason());
        assertTrue(exception.getMessage().contains("gate-collab"));
    }

    @Test
    void soloModeAllowsMandatoryCollaborativePuzzleWhenAlternativeProgressionPathExists() {
        MissionNode entry = node("entry", true);
        MissionNode teamWing = node("team-wing", false);
        MissionNode soloWing = node("solo-wing", false);
        MissionNode vault = node("vault", false);

        Puzzle mandatoryCollab = collaborativePuzzle(teamWing.getId(), "team-gate", false, false, null);
        Puzzle soloGate = questionPuzzle(soloWing.getId(), "solo-gate", false, false);
        Puzzle finalPuzzle = questionPuzzle(vault.getId(), "vault-final", true, false);

        NodeUnlockRule vaultRule = unlockRule(vault.getId(), UnlockOperator.OR);
        NodeUnlockCondition teamBranch = unlockCondition(vaultRule.getId(), UnlockConditionType.NODE_COMPLETED, "team-wing");
        NodeUnlockCondition soloBranch = unlockCondition(vaultRule.getId(), UnlockConditionType.NODE_COMPLETED, "solo-wing");

        List<UUID> nodeIds = List.of(entry.getId(), teamWing.getId(), soloWing.getId(), vault.getId());

        when(nodeRepository.findByMissionVersionId(missionVersionId))
                .thenReturn(List.of(entry, teamWing, soloWing, vault));
        when(puzzleRepository.findByNodeIdIn(nodeIds))
                .thenReturn(List.of(mandatoryCollab, soloGate, finalPuzzle));
        when(connectionRepository.findBySourceNodeIdIn(nodeIds))
                .thenReturn(List.of(
                        connection(entry.getId(), teamWing.getId()),
                        connection(entry.getId(), soloWing.getId()),
                        connection(soloWing.getId(), vault.getId())
                ));
        when(evidenceRepository.findByNodeIdIn(nodeIds)).thenReturn(List.of());
        when(unlockRuleRepository.findByMissionVersionId(missionVersionId))
                .thenReturn(List.of(vaultRule));
        when(unlockConditionRepository.findByNodeUnlockRuleIdIn(List.of(vaultRule.getId())))
                .thenReturn(List.of(teamBranch, soloBranch));

        ResolvedMissionPlan plan = service.resolveForSessionStart(missionVersionId, SessionMode.SOLO);

        assertEquals(2, plan.puzzles().size());
        assertFalse(plan.puzzles().stream().anyMatch(p -> p.puzzleId().equals(mandatoryCollab.getId())));
        assertTrue(plan.blockedNodeIds().contains(teamWing.getId()));
    }

    @Test
    void legacyMissionWithoutCollaborativePuzzlesResolvesIdenticallyForSoloAndTeam() {
        MissionNode entry = node("entry", true);
        Puzzle legacyPuzzle = questionPuzzle(entry.getId(), "legacy-q", true, false);

        when(nodeRepository.findByMissionVersionId(missionVersionId))
                .thenReturn(List.of(entry));
        when(puzzleRepository.findByNodeIdIn(List.of(entry.getId())))
                .thenReturn(List.of(legacyPuzzle));

        ResolvedMissionPlan soloPlan = service.resolveForSessionStart(missionVersionId, SessionMode.SOLO);
        ResolvedMissionPlan teamPlan = service.resolveForSessionStart(missionVersionId, SessionMode.TEAM);

        assertEquals(1, soloPlan.puzzles().size());
        assertEquals(1, teamPlan.puzzles().size());
        assertEquals(legacyPuzzle.getId(), soloPlan.puzzles().getFirst().puzzleId());
        assertEquals(legacyPuzzle.getId(), teamPlan.puzzles().getFirst().puzzleId());
    }

    private MissionNode node(String key, boolean start) {
        MissionNode node = new MissionNode();
        node.setId(UUID.randomUUID());
        node.setMissionVersionId(missionVersionId);
        node.setNodeKey(key);
        node.setTitle(key);
        node.setStartingNode(start);
        return node;
    }

    private NodeConnection connection(UUID from, UUID to) {
        NodeConnection connection = new NodeConnection();
        connection.setId(UUID.randomUUID());
        connection.setSourceNodeId(from);
        connection.setTargetNodeId(to);
        return connection;
    }

    private Puzzle questionPuzzle(UUID nodeId, String key, boolean finalPuzzle, boolean alternativeOnly) {
        Puzzle puzzle = new Puzzle(nodeId, key, "Question for " + key, "Answer", finalPuzzle);
        puzzle.setId(UUID.randomUUID());
        puzzle.setType(PuzzleType.QUESTION);
        puzzle.setAlternativeOnly(alternativeOnly);
        return puzzle;
    }

    private Puzzle collaborativePuzzle(
            UUID nodeId,
            String key,
            boolean finalPuzzle,
            boolean optional,
            String soloAlternativeKey
    ) {
        Puzzle puzzle = new Puzzle(nodeId, key, "Collaborative " + key, null, finalPuzzle);
        puzzle.setId(UUID.randomUUID());
        puzzle.setType(PuzzleType.COLLABORATIVE);
        puzzle.setRequiredPlayers(2);
        puzzle.setOptional(optional);
        puzzle.setSoloAlternativeKey(soloAlternativeKey);
        return puzzle;
    }

    private NodeUnlockRule unlockRule(UUID targetNodeId, UnlockOperator operator) {
        NodeUnlockRule rule = new NodeUnlockRule();
        rule.setId(UUID.randomUUID());
        rule.setMissionVersionId(missionVersionId);
        rule.setTargetNodeId(targetNodeId);
        rule.setOperator(operator);
        return rule;
    }

    private NodeUnlockCondition unlockCondition(UUID ruleId, UnlockConditionType type, String reference) {
        NodeUnlockCondition condition = new NodeUnlockCondition();
        condition.setId(UUID.randomUUID());
        condition.setNodeUnlockRuleId(ruleId);
        condition.setConditionType(type);
        condition.setReferenceKey(reference);
        return condition;
    }
}