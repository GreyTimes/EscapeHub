
package com.escapehub.escapehub.puzzle.handler;

import com.escapehub.escapehub.integration.openlibrary.dto.OpenLibraryBookResult;
import com.escapehub.escapehub.integration.snapshot.ExternalDataSnapshot;
import com.escapehub.escapehub.integration.snapshot.ExternalDataSnapshotService;
import com.escapehub.escapehub.integration.wikidata.dto.WikidataSearchResult;
import com.escapehub.escapehub.puzzle.entity.PuzzleType;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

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
            throw new IllegalArgumentException(
                    "External puzzle configuration is missing"
            );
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
            throw new IllegalArgumentException(
                    "External puzzle configuration must not be null"
            );
        }

        if (config.source() == null) {
            throw new IllegalArgumentException(
                    "External puzzle source (WIKIDATA / OPEN_LIBRARY) is required"
            );
        }

        if (config.query() == null || config.query().isBlank()) {
            throw new IllegalArgumentException(
                    "External puzzle query must not be blank"
            );
        }

        boolean hasExpected = config.expectedAnswer() != null
                && !config.expectedAnswer().isBlank();

        boolean hasAccepted = config.acceptedAnswers() != null
                && config.acceptedAnswers().stream()
                .anyMatch(answer -> answer != null && !answer.isBlank());

        if (!hasExpected && !hasAccepted) {
            throw new IllegalArgumentException(
                    "At least one expected or accepted answer must be provided"
            );
        }
    }

    public boolean evaluateAnswer(
            UUID missionVersionId,
            UUID puzzleId,
            ExternalDataPuzzleConfiguration config,
            String playerAnswer
    ) {
        Objects.requireNonNull(missionVersionId, "Mission version ID must not be null");
        Objects.requireNonNull(puzzleId, "Puzzle ID must not be null");

        validateConfiguration(config);

        List<String> snapshotValues = loadSnapshotValues(
                missionVersionId,
                puzzleId,
                config
        );

        if (snapshotValues.isEmpty()) {
            throw new ExternalDataUnavailableException(
                    "Snapshot contains no usable data for source="
                            + config.source()
                            + ", query="
                            + config.query()
            );
        }

        // The configured expected answer must be supported by
        // the stored external data before the player's answer is evaluated.
        boolean expectedAnswerExistsInSnapshot = snapshotValues.stream()
                .anyMatch(config::matches);

        if (!expectedAnswerExistsInSnapshot) {
            throw new ExternalDataUnavailableException(
                    "Stored snapshot does not contain the configured expected answer"
            );
        }

        return config.matches(playerAnswer);
    }

    private List<String> loadSnapshotValues(
            UUID missionVersionId,
            UUID puzzleId,
            ExternalDataPuzzleConfiguration config
    ) {
        String snapshotSource = resolveSnapshotSource(config.source());

        ExternalDataSnapshot snapshot = snapshotService.findExistingSnapshot(
                        missionVersionId,
                        puzzleId,
                        snapshotSource
                )
                .orElseThrow(() -> new ExternalDataUnavailableException(
                        "No stored snapshot found for source="
                                + snapshotSource
                                + ", puzzle="
                                + puzzleId
                ));

        String normalizedData = snapshot.getNormalizedData();

        if (normalizedData == null || normalizedData.isBlank()) {
            throw new ExternalDataUnavailableException(
                    "Stored snapshot data is empty"
            );
        }

        try {
            return switch (config.source()) {
                case WIKIDATA -> readWikidataValues(normalizedData);
                case OPEN_LIBRARY -> readOpenLibraryValues(normalizedData);
            };
        } catch (JacksonException ex) {
            throw new ExternalDataUnavailableException(
                    "Failed to deserialize stored snapshot for " + snapshotSource,
                    ex
            );
        }
    }

    private List<String> readWikidataValues(String normalizedData)
            throws JacksonException {

        List<WikidataSearchResult> results = objectMapper.readValue(
                normalizedData,
                new TypeReference<List<WikidataSearchResult>>() {}
        );

        List<String> values = new ArrayList<>();

        if (results == null) {
            return values;
        }

        for (WikidataSearchResult result : results) {
            if (result == null) {
                continue;
            }

            addIfNotBlank(values, result.label());
            addIfNotBlank(values, result.id());
            addIfNotBlank(values, result.description());
        }

        return values;
    }

    private List<String> readOpenLibraryValues(String normalizedData)
            throws JacksonException {

        List<OpenLibraryBookResult> results = objectMapper.readValue(
                normalizedData,
                new TypeReference<List<OpenLibraryBookResult>>() {}
        );

        List<String> values = new ArrayList<>();

        if (results == null) {
            return values;
        }

        for (OpenLibraryBookResult result : results) {
            if (result == null) {
                continue;
            }

            addIfNotBlank(values, result.title());
            addIfNotBlank(values, result.workKey());

            if (result.firstPublishYear() != null) {
                values.add(String.valueOf(result.firstPublishYear()));
            }

            if (result.authors() != null) {
                result.authors().forEach(author ->
                        addIfNotBlank(values, author)
                );
            }
        }

        return values;
    }

    private void addIfNotBlank(List<String> values, String value) {
        if (value != null && !value.isBlank()) {
            values.add(value);
        }
    }

    private String resolveSnapshotSource(
            ExternalDataPuzzleConfiguration.ExternalSource source
    ) {
        return switch (source) {
            case WIKIDATA -> "WIKIDATA_SEARCH";
            case OPEN_LIBRARY -> "OPEN_LIBRARY_SEARCH";
        };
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
