package com.escapehub.escapehub.mission.definition.importer;

import com.escapehub.escapehub.mission.definition.entity.UnlockConditionType;
import com.escapehub.escapehub.mission.definition.entity.UnlockOperator;
import com.escapehub.escapehub.mission.definition.environment.RoomEnvironmentCatalog;
import com.escapehub.escapehub.puzzle.entity.PuzzleType;
import com.escapehub.escapehub.puzzle.handler.ExternalDataPuzzleConfiguration;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.escapehub.escapehub.mission.definition.importer.MissionDefinitionDocument.*;

@Component
public class MissionDefinitionValidator {

    public void validate(MissionDefinitionDocument document) {
        List<String> errors = new ArrayList<>();

        if (document == null) {
            throw new IllegalArgumentException(
                    "Mission JSON must contain a JSON object."
            );
        }

        if (document.schemaVersion() == null
                || (document.schemaVersion() != 1 && document.schemaVersion() != 2)) {
            errors.add("schemaVersion must be 1 or 2.");
        }

        MissionData mission = document.mission();

        if (mission == null) {
            errors.add("mission is required.");
        } else {
            requireText(mission.key(), "mission.key", errors);
            requireText(mission.title(), "mission.title", errors);

            if (mission.versionNumber() == null || mission.versionNumber() < 1) {
                errors.add("mission.versionNumber must be greater than zero.");
            }
        }

        List<NodeData> nodes = safe(document.nodes());

        if (nodes.isEmpty()) {
            errors.add("At least one node is required.");
        }

        Set<String> nodeKeys = new HashSet<>();
        Map<String, String> nodeEnvironmentByKey = new HashMap<>();
        int startNodeCount = 0;

        for (int i = 0; i < nodes.size(); i++) {
            NodeData node = nodes.get(i);
            String path = "nodes[" + i + "]";

            if (node == null) {
                errors.add(path + " must not be null.");
                continue;
            }

            requireText(node.key(), path + ".key", errors);
            requireText(node.title(), path + ".title", errors);

            if (node.key() != null && !node.key().isBlank()) {
                if (!nodeKeys.add(node.key())) {
                    errors.add("Duplicate node key: " + node.key() + ".");
                } else if (node.environment() != null && !node.environment().isBlank()) {
                    nodeEnvironmentByKey.put(node.key(), node.environment());
                }
            }

            if (Boolean.TRUE.equals(node.startNode())) {
                startNodeCount++;
            }

            if (node.position() == null
                    || node.position().x() == null
                    || node.position().y() == null) {

                errors.add(
                        path + ".position must contain numeric x and y coordinates."
                );

            } else if (node.position().x() < 0 || node.position().x() > 100
                    || node.position().y() < 0 || node.position().y() > 100) {

                errors.add(
                        path + ".position coordinates must be between 0 and 100."
                );
            }
        }

        if (startNodeCount != 1) {
            errors.add("Exactly one node must have startNode=true.");
        }

        Set<String> connectionKeys = new HashSet<>();
        List<ConnectionData> connections = safe(document.connections());

        for (int i = 0; i < connections.size(); i++) {
            ConnectionData connection = connections.get(i);

            if (connection == null) {
                errors.add("connections[" + i + "] must not be null.");
                continue;
            }

            requireNodeReference(
                    connection.from(),
                    "connections[" + i + "].from",
                    nodeKeys,
                    errors
            );

            requireNodeReference(
                    connection.to(),
                    "connections[" + i + "].to",
                    nodeKeys,
                    errors
            );

            if (connection.from() != null
                    && connection.from().equals(connection.to())) {
                errors.add(
                        "A node cannot connect to itself: "
                                + connection.from() + "."
                );
            }

            String connectionKey = connection.from() + "->" + connection.to();

            if (!connectionKeys.add(connectionKey)) {
                errors.add("Duplicate connection: " + connectionKey + ".");
            }
        }

        Set<String> allPuzzleKeys = new HashSet<>();

        Set<String> puzzleKeys = validatePuzzles(
                safe(document.puzzles()),
                "puzzles",
                false,
                nodeKeys,
                allPuzzleKeys,
                errors
        );

        Set<String> alternativePuzzleKeys = validatePuzzles(
                safe(document.alternativePuzzles()),
                "alternativePuzzles",
                true,
                nodeKeys,
                allPuzzleKeys,
                errors
        );

        validateSoloAlternativeReferences(
                safe(document.puzzles()),
                alternativePuzzleKeys,
                errors
        );

        validatePuzzleDependencies(
                safe(document.puzzles()),
                safe(document.alternativePuzzles()),
                puzzleKeys,
                errors
        );

        Set<String> evidenceKeys = validateEvidenceKeys(
                safe(document.evidence()),
                nodeKeys,
                errors
        );

        validateItemKeys(
                safe(document.inventoryItems()),
                nodeKeys,
                errors
        );

        validatePuzzleRequiredEvidence(
                safe(document.puzzles()),
                "puzzles",
                evidenceKeys,
                errors
        );

        validatePuzzleRequiredEvidence(
                safe(document.alternativePuzzles()),
                "alternativePuzzles",
                evidenceKeys,
                errors
        );

        validateUnlockRules(
                safe(document.unlockRules()),
                nodeKeys,
                puzzleKeys,
                evidenceKeys,
                errors
        );

        validateInteractions(
                safe(document.interactions()),
                nodeKeys,
                nodeEnvironmentByKey,
                safe(document.puzzles()),
                alternativePuzzleKeys,
                safe(document.evidence()),
                safe(document.inventoryItems()),
                errors
        );

        if (!errors.isEmpty()) {
            throw new IllegalArgumentException(
                    "Invalid mission definition:\n - "
                            + String.join("\n - ", errors)
            );
        }
    }

