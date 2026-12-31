package com.escapehub.escapehub.mission.definition.importer;

import java.util.List;

public record MissionImportDefinition(
        int schemaVersion,
        String environmentId,
        List<NodeDefinition> nodes
) {
    public record NodeDefinition(
            String id,
            String environmentId
    ) {}
}