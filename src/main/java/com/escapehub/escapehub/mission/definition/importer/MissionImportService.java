package com.escapehub.escapehub.mission.definition.importer;

import com.escapehub.escapehub.evidence.entity.Evidence;
import com.escapehub.escapehub.evidence.repository.EvidenceRepository;
import com.escapehub.escapehub.integration.snapshot.MissionVersionSnapshotPreparationRequestedEvent;
import com.escapehub.escapehub.inventory.entity.InventoryItem;
import com.escapehub.escapehub.inventory.repository.InventoryItemRepository;
import com.escapehub.escapehub.mission.definition.entity.Mission;
import com.escapehub.escapehub.mission.definition.entity.MissionVersion;
import com.escapehub.escapehub.mission.definition.entity.NodeUnlockCondition;
import com.escapehub.escapehub.mission.definition.entity.NodeUnlockRule;
import com.escapehub.escapehub.mission.definition.entity.UnlockConditionType;
import com.escapehub.escapehub.mission.definition.entity.UnlockOperator;
import com.escapehub.escapehub.mission.definition.repository.MissionRepository;
import com.escapehub.escapehub.mission.definition.repository.MissionVersionRepository;
import com.escapehub.escapehub.mission.definition.repository.NodeUnlockConditionRepository;
import com.escapehub.escapehub.mission.definition.repository.NodeUnlockRuleRepository;
import com.escapehub.escapehub.mission.map.entity.MissionNode;
import com.escapehub.escapehub.mission.map.entity.NodeConnection;
import com.escapehub.escapehub.mission.map.repository.MissionNodeRepository;
import com.escapehub.escapehub.mission.map.repository.NodeConnectionRepository;
import com.escapehub.escapehub.puzzle.collaborative.entity.PuzzleContribution;
import com.escapehub.escapehub.puzzle.collaborative.repository.PuzzleContributionRepository;
import com.escapehub.escapehub.puzzle.entity.Puzzle;
import com.escapehub.escapehub.puzzle.entity.PuzzleType;
import com.escapehub.escapehub.puzzle.handler.ExternalDataPuzzleConfiguration;
import com.escapehub.escapehub.puzzle.repository.PuzzleRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

@Service
public class MissionImportService {

    private final MissionRepository missionRepository;
    private final MissionVersionRepository missionVersionRepository;
    private final MissionNodeRepository nodeRepository;
    private final NodeConnectionRepository connectionRepository;
    private final PuzzleRepository puzzleRepository;
    private final EvidenceRepository evidenceRepository;
    private final InventoryItemRepository inventoryItemRepository;
    private final NodeUnlockRuleRepository nodeUnlockRuleRepository;
    private final NodeUnlockConditionRepository nodeUnlockConditionRepository;
    private final MissionDefinitionValidator validator;
    private final ApplicationEventPublisher eventPublisher;
    private final PuzzleContributionRepository contributionRepository;

    public MissionImportService(
            MissionRepository missionRepository,
            MissionVersionRepository missionVersionRepository,
            MissionNodeRepository nodeRepository,
            NodeConnectionRepository connectionRepository,
            PuzzleRepository puzzleRepository,
            EvidenceRepository evidenceRepository,
            InventoryItemRepository inventoryItemRepository,
            NodeUnlockRuleRepository nodeUnlockRuleRepository,
            NodeUnlockConditionRepository nodeUnlockConditionRepository,
            MissionDefinitionValidator validator,
            ApplicationEventPublisher eventPublisher,
            PuzzleContributionRepository contributionRepository
    ) {
        this.missionRepository = missionRepository;
        this.missionVersionRepository = missionVersionRepository;
        this.nodeRepository = nodeRepository;
        this.connectionRepository = connectionRepository;
        this.puzzleRepository = puzzleRepository;
        this.evidenceRepository = evidenceRepository;
        this.inventoryItemRepository = inventoryItemRepository;
        this.nodeUnlockRuleRepository = nodeUnlockRuleRepository;
        this.nodeUnlockConditionRepository = nodeUnlockConditionRepository;
        this.validator = validator;
        this.eventPublisher = eventPublisher;
        this.contributionRepository = contributionRepository;
    }