    private void validateInteractions(
            List<InteractionData> interactions,
            Set<String> nodeKeys,
            Map<String, String> nodeEnvironmentByKey,
            List<PuzzleData> puzzles,
            Set<String> alternativePuzzleKeys,
            List<EvidenceData> evidence,
            List<InventoryItemData> inventoryItems,
            List<String> errors
    ) {
        if (interactions.isEmpty()) {
            return;
        }

        Map<String, String> puzzleNodeByKey = new HashMap<>();
        for (PuzzleData puzzle : puzzles) {
            if (puzzle != null && puzzle.key() != null && !puzzle.key().isBlank()) {
                puzzleNodeByKey.putIfAbsent(puzzle.key(), puzzle.node());
            }
        }

        Map<String, String> evidenceNodeByKey = new HashMap<>();
        for (EvidenceData item : evidence) {
            if (item != null && item.key() != null && !item.key().isBlank()) {
                evidenceNodeByKey.putIfAbsent(item.key(), item.node());
            }
        }

        Map<String, String> itemNodeByKey = new HashMap<>();
        for (InventoryItemData item : inventoryItems) {
            if (item != null && item.key() != null && !item.key().isBlank()) {
                itemNodeByKey.putIfAbsent(item.key(), item.node());
            }
        }

        Set<String> interactionKeys = new HashSet<>();
        Set<String> assignedAnchors = new HashSet<>();

        for (int i = 0; i < interactions.size(); i++) {
            InteractionData interaction = interactions.get(i);
            String path = "interactions[" + i + "]";

            if (interaction == null) {
                errors.add(path + " must not be null.");
                continue;
            }

            requireText(interaction.key(), path + ".key", errors);
            addUniqueKey(interaction.key(), "interaction", interactionKeys, errors);

            requireNodeReference(
                    interaction.node(),
                    path + ".node",
                    nodeKeys,
                    errors
            );

            boolean nodeExists = interaction.node() != null
                    && nodeKeys.contains(interaction.node());

            requireText(interaction.anchor(), path + ".anchor", errors);

            if (nodeExists
                    && interaction.anchor() != null
                    && !interaction.anchor().isBlank()) {

                String environmentId = nodeEnvironmentByKey.get(interaction.node());

                if (environmentId == null) {
                    errors.add(
                            path + ".anchor cannot be validated because node '"
                                    + interaction.node()
                                    + "' does not declare an environment."
                    );
                } else if (!RoomEnvironmentCatalog.isValidInteractionAnchor(
                        environmentId,
                        interaction.anchor()
                )) {
                    errors.add(
                            path + ".anchor references an unknown anchor '"
                                    + interaction.anchor()
                                    + "' for environment '"
                                    + environmentId + "'."
                    );
                }

                String anchorAssignmentKey =
                        interaction.node() + "::" + interaction.anchor();

                if (!assignedAnchors.add(anchorAssignmentKey)) {
                    errors.add(
                            "Duplicate interaction assignment for anchor '"
                                    + interaction.anchor()
                                    + "' in node '"
                                    + interaction.node() + "'."
                    );
                }
            }

            InteractionTargetType targetType = interaction.targetType();
            if (targetType == null) {
                errors.add(
                        path + ".targetType is required (must be one of PUZZLE, EVIDENCE, ITEM)."
                );
            }

            requireText(interaction.targetKey(), path + ".targetKey", errors);

            if (targetType == null
                    || interaction.targetKey() == null
                    || interaction.targetKey().isBlank()) {
                continue;
            }

            validateInteractionTarget(
                    interaction,
                    path + ".targetKey",
                    nodeExists,
                    puzzleNodeByKey,
                    alternativePuzzleKeys,
                    evidenceNodeByKey,
                    itemNodeByKey,
                    errors
            );
        }
    }

