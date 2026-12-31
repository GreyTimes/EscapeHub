package com.escapehub.escapehub.mission.definition.importer;

import com.escapehub.escapehub.puzzle.entity.PuzzleType;
import com.escapehub.escapehub.puzzle.handler.ExternalDataPuzzleConfiguration;

import java.util.List;

/**
 * JSON document describing the currently supported mission-definition subset.
 */
public record MissionDefinitionDocument(
        Integer schemaVersion,
        MissionData mission,
        List<NodeData> nodes,
        List<ConnectionData> connections,
        List<PuzzleData> puzzles,
        List<EvidenceData> evidence,
        List<InventoryItemData> inventoryItems,
        List<UnlockRuleData> unlockRules,
        List<PuzzleData> alternativePuzzles,
        List<InteractionData> interactions
) {
    public MissionDefinitionDocument {
        interactions = interactions == null ? List.of() : interactions;
    }

    public MissionDefinitionDocument(
            Integer schemaVersion,
            MissionData mission,
            List<NodeData> nodes,
            List<ConnectionData> connections,
            List<PuzzleData> puzzles,
            List<EvidenceData> evidence,
            List<InventoryItemData> inventoryItems,
            List<UnlockRuleData> unlockRules,
            List<PuzzleData> alternativePuzzles
    ) {
        this(
                schemaVersion,
                mission,
                nodes,
                connections,
                puzzles,
                evidence,
                inventoryItems,
                unlockRules,
                alternativePuzzles,
                null
        );
    }

    // Backward-compatible constructor without alternativePuzzles.
    public MissionDefinitionDocument(
            Integer schemaVersion,
            MissionData mission,
            List<NodeData> nodes,
            List<ConnectionData> connections,
            List<PuzzleData> puzzles,
            List<EvidenceData> evidence,
            List<InventoryItemData> inventoryItems,
            List<UnlockRuleData> unlockRules
    ) {
        this(
                schemaVersion,
                mission,
                nodes,
                connections,
                puzzles,
                evidence,
                inventoryItems,
                unlockRules,
                null,
                null
        );
    }

    public record MissionData(
            String key,
            String title,
            String description,
            Integer versionNumber
    ) {
    }

    public record Position(Integer x, Integer y) {
    }

    public record NodeData(
            String key,
            String title,
            String description,
            Position position,
            Boolean startNode,
            String environment
    ) {
        // Backward-compatible constructor without environment (schemaVersion 1).
        public NodeData(
                String key,
                String title,
                String description,
                Position position,
                Boolean startNode
        ) {
            this(
                    key,
                    title,
                    description,
                    position,
                    startNode,
                    null
            );
        }
    }

    public record ConnectionData(String from, String to) {
    }

    public record PuzzleData(
            String key,
            String node,
            String question,
            String correctAnswer,
            Boolean finalPuzzle,
            List<String> requiredEvidence,
            PuzzleType type,
            ExternalDataPuzzleConfiguration externalConfig,
            CollaborativePuzzleConfiguration collaborativeConfig,
            Boolean optional,
            String soloAlternative,
            List<String> requiresPuzzles
    ) {
        public PuzzleData {
            if (type == null) {
                type = PuzzleType.QUESTION;
            }
        }

        // Backward-compatible constructor without the newer optional/solo/dependency fields.
        public PuzzleData(
                String key,
                String node,
                String question,
                String correctAnswer,
                Boolean finalPuzzle
        ) {
            this(
                    key,
                    node,
                    question,
                    correctAnswer,
                    finalPuzzle,
                    null,
                    PuzzleType.QUESTION,
                    null,
                    null,
                    false,
                    null,
                    null
            );
        }

        // Backward-compatible constructor with required evidence.
        public PuzzleData(
                String key,
                String node,
                String question,
                String correctAnswer,
                Boolean finalPuzzle,
                List<String> requiredEvidence
        ) {
            this(
                    key,
                    node,
                    question,
                    correctAnswer,
                    finalPuzzle,
                    requiredEvidence,
                    PuzzleType.QUESTION,
                    null,
                    null,
                    false,
                    null,
                    null
            );
        }

        // Backward-compatible constructor for existing external puzzles.
        public PuzzleData(
                String key,
                String node,
                String question,
                String correctAnswer,
                Boolean finalPuzzle,
                List<String> requiredEvidence,
                PuzzleType type,
                ExternalDataPuzzleConfiguration externalConfig
        ) {
            this(
                    key,
                    node,
                    question,
                    correctAnswer,
                    finalPuzzle,
                    requiredEvidence,
                    type,
                    externalConfig,
                    null,
                    false,
                    null,
                    null
            );
        }

        // Backward-compatible constructor for existing collaborative puzzles.
        public PuzzleData(
                String key,
                String node,
                String question,
                String correctAnswer,
                Boolean finalPuzzle,
                List<String> requiredEvidence,
                PuzzleType type,
                ExternalDataPuzzleConfiguration externalConfig,
                CollaborativePuzzleConfiguration collaborativeConfig
        ) {
            this(
                    key,
                    node,
                    question,
                    correctAnswer,
                    finalPuzzle,
                    requiredEvidence,
                    type,
                    externalConfig,
                    collaborativeConfig,
                    false,
                    null,
                    null
            );
        }

        // Backward-compatible constructor with optional and soloAlternative,
        // introduced before requiresPuzzles was added.
        public PuzzleData(
                String key,
                String node,
                String question,
                String correctAnswer,
                Boolean finalPuzzle,
                List<String> requiredEvidence,
                PuzzleType type,
                ExternalDataPuzzleConfiguration externalConfig,
                CollaborativePuzzleConfiguration collaborativeConfig,
                Boolean optional,
                String soloAlternative
        ) {
            this(
                    key,
                    node,
                    question,
                    correctAnswer,
                    finalPuzzle,
                    requiredEvidence,
                    type,
                    externalConfig,
                    collaborativeConfig,
                    optional,
                    soloAlternative,
                    null
            );
        }
    }

    public record CollaborativePuzzleConfiguration(
            Integer requiredPlayers,
            List<ContributionData> contributions
    ) {
    }

    public record ContributionData(
            String key,
            String question,
            String correctAnswer
    ) {
    }

    public record EvidenceData(
            String key,
            String node,
            String title,
            String description
    ) {
    }

    public record InventoryItemData(
            String key,
            String node,
            String title,
            String description
    ) {
    }

    public record UnlockRuleData(
            String targetNode,
            String operator,
            List<UnlockConditionData> conditions
    ) {
    }

    public record UnlockConditionData(
            String type,
            String reference
    ) {
    }

    public enum InteractionTargetType {
        PUZZLE,
        EVIDENCE,
        ITEM
    }

    public record InteractionData(
            String key,
            String node,
            String anchor,
            InteractionTargetType targetType,
            String targetKey,
            String description
    ) {
        public InteractionData(
                String key,
                String node,
                String anchor,
                InteractionTargetType targetType,
                String targetKey
        ) {
            this(key, node, anchor, targetType, targetKey, null);
        }
    }
}