    @Transactional
    public MissionVersion importMission(
            MissionDefinitionDocument definition,
            String sourceJson
    ) {
        validator.validate(definition);

        if (sourceJson == null || sourceJson.isBlank()) {
            throw new IllegalArgumentException(
                    "Original mission JSON is required."
            );
        }

        Mission mission = missionRepository.findByMissionKey(
                definition.mission().key()
        ).orElseGet(() -> {
            Mission created = new Mission();
            created.setMissionKey(definition.mission().key());
            created.setTitle(definition.mission().title());
            created.setDescription(definition.mission().description());

            return missionRepository.saveAndFlush(created);
        });

        // Mission versions are immutable. Re-importing identical JSON is a no-op
        // for mission content, but it retries external snapshot preparation.
        // Changing existing version content requires a new version number.
        var existingVersion =
                missionVersionRepository.findByMissionIdAndVersionNumber(
                        mission.getId(),
                        definition.mission().versionNumber()
                );

        if (existingVersion.isPresent()) {
            MissionVersion existing = existingVersion.get();

            if (!existing.getContentJson().equals(sourceJson)) {
                throw new IllegalStateException(
                        "Mission version "
                                + definition.mission().versionNumber()
                                + " already exists with different content. "
                                + "Create a new version instead."
                );
            }

            requestSnapshotPreparation(existing);

            return existing;
        }

        MissionVersion version = new MissionVersion();
        version.setMission(mission);
        version.setVersionNumber(definition.mission().versionNumber());
        version.setSchemaVersion(definition.schemaVersion());
        version.setContentJson(sourceJson);

        version = missionVersionRepository.saveAndFlush(version);

        Map<String, MissionNode> nodesByKey = new HashMap<>();

        for (MissionDefinitionDocument.NodeData nodeData
                : definition.nodes()) {

            MissionNode node = new MissionNode();

            node.setMissionVersionId(version.getId());
            node.setNodeKey(nodeData.key());
            node.setTitle(nodeData.title());
            node.setDescription(nodeData.description());
            if (nodeData.environment() != null && !nodeData.environment().isBlank()) {
                node.setEnvironment(nodeData.environment().trim());
            }
            node.setMapX(nodeData.position().x());
            node.setMapY(nodeData.position().y());
            node.setStartingNode(
                    Boolean.TRUE.equals(nodeData.startNode())
            );

            node = nodeRepository.save(node);
            nodesByKey.put(nodeData.key(), node);
        }

        for (MissionDefinitionDocument.ConnectionData connectionData
                : safe(definition.connections())) {

            NodeConnection connection = new NodeConnection();

            connection.setSourceNodeId(
                    nodesByKey.get(connectionData.from()).getId()
            );

            connection.setTargetNodeId(
                    nodesByKey.get(connectionData.to()).getId()
            );

            connectionRepository.save(connection);
        }

        // Import primary QUESTION, EXTERNAL_DATA and COLLABORATIVE puzzles.
        for (MissionDefinitionDocument.PuzzleData puzzleData
                : safe(definition.puzzles())) {
            importPuzzle(puzzleData, nodesByKey, false);
        }

        // Import alternative puzzle definitions reserved for Solo Mode resolution.
        for (MissionDefinitionDocument.PuzzleData alternativeData
                : safe(definition.alternativePuzzles())) {
            importPuzzle(alternativeData, nodesByKey, true);
        }

        for (MissionDefinitionDocument.EvidenceData evidenceData
                : safe(definition.evidence())) {

            Evidence evidence = new Evidence(
                    nodesByKey.get(evidenceData.node()).getId(),
                    evidenceData.key(),
                    evidenceData.title(),
                    evidenceData.description()
            );

            evidenceRepository.save(evidence);
        }

        for (MissionDefinitionDocument.InventoryItemData itemData
                : safe(definition.inventoryItems())) {

            InventoryItem item = new InventoryItem();

            item.setNodeId(
                    nodesByKey.get(itemData.node()).getId()
            );
            item.setItemKey(itemData.key());
            item.setTitle(itemData.title());
            item.setDescription(itemData.description());

            inventoryItemRepository.save(item);
        }

        // Persist unlock rules and their conditions for this MissionVersion.
        for (MissionDefinitionDocument.UnlockRuleData ruleData
                : safe(definition.unlockRules())) {

            NodeUnlockRule rule = new NodeUnlockRule();

            rule.setMissionVersionId(version.getId());
            rule.setTargetNodeId(
                    nodesByKey.get(ruleData.targetNode()).getId()
            );
            rule.setOperator(
                    UnlockOperator.valueOf(ruleData.operator())
            );

            rule = nodeUnlockRuleRepository.saveAndFlush(rule);

            List<NodeUnlockCondition> conditions = new ArrayList<>();

            for (MissionDefinitionDocument.UnlockConditionData conditionData
                    : safe(ruleData.conditions())) {

                NodeUnlockCondition condition = new NodeUnlockCondition();

                condition.setNodeUnlockRuleId(rule.getId());
                condition.setConditionType(
                        UnlockConditionType.valueOf(conditionData.type())
                );
                condition.setReferenceKey(conditionData.reference());

                conditions.add(condition);
            }

            nodeUnlockConditionRepository.saveAll(conditions);
        }

        requestSnapshotPreparation(version);

        return version;
    }