    private void validateInteractionTarget(
            InteractionData interaction,
            String targetKeyPath,
            boolean nodeExists,
            Map<String, String> puzzleNodeByKey,
            Set<String> alternativePuzzleKeys,
            Map<String, String> evidenceNodeByKey,
            Map<String, String> itemNodeByKey,
            List<String> errors
    ) {
        String targetKey = interaction.targetKey();
        String targetNode;
        String targetLabel;

        switch (interaction.targetType()) {
            case PUZZLE -> {
                targetLabel = "puzzle";
                if (!puzzleNodeByKey.containsKey(targetKey)) {
                    if (alternativePuzzleKeys.contains(targetKey)) {
                        errors.add(
                                targetKeyPath
                                        + " must reference an original puzzle key, "
                                        + "not an alternative puzzle: "
                                        + targetKey + "."
                        );
                    } else {
                        errors.add(
                                targetKeyPath + " references an unknown puzzle: "
                                        + targetKey + "."
                        );
                    }
                    return;
                }
                targetNode = puzzleNodeByKey.get(targetKey);
            }

            case EVIDENCE -> {
                targetLabel = "evidence";
                if (!evidenceNodeByKey.containsKey(targetKey)) {
                    errors.add(
                            targetKeyPath + " references an unknown evidence: "
                                    + targetKey + "."
                    );
                    return;
                }
                targetNode = evidenceNodeByKey.get(targetKey);
            }

            case ITEM -> {
                targetLabel = "inventory item";
                if (!itemNodeByKey.containsKey(targetKey)) {
                    errors.add(
                            targetKeyPath + " references an unknown inventory item: "
                                    + targetKey + "."
                    );
                    return;
                }
                targetNode = itemNodeByKey.get(targetKey);
            }

            default -> {
                errors.add(
                        "Unsupported interaction targetType: "
                                + interaction.targetType() + "."
                );
                return;
            }
        }

        if (nodeExists
                && targetNode != null
                && !targetNode.equals(interaction.node())) {
            errors.add(
                    targetKeyPath + " references " + targetLabel + " '"
                            + targetKey + "' which belongs to node '"
                            + targetNode + "', not '"
                            + interaction.node() + "'."
            );
        }
    }

