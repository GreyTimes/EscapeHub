
package com.escapehub.escapehub.puzzle.controller;

import com.escapehub.escapehub.auth.security.CurrentUserRequestAttributes;
import com.escapehub.escapehub.mission.session.controller.SessionExceptionHandler;
import com.escapehub.escapehub.mission.session.service.SessionException;
import com.escapehub.escapehub.puzzle.dto.PuzzleAnswerResponse;
import com.escapehub.escapehub.puzzle.dto.PuzzleResponse;
import com.escapehub.escapehub.puzzle.entity.PuzzleType;
import com.escapehub.escapehub.puzzle.service.PuzzleService;
import com.escapehub.escapehub.puzzle.dto.PuzzleSearchResponse;
import com.escapehub.escapehub.puzzle.dto.PuzzleSearchResult;
import com.escapehub.escapehub.puzzle.handler.ExternalDataPuzzleConfiguration.ExternalSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

class PuzzleControllerTest {

    private static final String USER_ATTRIBUTE =
            CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE;

    private PuzzleService puzzleService;
    private MockMvc mockMvc;

    private final UUID userId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();
    private final UUID nodeId = UUID.randomUUID();
    private final UUID puzzleId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        puzzleService = mock(PuzzleService.class);

        mockMvc = standaloneSetup(new PuzzleController(puzzleService))
                .setControllerAdvice(new SessionExceptionHandler())
                .build();
    }

    @Test
    void getPuzzlesReturnsQuestionWithoutCorrectAnswer() throws Exception {
        when(puzzleService.getPuzzlesForNode(sessionId, nodeId, userId))
                .thenReturn(List.of(
                        new PuzzleResponse(
                                puzzleId,
                                nodeId,
                                "What is the capital of Greece?",
                                true,
                                false,
                                0,
                                PuzzleType.QUESTION,
                                null,
                                null
                        )
                ));

        mockMvc.perform(get(
                        "/api/v1/sessions/{sessionId}/nodes/{nodeId}/puzzles",
                        sessionId,
                        nodeId
                )
                        .requestAttr(USER_ATTRIBUTE, userId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(puzzleId.toString()))
                .andExpect(jsonPath("$[0].question")
                        .value("What is the capital of Greece?"))
                .andExpect(jsonPath("$[0].solved").value(false))
                .andExpect(jsonPath("$[0].type").value("QUESTION"))
                .andExpect(jsonPath("$[0].externalSource").value((Object) null))
                .andExpect(jsonPath("$[0].externalQuery").value((Object) null))
                .andExpect(jsonPath("$[0].correctAnswer").doesNotExist())
                .andExpect(jsonPath("$[0].answer").doesNotExist());
    }

    @Test
    void getPuzzlesReturnsExternalDataMetadataWithoutExpectedAnswer()
            throws Exception {

        when(puzzleService.getPuzzlesForNode(sessionId, nodeId, userId))
                .thenReturn(List.of(
                        new PuzzleResponse(
                                puzzleId,
                                nodeId,
                                "Which entity matches the investigation?",
                                false,
                                false,
                                0,
                                PuzzleType.EXTERNAL_DATA,
                                "WIKIDATA",
                                "Blackwood collection"
                        )
                ));

        mockMvc.perform(get(
                        "/api/v1/sessions/{sessionId}/nodes/{nodeId}/puzzles",
                        sessionId,
                        nodeId
                )
                        .requestAttr(USER_ATTRIBUTE, userId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(puzzleId.toString()))
                .andExpect(jsonPath("$[0].type").value("EXTERNAL_DATA"))
                .andExpect(jsonPath("$[0].externalSource").value("WIKIDATA"))
                .andExpect(jsonPath("$[0].externalQuery")
                        .value("Blackwood collection"))
                .andExpect(jsonPath("$[0].externalExpectedAnswer").doesNotExist())
                .andExpect(jsonPath("$[0].externalAcceptedAnswers").doesNotExist())
                .andExpect(jsonPath("$[0].correctAnswer").doesNotExist());
    }

    @Test
    void correctAnswerReturnsSolvedResult() throws Exception {
        when(puzzleService.submitAnswer(
                sessionId,
                puzzleId,
                "Athens",
                userId
        )).thenReturn(
                new PuzzleAnswerResponse(
                        puzzleId,
                        true,
                        true,
                        1,
                        true,
                        "Correct! You completed the mission."
                )
        );

        mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/answer",
                        sessionId,
                        puzzleId
                )
                        .requestAttr(USER_ATTRIBUTE, userId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"Athens\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correct").value(true))
                .andExpect(jsonPath("$.solved").value(true))
                .andExpect(jsonPath("$.missionCompleted").value(true));
    }

    @Test
    void wrongAnswerReturnsNotCorrect() throws Exception {
        when(puzzleService.submitAnswer(
                sessionId,
                puzzleId,
                "Sparta",
                userId
        )).thenReturn(
                new PuzzleAnswerResponse(
                        puzzleId,
                        false,
                        false,
                        1,
                        false,
                        "Wrong answer. Try again."
                )
        );

        mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/answer",
                        sessionId,
                        puzzleId
                )
                        .requestAttr(USER_ATTRIBUTE, userId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"Sparta\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correct").value(false))
                .andExpect(jsonPath("$.solved").value(false));
    }

    @Test
    void blankAnswerReturnsBadRequest() throws Exception {
        mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/answer",
                        sessionId,
                        puzzleId
                )
                        .requestAttr(USER_ATTRIBUTE, userId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("answer is required"));

        verifyNoInteractions(puzzleService);
    }

    @Test
    void unknownPuzzleReturnsNotFound() throws Exception {
        when(puzzleService.submitAnswer(any(), any(), any(), any()))
                .thenThrow(new SessionException(
                        SessionException.Reason.PUZZLE_NOT_FOUND,
                        "Puzzle not found."
                ));

        mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/answer",
                        sessionId,
                        puzzleId
                )
                        .requestAttr(USER_ATTRIBUTE, userId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"Athens\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void playerInAnotherRoomGetsForbidden() throws Exception {
        when(puzzleService.getPuzzlesForNode(sessionId, nodeId, userId))
                .thenThrow(new SessionException(
                        SessionException.Reason.NOT_IN_PUZZLE_ROOM,
                        "You must be in this room to see or answer its puzzles."
                ));

        mockMvc.perform(get(
                        "/api/v1/sessions/{sessionId}/nodes/{nodeId}/puzzles",
                        sessionId,
                        nodeId
                )
                        .requestAttr(USER_ATTRIBUTE, userId))
                .andExpect(status().isForbidden());
    }


    @Test
    void searchExternalPuzzleReturnsWikidataResults() throws Exception {
        PuzzleSearchResponse response = new PuzzleSearchResponse(
                puzzleId,
                ExternalSource.WIKIDATA,
                "Douglas Adams",
                List.of(
                        new PuzzleSearchResult(
                                "Q42",
                                "Douglas Adams",
                                "English writer and humorist",
                                "https://www.wikidata.org/wiki/Q42",
                                List.of(),
                                null,
                                null
                        )
                )
        );

        when(puzzleService.searchExternalPuzzle(
                sessionId,
                puzzleId,
                "Douglas Adams",
                userId
        )).thenReturn(response);

        mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/search",
                        sessionId,
                        puzzleId
                )
                        .requestAttr(USER_ATTRIBUTE, userId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"Douglas Adams\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.puzzleId").value(puzzleId.toString()))
                .andExpect(jsonPath("$.source").value("WIKIDATA"))
                .andExpect(jsonPath("$.query").value("Douglas Adams"))
                .andExpect(jsonPath("$.results[0].id").value("Q42"))
                .andExpect(jsonPath("$.results[0].title").value("Douglas Adams"))
                .andExpect(jsonPath("$.results[0].description")
                        .value("English writer and humorist"))
                .andExpect(jsonPath("$.results[0].url")
                        .value("https://www.wikidata.org/wiki/Q42"));
    }

    @Test
    void searchExternalPuzzleReturnsOpenLibraryResults() throws Exception {
        PuzzleSearchResponse response = new PuzzleSearchResponse(
                puzzleId,
                ExternalSource.OPEN_LIBRARY,
                "The Hobbit",
                List.of(
                        new PuzzleSearchResult(
                                "/works/OL123W",
                                "The Hobbit",
                                null,
                                "https://openlibrary.org/works/OL123W",
                                List.of("J. R. R. Tolkien"),
                                1937,
                                150
                        )
                )
        );

        when(puzzleService.searchExternalPuzzle(
                sessionId,
                puzzleId,
                "The Hobbit",
                userId
        )).thenReturn(response);

        mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/search",
                        sessionId,
                        puzzleId
                )
                        .requestAttr(USER_ATTRIBUTE, userId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"The Hobbit\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("OPEN_LIBRARY"))
                .andExpect(jsonPath("$.query").value("The Hobbit"))
                .andExpect(jsonPath("$.results[0].title").value("The Hobbit"))
                .andExpect(jsonPath("$.results[0].authors[0]")
                        .value("J. R. R. Tolkien"))
                .andExpect(jsonPath("$.results[0].firstPublishYear").value(1937))
                .andExpect(jsonPath("$.results[0].editionCount").value(150));
    }

    @Test
    void searchExternalPuzzleReturnsEmptyResults() throws Exception {
        when(puzzleService.searchExternalPuzzle(
                sessionId,
                puzzleId,
                "Unknown entity",
                userId
        )).thenReturn(
                new PuzzleSearchResponse(
                        puzzleId,
                        ExternalSource.WIKIDATA,
                        "Unknown entity",
                        List.of()
                )
        );

        mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/search",
                        sessionId,
                        puzzleId
                )
                        .requestAttr(USER_ATTRIBUTE, userId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"Unknown entity\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results").isArray())
                .andExpect(jsonPath("$.results").isEmpty());
    }

    @Test
    void blankSearchQueryReturnsBadRequest() throws Exception {
        mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/search",
                        sessionId,
                        puzzleId
                )
                        .requestAttr(USER_ATTRIBUTE, userId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"   \"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(puzzleService);
    }

    @Test
    void missingSearchQueryReturnsBadRequest() throws Exception {
        mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/search",
                        sessionId,
                        puzzleId
                )
                        .requestAttr(USER_ATTRIBUTE, userId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(puzzleService);
    }

    @Test
    void searchQueryLongerThan255CharactersReturnsBadRequest()
            throws Exception {

        String query = "a".repeat(256);

        mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/search",
                        sessionId,
                        puzzleId
                )
                        .requestAttr(USER_ATTRIBUTE, userId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"" + query + "\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(puzzleService);
    }

    @Test
    void unavailableExternalSearchReturnsServiceUnavailable()
            throws Exception {

        when(puzzleService.searchExternalPuzzle(
                sessionId,
                puzzleId,
                "Douglas Adams",
                userId
        )).thenThrow(new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "External data search is currently unavailable."
        ));

        mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/search",
                        sessionId,
                        puzzleId
                )
                        .requestAttr(USER_ATTRIBUTE, userId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"Douglas Adams\"}"))
                .andExpect(status().isServiceUnavailable());
    }

}
