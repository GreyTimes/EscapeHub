package com.escapehub.escapehub.mission.puzzle.handler;

import com.escapehub.escapehub.integration.snapshot.service.ExternalDataSnapshotService;
import com.escapehub.escapehub.mission.puzzle.entity.Puzzle;
import com.escapehub.escapehub.mission.puzzle.entity.PuzzleType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.Objects;

@Component
public class ExternalDataPuzzleHandler {

    private final ExternalDataSnapshotService snapshotService;
    private final ObjectMapper objectMapper;

    public ExternalDataPuzzleHandler(
            ExternalDataSnapshotService snapshotService,
            ObjectMapper objectMapper
    ) {
        this.snapshotService = Objects.requireNonNull(snapshotService);
        this.objectMapper = Objects.requireNonNull(objectMapper);
    }

    public PuzzleType supports() {
        return PuzzleType.EXTERNAL_DATA;
    }

    public ExternalDataPuzzleConfiguration parseAndValidateConfiguration(Object rawConfig) {
        if (rawConfig == null) {
            throw new IllegalArgumentException("External puzzle configuration is missing");
        }
        ExternalDataPuzzleConfiguration config = objectMapper.convertValue(
                rawConfig,
                ExternalDataPuzzleConfiguration.class
        );
        validateConfiguration(config);
        return config;
    }

    public void validateConfiguration(ExternalDataPuzzleConfiguration config) {
        if (config == null) {
            throw new IllegalArgumentException("External puzzle configuration must not be null");
        }
        if (config.source() == null) {
            throw new IllegalArgumentException("External puzzle source (WIKIDATA / OPEN_LIBRARY) is required");
        }
        if (config.query() == null || config.query().isBlank()) {
            throw new IllegalArgumentException("External puzzle query must not be blank");
        }
        boolean hasExpected = config.expectedAnswer() != null && !config.expectedAnswer().isBlank();
        boolean hasAccepted = config.acceptedAnswers() != null
                && config.acceptedAnswers().stream().anyMatch(a -> a != null && !a.isBlank());
        if (!hasExpected && !hasAccepted) {
            throw new IllegalArgumentException("At least one expected or accepted answer must be provided");
        }
    }

    public boolean evaluateAnswer(Puzzle puzzle, ExternalDataPuzzleConfiguration config, String playerAnswer) {
        Objects.requireNonNull(puzzle, "Puzzle must not be null");
        validateConfiguration(config);

        JsonNode snapshotData = loadSnapshotDataOrThrow(config);
        if (snapshotData == null || snapshotData.isNull() || snapshotData.isEmpty()) {
            throw new ExternalDataUnavailableException(
                    "Snapshot data is empty for source=" + config.source() + ", query=" + config.query()
            );
        }

        return config.matches(playerAnswer);
    }

    private JsonNode loadSnapshotDataOrThrow(ExternalDataPuzzleConfiguration config) {
        try {
            Object rawSnapshot = switch (config.source()) {
                case WIKIDATA, OPEN_LIBRARY -> snapshotService.findSnapshot(config.source().name(), config.query());
            };

            if (rawSnapshot == null) {
                throw new ExternalDataUnavailableException(
                        "No stored snapshot found for " + config.source() + " and query '" + config.query() + "'"
                );
            }

            JsonNode node = rawSnapshot instanceof JsonNode jsonNode
                    ? jsonNode
                    : objectMapper.valueToTree(rawSnapshot);

            if (node == null || node.isMissingNode() || node.isNull()) {
                throw new ExternalDataUnavailableException(
                        "Invalid snapshot payload for " + config.source() + " and query '" + config.query() + "'"
                );
            }

            if (node.path("available").isBoolean() && !node.path("available").asBoolean()) {
                throw new ExternalDataUnavailableException(
                        "Snapshot marked unavailable for " + config.source() + " and query '" + config.query() + "'"
                );
            }

            return node;
        } catch (ExternalDataUnavailableException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ExternalDataUnavailableException(
                    "Failed to retrieve snapshot data for " + config.source() + " and query '" + config.query() + "'",
                    ex
            );
        }
    }

    public static class ExternalDataUnavailableException extends RuntimeException {
        public ExternalDataUnavailableException(String message) {
            super(message);
        }

        public ExternalDataUnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}