    private Set<String> validatePuzzles(
            List<PuzzleData> puzzles,
            String fieldName,
            boolean alternativeOnly,
            Set<String> nodeKeys,
            Set<String> allPuzzleKeys,
            List<String> errors
    ) {
        Set<String> sectionKeys = new HashSet<>();

        for (int i = 0; i < puzzles.size(); i++) {
            PuzzleData puzzle = puzzles.get(i);
            String path = fieldName + "[" + i + "]";

            if (puzzle == null) {
                errors.add(path + " must not be null.");
                continue;
            }

            requireText(puzzle.key(), path + ".key", errors);
            requireNodeReference(
                    puzzle.node(),
                    path + ".node",
                    nodeKeys,
                    errors
            );

            // Every puzzle needs display text, regardless of its type.
            requireText(puzzle.question(), path + ".question", errors);

            PuzzleType type = puzzle.type();

            if (type == null) {
                errors.add(path + ".type is required.");
                continue;
            }

            if (alternativeOnly && type == PuzzleType.COLLABORATIVE) {
                errors.add(
                        path + ".type must not be COLLABORATIVE for an alternative puzzle."
                );
            }

            if (alternativeOnly && puzzle.soloAlternative() != null) {
                errors.add(
                        path + ".soloAlternative must not be provided on an alternative puzzle."
                );
            }

            if (!alternativeOnly && puzzle.soloAlternative() != null) {
                if (puzzle.soloAlternative().isBlank()) {
                    errors.add(
                            path + ".soloAlternative must not be blank when provided."
                    );
                } else if (puzzle.soloAlternative().trim().length() > 100) {
                    errors.add(
                            path + ".soloAlternative must be at most 100 characters."
                    );
                }

                if (type != PuzzleType.COLLABORATIVE) {
                    errors.add(
                            path + ".soloAlternative is only supported for COLLABORATIVE puzzles."
                    );
                }
            }

            switch (type) {
                case QUESTION -> {
                    requireText(
                            puzzle.correctAnswer(),
                            path + ".correctAnswer",
                            errors
                    );

                    if (puzzle.externalConfig() != null) {
                        errors.add(
                                path + ".externalConfig must not be provided "
                                        + "for a QUESTION puzzle."
                        );
                    }

                    if (puzzle.collaborativeConfig() != null) {
                        errors.add(
                                path + ".collaborativeConfig must not be provided "
                                        + "for a QUESTION puzzle."
                        );
                    }
                }

                case EXTERNAL_DATA -> {
                    validateExternalConfiguration(
                            puzzle.externalConfig(),
                            path + ".externalConfig",
                            errors
                    );

                    if (puzzle.collaborativeConfig() != null) {
                        errors.add(
                                path + ".collaborativeConfig must not be provided "
                                        + "for an EXTERNAL_DATA puzzle."
                        );
                    }
                }

                case COLLABORATIVE -> {
                    if (puzzle.correctAnswer() != null) {
                        errors.add(
                                path + ".correctAnswer must not be provided "
                                        + "for a COLLABORATIVE puzzle."
                        );
                    }

                    if (puzzle.externalConfig() != null) {
                        errors.add(
                                path + ".externalConfig must not be provided "
                                        + "for a COLLABORATIVE puzzle."
                        );
                    }

                    if (!alternativeOnly) {
                        validateCollaborativeConfiguration(
                                puzzle.collaborativeConfig(),
                                path + ".collaborativeConfig",
                                errors
                        );
                    }

                }
            }

            if (puzzle.key() != null && !puzzle.key().isBlank()) {
                if (!allPuzzleKeys.add(puzzle.key())) {
                    errors.add("Duplicate puzzle key: " + puzzle.key() + ".");
                } else {
                    sectionKeys.add(puzzle.key());
                }
            }
        }

        return sectionKeys;
    }

    private void validateSoloAlternativeReferences(
            List<PuzzleData> puzzles,
            Set<String> alternativePuzzleKeys,
            List<String> errors
    ) {
        Set<String> usedAlternatives = new HashSet<>();

        for (int i = 0; i < puzzles.size(); i++) {
            PuzzleData puzzle = puzzles.get(i);

            if (puzzle == null
                    || puzzle.type() != PuzzleType.COLLABORATIVE
                    || puzzle.soloAlternative() == null
                    || puzzle.soloAlternative().isBlank()) {
                continue;
            }

            String reference = puzzle.soloAlternative().trim();
            String path = "puzzles[" + i + "].soloAlternative";

            if (!alternativePuzzleKeys.contains(reference)) {
                errors.add(
                        path + " references an unknown alternative puzzle: "
                                + reference + "."
                );
            } else if (!usedAlternatives.add(reference)) {
                errors.add(
                        path + " duplicates soloAlternative reference: "
                                + reference + "."
                );
            }
        }
    }

