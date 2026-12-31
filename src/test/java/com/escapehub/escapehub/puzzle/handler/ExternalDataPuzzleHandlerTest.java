package com.escapehub.escapehub.puzzle.handler;

import com.escapehub.escapehub.integration.snapshot.ExternalDataSnapshot;
import com.escapehub.escapehub.integration.snapshot.ExternalDataSnapshotService;
import com.escapehub.escapehub.puzzle.entity.PuzzleType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;

import java.util.Optional;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ExternalDataPuzzleHandlerTest {

    @Mock
    private ExternalDataSnapshotService snapshotService;

    @Mock
    private ExternalDataSnapshot snapshot;

    private ObjectMapper objectMapper;
    private ExternalDataPuzzleHandler handler;

    private final UUID missionVersionId = UUID.randomUUID();
    private final UUID puzzleId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        handler = new ExternalDataPuzzleHandler(snapshotService, objectMapper);
    }

    @Test
    void shouldEvaluateCorrectAndIncorrectAnswerUsingWikidataSnapshot() {
        ExternalDataPuzzleConfiguration config =
                new ExternalDataPuzzleConfiguration(
                        ExternalDataPuzzleConfiguration.ExternalSource.WIKIDATA,
                        "Napoleon",
                        "Napoleon Bonaparte",
                        List.of("Napoleon", "Napoleon I"),
                        true
                );

        String normalizedData = """
                [
                    {
                        "id": "Q517",
                        "label": "Napoleon Bonaparte",
                        "description": "French military leader",
                        "entityUrl": "https://www.wikidata.org/wiki/Q517"
                    }
                ]
                """;

        when(snapshotService.findExistingSnapshot(
                missionVersionId,
                puzzleId,
                "WIKIDATA_SEARCH"
        )).thenReturn(Optional.of(snapshot));

        when(snapshot.getNormalizedData()).thenReturn(normalizedData);

        assertTrue(handler.evaluateAnswer(
                missionVersionId, puzzleId, config, "napoleon bonaparte"
        ));

        assertTrue(handler.evaluateAnswer(
                missionVersionId, puzzleId, config, "NAPOLEON I"
        ));

        assertFalse(handler.evaluateAnswer(
                missionVersionId, puzzleId, config, "Julius Caesar"
        ));

        verify(snapshotService, times(3)).findExistingSnapshot(
                missionVersionId,
                puzzleId,
                "WIKIDATA_SEARCH"
        );
    }

    @Test
    void shouldThrowUnavailableExceptionWhenSnapshotContainsMalformedJson() {
        ExternalDataPuzzleConfiguration config =
                new ExternalDataPuzzleConfiguration(
                        ExternalDataPuzzleConfiguration.ExternalSource.WIKIDATA,
                        "Napoleon",
                        "Napoleon Bonaparte",
                        List.of(),
                        true
                );

        when(snapshotService.findExistingSnapshot(
                missionVersionId,
                puzzleId,
                "WIKIDATA_SEARCH"
        )).thenReturn(Optional.of(snapshot));

        when(snapshot.getNormalizedData()).thenReturn("{ invalid json");

        assertThrows(
                ExternalDataPuzzleHandler.ExternalDataUnavailableException.class,
                () -> handler.evaluateAnswer(
                        missionVersionId,
                        puzzleId,
                        config,
                        "Napoleon Bonaparte"
                )
        );
    }

    @Test
    void shouldEvaluateAnswerUsingOpenLibrarySnapshot() {
        ExternalDataPuzzleConfiguration config =
                new ExternalDataPuzzleConfiguration(
                        ExternalDataPuzzleConfiguration.ExternalSource.OPEN_LIBRARY,
                        "Fantastic Mr. Fox",
                        "Fantastic Mr. Fox",
                        List.of(),
                        true
                );

        String normalizedData = """
                [
                    {
                        "workKey": "OL45804W",
                        "title": "Fantastic Mr. Fox",
                        "authors": ["Roald Dahl"],
                        "firstPublishYear": 1970,
                        "editionCount": 42
                    }
                ]
                """;

        when(snapshotService.findExistingSnapshot(
                missionVersionId,
                puzzleId,
                "OPEN_LIBRARY_SEARCH"
        )).thenReturn(Optional.of(snapshot));

        when(snapshot.getNormalizedData()).thenReturn(normalizedData);

        assertTrue(handler.evaluateAnswer(
                missionVersionId, puzzleId, config, "fantastic mr. fox"
        ));

        assertFalse(handler.evaluateAnswer(
                missionVersionId, puzzleId, config, "Matilda"
        ));

        verify(snapshotService, times(2)).findExistingSnapshot(
                missionVersionId,
                puzzleId,
                "OPEN_LIBRARY_SEARCH"
        );
    }

    @Test
    void shouldThrowUnavailableExceptionWhenSnapshotIsMissing() {
        ExternalDataPuzzleConfiguration config =
                new ExternalDataPuzzleConfiguration(
                        ExternalDataPuzzleConfiguration.ExternalSource.WIKIDATA,
                        "Unknown entity",
                        "Unknown",
                        List.of(),
                        true
                );

        when(snapshotService.findExistingSnapshot(
                missionVersionId,
                puzzleId,
                "WIKIDATA_SEARCH"
        )).thenReturn(Optional.empty());

        assertThrows(
                ExternalDataPuzzleHandler.ExternalDataUnavailableException.class,
                () -> handler.evaluateAnswer(
                        missionVersionId, puzzleId, config, "Unknown"
                )
        );

        verify(snapshotService, never()).getOrCreateSnapshot(
                any(), any(), any(), any(), any()
        );
    }

    @Test
    void shouldThrowUnavailableExceptionWhenSnapshotIsEmpty() {
        ExternalDataPuzzleConfiguration config =
                new ExternalDataPuzzleConfiguration(
                        ExternalDataPuzzleConfiguration.ExternalSource.OPEN_LIBRARY,
                        "Unknown",
                        "Unknown",
                        List.of(),
                        true
                );

        when(snapshotService.findExistingSnapshot(
                missionVersionId,
                puzzleId,
                "OPEN_LIBRARY_SEARCH"
        )).thenReturn(Optional.of(snapshot));

        when(snapshot.getNormalizedData()).thenReturn("[]");

        assertThrows(
                ExternalDataPuzzleHandler.ExternalDataUnavailableException.class,
                () -> handler.evaluateAnswer(
                        missionVersionId, puzzleId, config, "Unknown"
                )
        );
    }

    @Test
    void shouldThrowUnavailableExceptionWhenSnapshotDoesNotSupportExpectedAnswer() {
        ExternalDataPuzzleConfiguration config =
                new ExternalDataPuzzleConfiguration(
                        ExternalDataPuzzleConfiguration.ExternalSource.WIKIDATA,
                        "Napoleon",
                        "Julius Caesar",
                        List.of(),
                        true
                );

        when(snapshotService.findExistingSnapshot(
                missionVersionId,
                puzzleId,
                "WIKIDATA_SEARCH"
        )).thenReturn(Optional.of(snapshot));

        when(snapshot.getNormalizedData()).thenReturn("""
                [
                    {
                        "id": "Q517",
                        "label": "Napoleon Bonaparte",
                        "description": "French military leader"
                    }
                ]
                """);

        assertThrows(
                ExternalDataPuzzleHandler.ExternalDataUnavailableException.class,
                () -> handler.evaluateAnswer(
                        missionVersionId, puzzleId, config, "Julius Caesar"
                )
        );
    }

    @Test
    void shouldRejectInvalidConfiguration() {
        ExternalDataPuzzleConfiguration invalidConfig =
                new ExternalDataPuzzleConfiguration(
                        ExternalDataPuzzleConfiguration.ExternalSource.OPEN_LIBRARY,
                        " ",
                        "",
                        List.of(),
                        true
                );

        assertThrows(
                IllegalArgumentException.class,
                () -> handler.validateConfiguration(invalidConfig)
        );
    }

    @Test
    void shouldRejectNullConfiguration() {
        assertThrows(
                IllegalArgumentException.class,
                () -> handler.validateConfiguration(null)
        );
    }

    @Test
    void shouldKeepQuestionPuzzleTypeDistinctFromExternalData() {
        assertEquals(PuzzleType.EXTERNAL_DATA, handler.supports());
        assertNotEquals(PuzzleType.QUESTION, handler.supports());
    }
}