    private void importPuzzle(
            MissionDefinitionDocument.PuzzleData puzzleData,
            Map<String, MissionNode> nodesByKey,
            boolean alternativeOnly
    ) {
        MissionNode node = nodesByKey.get(puzzleData.node());

        Puzzle puzzle = new Puzzle(
                node.getId(),
                puzzleData.key(),
                puzzleData.question(),
                resolveStoredCorrectAnswer(puzzleData),
                Boolean.TRUE.equals(puzzleData.finalPuzzle()),
                new LinkedHashSet<>(
                        safe(puzzleData.requiredEvidence())
                )
        );

        puzzle.setType(puzzleData.type());
        puzzle.setAlternativeOnly(alternativeOnly);

        // Store Puzzle dependencies (all required puzzles must be solved).
        puzzle.setRequiredPuzzleKeys(
                new LinkedHashSet<>(safe(puzzleData.requiresPuzzles()))
        );

        if (!alternativeOnly) {
            puzzle.setOptional(Boolean.TRUE.equals(puzzleData.optional()));

            if (puzzleData.soloAlternative() != null
                    && !puzzleData.soloAlternative().isBlank()) {
                puzzle.setSoloAlternativeKey(
                        puzzleData.soloAlternative().trim()
                );
            }
        }

        if (puzzleData.type() == PuzzleType.EXTERNAL_DATA) {
            persistExternalConfiguration(
                    puzzle,
                    puzzleData.externalConfig()
            );
        }

        if (puzzleData.type() == PuzzleType.COLLABORATIVE) {
            puzzle.setRequiredPlayers(
                    puzzleData.collaborativeConfig().requiredPlayers()
            );
        }

        Puzzle savedPuzzle = puzzleRepository.save(puzzle);

        if (puzzleData.type() == PuzzleType.COLLABORATIVE) {
            List<PuzzleContribution> contributions = new ArrayList<>();

            List<MissionDefinitionDocument.ContributionData> configuredContributions =
                    safe(puzzleData.collaborativeConfig().contributions());

            for (int i = 0; i < configuredContributions.size(); i++) {
                MissionDefinitionDocument.ContributionData contribution =
                        configuredContributions.get(i);

                contributions.add(
                        new PuzzleContribution(
                                savedPuzzle.getId(),
                                contribution.key(),
                                contribution.question(),
                                contribution.correctAnswer(),
                                i
                        )
                );
            }

            contributionRepository.saveAll(contributions);
        }
    }

    /**
     * Requests external snapshot preparation after the import transaction commits.
     */
    private void requestSnapshotPreparation(MissionVersion version) {
        eventPublisher.publishEvent(
                new MissionVersionSnapshotPreparationRequestedEvent(
                        version.getId()
                )
        );
    }

    /**
     * The Puzzle entity currently requires a non-null correctAnswer column.
     *
     * QUESTION puzzles use their normal correctAnswer.
     * EXTERNAL_DATA puzzles use expectedAnswer, or the first accepted answer,
     * as a compatibility value. External evaluation uses the full configuration.
     */
    private String resolveStoredCorrectAnswer(
            MissionDefinitionDocument.PuzzleData puzzleData
    ) {
        if (puzzleData.type() == PuzzleType.QUESTION) {
            return puzzleData.correctAnswer();
        }

        if (puzzleData.type() == PuzzleType.COLLABORATIVE) {
            return null;
        }

        ExternalDataPuzzleConfiguration config =
                puzzleData.externalConfig();

        if (config.expectedAnswer() != null
                && !config.expectedAnswer().isBlank()) {
            return config.expectedAnswer();
        }

        return safe(config.acceptedAnswers()).stream()
                .filter(answer -> answer != null && !answer.isBlank())
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "External puzzle must have an expected or accepted answer: "
                                + puzzleData.key()
                ));
    }

    private void persistExternalConfiguration(
            Puzzle puzzle,
            ExternalDataPuzzleConfiguration config
    ) {
        puzzle.setExternalSource(config.source().name());
        puzzle.setExternalQuery(config.query());
        puzzle.setExternalExpectedAnswer(config.expectedAnswer());
        puzzle.setExternalAcceptedAnswers(
                new LinkedHashSet<>(safe(config.acceptedAnswers()))
        );
        puzzle.setExternalCaseInsensitive(config.caseInsensitive());
    }

    private <T> List<T> safe(List<T> values) {
        return values == null ? List.of() : values;
    }
}