    private void validateExternalConfiguration(
            ExternalDataPuzzleConfiguration config,
            String path,
            List<String> errors
    ) {
        if (config == null) {
            errors.add(path + " is required for an EXTERNAL_DATA puzzle.");
            return;
        }

        if (config.source() == null) {
            errors.add(
                    path + ".source must be WIKIDATA or OPEN_LIBRARY."
            );
        }

        requireText(config.query(), path + ".query", errors);

        boolean hasExpectedAnswer = config.expectedAnswer() != null
                && !config.expectedAnswer().isBlank();

        List<String> acceptedAnswers = safe(config.acceptedAnswers());
        int validAcceptedAnswers = 0;

        for (int i = 0; i < acceptedAnswers.size(); i++) {
            String answer = acceptedAnswers.get(i);

            if (answer == null || answer.isBlank()) {
                errors.add(
                        path + ".acceptedAnswers[" + i + "] must not be blank."
                );
            } else {
                validAcceptedAnswers++;
            }
        }

        if (config.expectedAnswer() != null
                && config.expectedAnswer().isBlank()) {
            errors.add(path + ".expectedAnswer must not be blank when provided.");
        }

        if (!hasExpectedAnswer && validAcceptedAnswers == 0) {
            errors.add(
                    path + " must provide expectedAnswer "
                            + "or at least one non-blank acceptedAnswers entry."
            );
        }
    }

    private void validatePuzzleRequiredEvidence(
            List<PuzzleData> puzzles,
            String fieldName,
            Set<String> evidenceKeys,
            List<String> errors
    ) {
        for (int i = 0; i < puzzles.size(); i++) {
            PuzzleData puzzle = puzzles.get(i);

            if (puzzle == null) {
                continue;
            }

            List<String> required = safe(puzzle.requiredEvidence());

            for (int j = 0; j < required.size(); j++) {
                String path = fieldName + "[" + i + "].requiredEvidence[" + j + "]";
                String reference = required.get(j);

                requireText(reference, path, errors);

                if (reference != null && !reference.isBlank()) {
                    requireTypedReference(
                            reference,
                            "evidence",
                            evidenceKeys,
                            path,
                            errors
                    );
                }
            }
        }
    }

    private void validateCollaborativeConfiguration(
            CollaborativePuzzleConfiguration config,
            String path,
            List<String> errors
    ) {
        if (config == null) {
            errors.add(
                    path + " is required for a COLLABORATIVE puzzle."
            );
            return;
        }

        Integer requiredPlayers = config.requiredPlayers();

        if (requiredPlayers == null || requiredPlayers < 2) {
            errors.add(
                    path + ".requiredPlayers must be at least 2."
            );
        }

        List<ContributionData> contributions =
                safe(config.contributions());

        if (contributions.isEmpty()) {
            errors.add(
                    path + ".contributions must contain at least one contribution."
            );
            return;
        }

        if (requiredPlayers != null
                && contributions.size() != requiredPlayers) {
            errors.add(
                    path + ".contributions count must equal requiredPlayers."
            );
        }

        Set<String> contributionKeys = new HashSet<>();

        for (int i = 0; i < contributions.size(); i++) {
            ContributionData contribution = contributions.get(i);

            String contributionPath =
                    path + ".contributions[" + i + "]";

            if (contribution == null) {
                errors.add(contributionPath + " must not be null.");
                continue;
            }

            requireText(
                    contribution.key(),
                    contributionPath + ".key",
                    errors
            );

            requireText(
                    contribution.question(),
                    contributionPath + ".question",
                    errors
            );

            requireText(
                    contribution.correctAnswer(),
                    contributionPath + ".correctAnswer",
                    errors
            );

            if (contribution.key() != null
                    && contribution.key().length() > 100) {
                errors.add(
                        contributionPath + ".key must be at most 100 characters."
                );
            }

            if (contribution.key() != null
                    && !contribution.key().isBlank()
                    && !contributionKeys.add(contribution.key())) {
                errors.add(
                        "Duplicate contribution key: "
                                + contribution.key() + "."
                );
            }
        }
    }

    private Set<String> validateEvidenceKeys(
            List<EvidenceData> evidence,
            Set<String> nodeKeys,
            List<String> errors
    ) {
        Set<String> keys = new HashSet<>();

        for (int i = 0; i < evidence.size(); i++) {
            EvidenceData item = evidence.get(i);
            String path = "evidence[" + i + "]";

            if (item == null) {
                errors.add(path + " must not be null.");
                continue;
            }

            requireText(item.key(), path + ".key", errors);
            requireNodeReference(item.node(), path + ".node", nodeKeys, errors);
            requireText(item.title(), path + ".title", errors);

            addUniqueKey(item.key(), "evidence", keys, errors);
        }

        return keys;
    }

