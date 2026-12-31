package com.escapehub.escapehub.mission.definition.importer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MissionDefinitionValidatorTest {

    @Mock
    private EnvironmentCatalog environmentCatalog;

    private MissionDefinitionValidator validator;

    @BeforeEach
    void setUp() {
        validator = new MissionDefinitionValidator(environmentCatalog);
    }

    @Test
    void acceptsValidEnvironmentIdsInSchemaV2() {
        when(environmentCatalog.exists("archive_room")).thenReturn(true);
        when(environmentCatalog.exists("vault_room")).thenReturn(true);

        var definition = new MissionImportDefinition(
                2,
                null,
                List.of(
                        new MissionImportDefinition.NodeDefinition("n1", "archive_room"),
                        new MissionImportDefinition.NodeDefinition("n2", "vault_room")
                )
        );

        ValidationResult result = validator.validate(definition);

        assertTrue(result.isValid());
        assertTrue(result.errors().isEmpty());
    }

    @Test
    void rejectsUnknownEnvironmentId() {
        when(environmentCatalog.exists("unknown_env")).thenReturn(false);

        var definition = new MissionImportDefinition(
                2,
                null,
                List.of(new MissionImportDefinition.NodeDefinition("n1", "unknown_env"))
        );

        ValidationResult result = validator.validate(definition);

        assertFalse(result.isValid());
        assertTrue(result.errors().stream().anyMatch(msg -> msg.contains("unknown_env")));
    }

    @Test
    void rejectsNodeWithoutEnvironmentInSchemaV2() {
        var definition = new MissionImportDefinition(
                2,
                null,
                List.of(new MissionImportDefinition.NodeDefinition("n1", null))
        );

        ValidationResult result = validator.validate(definition);

        assertFalse(result.isValid());
        assertTrue(result.errors().stream().anyMatch(msg -> msg.contains("schema version 2")));
    }

    @Test
    void preservesCompatibilityForSchemaV1Definitions() {
        var definition = new MissionImportDefinition(
                1,
                null,
                List.of(new MissionImportDefinition.NodeDefinition("legacy-node", null))
        );

        ValidationResult result = validator.validate(definition);

        assertTrue(result.isValid());
        assertTrue(result.errors().isEmpty());
    }
}