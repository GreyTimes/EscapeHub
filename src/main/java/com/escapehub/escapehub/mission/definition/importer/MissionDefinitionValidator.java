package com.escapehub.escapehub.mission.definition.importer;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class MissionDefinitionValidator {

    private final EnvironmentCatalog environmentCatalog;

    public MissionDefinitionValidator(EnvironmentCatalog environmentCatalog) {
        this.environmentCatalog = Objects.requireNonNull(environmentCatalog, "environmentCatalog must not be null");
    }

    public ValidationResult validate(MissionImportDefinition definition) {
        List<String> errors = new ArrayList<>();

        if (definition == null) {
            errors.add("Mission definition must not be null.");
            return new ValidationResult(errors);
        }

        int schemaVersion = definition.schemaVersion();
        if (schemaVersion != 1 && schemaVersion != 2) {
            errors.add("Unsupported mission schema version: " + schemaVersion);
            return new ValidationResult(errors);
        }

        if (definition.environmentId() != null && !definition.environmentId().isBlank()) {
            validateEnvironmentId(definition.environmentId(), "mission", errors);
        }

        List<MissionImportDefinition.NodeDefinition> nodes = definition.nodes();
        if (nodes != null) {
            for (MissionImportDefinition.NodeDefinition node : nodes) {
                if (node == null) {
                    errors.add("Mission node definition must not be null.");
                    continue;
                }

                String nodeEnvId = node.environmentId();
                boolean isBlank = nodeEnvId == null || nodeEnvId.isBlank();

                if (schemaVersion == 2 && isBlank) {
                    errors.add("Node '" + node.id() + "' must declare an environmentId for schema version 2.");
                    continue;
                }

                if (!isBlank) {
                    validateEnvironmentId(nodeEnvId, "node '" + node.id() + "'", errors);
                }
            }
        }

        return new ValidationResult(errors);
    }

    private void validateEnvironmentId(String environmentId, String source, List<String> errors) {
        String normalized = environmentId.trim();
        if (!environmentCatalog.exists(normalized)) {
            errors.add("Unknown or unsupported environmentId '" + normalized + "' referenced by " + source + ".");
        }
    }
}