    private void validateItemKeys(
            List<InventoryItemData> items,
            Set<String> nodeKeys,
            List<String> errors
    ) {
        Set<String> keys = new HashSet<>();

        for (int i = 0; i < items.size(); i++) {
            InventoryItemData item = items.get(i);
            String path = "inventoryItems[" + i + "]";

            if (item == null) {
                errors.add(path + " must not be null.");
                continue;
            }

            requireText(item.key(), path + ".key", errors);
            requireNodeReference(item.node(), path + ".node", nodeKeys, errors);
            requireText(item.title(), path + ".title", errors);

            addUniqueKey(item.key(), "inventory item", keys, errors);
        }
    }

    private void validateUnlockRules(
            List<UnlockRuleData> rules,
            Set<String> nodeKeys,
            Set<String> puzzleKeys,
            Set<String> evidenceKeys,
            List<String> errors
    ) {
        for (int i = 0; i < rules.size(); i++) {
            UnlockRuleData rule = rules.get(i);
            String rulePath = "unlockRules[" + i + "]";

            if (rule == null) {
                errors.add(rulePath + " must not be null.");
                continue;
            }

            requireNodeReference(
                    rule.targetNode(),
                    rulePath + ".targetNode",
                    nodeKeys,
                    errors
            );

            validateOperator(rule.operator(), rulePath + ".operator", errors);

            List<UnlockConditionData> conditions = safe(rule.conditions());

            if (conditions.isEmpty()) {
                errors.add(
                        rulePath + ".conditions must contain at least one condition."
                );
            }

            for (int conditionIndex = 0;
                 conditionIndex < conditions.size();
                 conditionIndex++) {

                UnlockConditionData condition = conditions.get(conditionIndex);

                String conditionPath =
                        rulePath + ".conditions[" + conditionIndex + "]";

                if (condition == null) {
                    errors.add(conditionPath + " must not be null.");
                    continue;
                }

                UnlockConditionType type = validateConditionType(
                        condition.type(),
                        conditionPath + ".type",
                        errors
                );

                requireText(
                        condition.reference(),
                        conditionPath + ".reference",
                        errors
                );

                if (condition.reference() == null || type == null) {
                    continue;
                }

                switch (type) {
                    case NODE_COMPLETED -> requireTypedReference(
                            condition.reference(),
                            "node",
                            nodeKeys,
                            conditionPath + ".reference",
                            errors
                    );

                    case PUZZLE_SOLVED -> requireTypedReference(
                            condition.reference(),
                            "puzzle",
                            puzzleKeys,
                            conditionPath + ".reference",
                            errors
                    );

                    case EVIDENCE_DISCOVERED -> requireTypedReference(
                            condition.reference(),
                            "evidence",
                            evidenceKeys,
                            conditionPath + ".reference",
                            errors
                    );
                }
            }
        }
    }

    private void validateOperator(
            String value,
            String path,
            List<String> errors
    ) {
        if (value == null || value.isBlank()) {
            errors.add(path + " is required (AND or OR).");
            return;
        }

        try {
            UnlockOperator.valueOf(value);
        } catch (IllegalArgumentException exception) {
            errors.add(path + " must be AND or OR; found: " + value + ".");
        }
    }

    private UnlockConditionType validateConditionType(
            String value,
            String path,
            List<String> errors
    ) {
        if (value == null || value.isBlank()) {
            errors.add(path + " is required.");
            return null;
        }

        try {
            return UnlockConditionType.valueOf(value);
        } catch (IllegalArgumentException exception) {
            errors.add(
                    path + " must be one of NODE_COMPLETED, PUZZLE_SOLVED, "
                            + "EVIDENCE_DISCOVERED; found: " + value + "."
            );
            return null;
        }
    }

    private void requireTypedReference(
            String value,
            String type,
            Set<String> validKeys,
            String path,
            List<String> errors
    ) {
        if (!validKeys.contains(value)) {
            errors.add(
                    path + " references an unknown " + type + ": " + value + "."
            );
        }
    }

