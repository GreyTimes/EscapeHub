package com.escapehub.escapehub.mission.puzzle.handler;

import com.escapehub.escapehub.integration.snapshot.service.ExternalDataSnapshotService;
import com.escapehub.escapehub.mission.puzzle.entity.Puzzle;
import com.escapehub.escapehub.mission.puzzle.entity.PuzzleType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ExternalDataPuzzleHandlerTest {

    @Mock
    private ExternalDataSnapshotService snapshotService;

    private ObjectMapper objectMapper;
    private ExternalDataPuzzleHandler handler;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        handler = new ExternalDataPuzzleHandler(snapshotService, objectMapper);
    }

    @Test
    void shouldEvaluateCorrectAndIncorrectAnswerUsingWikidataSnapshot() {
        ExternalDataPuzzleConfiguration config = new ExternalDataPuzzleConfiguration(
                ExternalDataPuzzleConfiguration.ExternalSource.WIKIDATA,
                "Q517",
                "Napoleon Bonaparte",
                List.of("Napoleon", "Napoleon I"),
                true
        );

        ObjectNode snapshot = objectMapper.createObjectNode();
        snapshot.put("entityId", "Q517");
        snapshot.put("label", "Napoleon Bonaparte");

        when(snapshotService.findSnapshot("WIKIDATA", "Q517")).thenReturn(snapshot);

        Puzzle puzzle = new Puzzle();
        puzzle.setType(PuzzleType.EXTERNAL_DATA);

        assertTrue(handler.evaluateAnswer(puzzle, config, "napoleon bonaparte"));
        assertTrue(handler.evaluateAnswer(puzzle, config, "NAPOLEON I"));
        assertFalse(handler.evaluateAnswer(puzzle, config, "Julius Caesar"));

        verify(snapshotService, times(3)).findSnapshot("WIKIDATA", "Q517");
        verifyNoMoreInteractions(snapshotService);
    }

    @Test
    void shouldEvaluateAnswerUsingOpenLibrarySnapshot() {
        ExternalDataPuzzleConfiguration config = new ExternalDataPuzzleConfiguration(
                ExternalDataPuzzleConfiguration.ExternalSource.OPEN_LIBRARY,
                "OL45804W",
                "Fantastic Mr. Fox",
                List.of(),
                true
        );

        JsonNode snapshot = objectMapper.createObjectNode().put("title", "Fantastic Mr. Fox");
        when(snapshotService.findSnapshot("OPEN_LIBRARY", "OL45804W")).thenReturn(snapshot);

        Puzzle puzzle = new Puzzle();
        puzzle.setType(PuzzleType.EXTERNAL_DATA);

        assertTrue(handler.evaluateAnswer(puzzle, config, "fantastic mr. fox"));
        assertFalse(handler.evaluateAnswer(puzzle, config, "Matilda"));
    }

    @Test
    void shouldThrowUnavailableExceptionWhenSnapshotIsMissingOrEmpty() {
        ExternalDataPuzzleConfiguration config = new ExternalDataPuzzleConfiguration(
                ExternalDataPuzzleConfiguration.ExternalSource.WIKIDATA,
                "Q999999999",
                "Unknown",
                List.of(),
                true
        );

        when(snapshotService.findSnapshot("WIKIDATA", "Q999999999")).thenReturn(null);

        Puzzle puzzle = new Puzzle();
        puzzle.setType(PuzzleType.EXTERNAL_DATA);

        assertThrows(
                ExternalDataPuzzleHandler.ExternalDataUnavailableException.class,
                () -> handler.evaluateAnswer(puzzle, config, "Unknown")
        );
    }

    @Test
    void shouldRejectInvalidConfiguration() {
        ExternalDataPuzzleConfiguration invalidConfig = new ExternalDataPuzzleConfiguration(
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
    void shouldKeepQuestionPuzzleTypeDistinctFromExternalData() {
        assertEquals(PuzzleType.EXTERNAL_DATA, handler.supports());
        assertNotEquals(PuzzleType.QUESTION, handler.supports());
    }
}