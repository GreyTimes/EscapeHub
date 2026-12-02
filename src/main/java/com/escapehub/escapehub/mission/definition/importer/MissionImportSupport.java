package com.escapehub.escapehub.mission.definition.importer;

import com.escapehub.escapehub.mission.puzzle.entity.PuzzleType;
import com.escapehub.escapehub.mission.puzzle.handler.ExternalDataPuzzleConfiguration;
import com.escapehub.escapehub.mission.puzzle.handler.ExternalDataPuzzleHandler;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

public class MissionImportSupport {

    @Component
    public static class ValidatorExtension {
        private final ExternalDataPuzzleHandler externalDataPuzzleHandler;

        public ValidatorExtension(ExternalDataPuzzleHandler externalDataPuzzleHandler) {
            this.externalDataPuzzleHandler = externalDataPuzzleHandler;
        }

        public void validatePuzzleDefinition(
                PuzzleType type,
                String legacyQuestion,
                ExternalDataPuzzleConfiguration externalConfig,
                List<String> errors
        ) {
            if (type == null) {
                errors.add("Puzzle type is required");
                return;
            }

            switch (type) {
                case QUESTION -> {
                    if (legacyQuestion == null || legacyQuestion.isBlank()) {
                        errors.add("QUESTION puzzle requires non-blank question text");
                    }
                }
                case EXTERNAL_DATA -> {
                    try {
                        externalDataPuzzleHandler.validateConfiguration(externalConfig);
                    } catch (IllegalArgumentException ex) {
                        errors.add("Invalid EXTERNAL_DATA puzzle configuration: " + ex.getMessage());
                    }
                }
            }
        }
    }

    @Component
    public static class ImportExtension {
        private final ExternalDataPuzzleHandler externalDataPuzzleHandler;

        public ImportExtension(ExternalDataPuzzleHandler externalDataPuzzleHandler) {
            this.externalDataPuzzleHandler = externalDataPuzzleHandler;
        }

        public ExternalDataPuzzleConfiguration prepareExternalConfiguration(Object rawConfig) {
            return externalDataPuzzleHandler.parseAndValidateConfiguration(rawConfig);
        }

        public Map<String, Object> toMetadataMap(ExternalDataPuzzleConfiguration config) {
            return Map.of(
                    "source", config.source().name(),
                    "query", config.query()
            );
        }
    }
}