    private void addUniqueKey(
            String key,
            String type,
            Set<String> keys,
            List<String> errors
    ) {
        if (key != null && !key.isBlank() && !keys.add(key)) {
            errors.add("Duplicate " + type + " key: " + key + ".");
        }
    }

    private void requireNodeReference(
            String value,
            String path,
            Set<String> nodeKeys,
            List<String> errors
    ) {
        requireText(value, path, errors);

        if (value != null && !nodeKeys.contains(value)) {
            errors.add(path + " references an unknown node: " + value + ".");
        }
    }

    private void requireText(
            String value,
            String path,
            List<String> errors
    ) {
        if (value == null || value.isBlank()) {
            errors.add(path + " is required.");
        }
    }

    private <T> List<T> safe(List<T> values) {
        return values == null ? List.of() : values;
    }

    private void validatePuzzleDependencies(
            List<PuzzleData> puzzles,
            List<PuzzleData> alternativePuzzles,
            Set<String> puzzleKeys,
            List<String> errors
    ) {
        Map<String, List<String>> dependencies = new HashMap<>();

        for (int i = 0; i < puzzles.size(); i++) {
            PuzzleData puzzle = puzzles.get(i);

            if (puzzle == null || puzzle.key() == null || puzzle.key().isBlank()) {
                continue;
            }

            List<String> requiredPuzzles = safe(puzzle.requiresPuzzles());
            Set<String> uniqueReferences = new HashSet<>();

            for (int j = 0; j < requiredPuzzles.size(); j++) {
                String reference = requiredPuzzles.get(j);
                String path = "puzzles[" + i + "].requiresPuzzles[" + j + "]";

                requireText(reference, path, errors);

                if (reference == null || reference.isBlank()) {
                    continue;
                }

                if (!uniqueReferences.add(reference)) {
                    errors.add(path + " contains a duplicate reference: " + reference + ".");
                }

                if (reference.equals(puzzle.key())) {
                    errors.add(path + " cannot reference the puzzle itself.");
                }

                if (!puzzleKeys.contains(reference)) {
                    errors.add(
                            path + " references an unknown puzzle: " + reference + "."
                    );
                }
            }

            dependencies.put(puzzle.key(), requiredPuzzles);
        }

        // Dependencies belong to the original collaborative puzzle, not its Solo replacement.
        for (int i = 0; i < alternativePuzzles.size(); i++) {
            PuzzleData puzzle = alternativePuzzles.get(i);

            if (puzzle != null && !safe(puzzle.requiresPuzzles()).isEmpty()) {
                errors.add(
                        "alternativePuzzles[" + i
                                + "].requiresPuzzles must not be provided. "
                                + "Define dependencies on the original puzzle instead."
                );
            }
        }

        validateDependencyCycles(dependencies, errors);
    }

    private void validateDependencyCycles(
            Map<String, List<String>> dependencies,
            List<String> errors
    ) {
        Set<String> visited = new HashSet<>();
        Set<String> currentlyVisiting = new HashSet<>();

        for (String puzzleKey : dependencies.keySet()) {
            if (hasDependencyCycle(
                    puzzleKey,
                    dependencies,
                    visited,
                    currentlyVisiting
            )) {
                errors.add(
                        "Circular puzzle dependency detected involving: "
                                + puzzleKey + "."
                );
            }
        }
    }

    private boolean hasDependencyCycle(
            String puzzleKey,
            Map<String, List<String>> dependencies,
            Set<String> visited,
            Set<String> currentlyVisiting
    ) {
        if (currentlyVisiting.contains(puzzleKey)) {
            return true;
        }

        if (visited.contains(puzzleKey)) {
            return false;
        }

        currentlyVisiting.add(puzzleKey);

        boolean cycleFound = false;

        for (String requiredPuzzle : dependencies.getOrDefault(
                puzzleKey,
                List.of()
        )) {
            if (dependencies.containsKey(requiredPuzzle)
                    && hasDependencyCycle(
                    requiredPuzzle,
                    dependencies,
                    visited,
                    currentlyVisiting
            )) {
                cycleFound = true;
                break;
            }
        }

        currentlyVisiting.remove(puzzleKey);
        visited.add(puzzleKey);

        return cycleFound;
    }

}
