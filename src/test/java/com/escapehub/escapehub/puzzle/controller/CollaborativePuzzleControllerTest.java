
package com.escapehub.escapehub.puzzle.controller;

import com.escapehub.escapehub.auth.security.CurrentUserRequestAttributes;
import com.escapehub.escapehub.mission.session.controller.SessionExceptionHandler;
import com.escapehub.escapehub.puzzle.collaborative.service.CollaborativePuzzleService;
import com.escapehub.escapehub.puzzle.dto.CollaborativeContributionAnswerResponse;
import com.escapehub.escapehub.puzzle.dto.CollaborativeContributionResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.*;

class CollaborativePuzzleControllerTest {

    private CollaborativePuzzleService service;
    private MockMvc mockMvc;

    private final UUID userId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();
    private final UUID puzzleId = UUID.randomUUID();
    private final UUID contributionId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = mock(CollaborativePuzzleService.class);

        mockMvc = standaloneSetup(
                new CollaborativePuzzleController(service)
        )
                .setControllerAdvice(new SessionExceptionHandler())
                .build();
    }

    @Test
    void getContributionReturnsOnlyAssignedContributionWithoutExpectedAnswer()
            throws Exception {

        var response = new CollaborativeContributionResponse(
                puzzleId,
                new CollaborativeContributionResponse.Contribution(
                        contributionId,
                        "ledger",
                        "What year appears in the ledger?"
                ),
                2,
                false,
                2,
                1,
                false
        );

        when(service.getContributionForPlayer(
                sessionId,
                puzzleId,
                userId
        )).thenReturn(response);

        mockMvc.perform(get(
                        "/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/contribution",
                        sessionId,
                        puzzleId
                )
                        .requestAttr(
                                CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE,
                                userId
                        ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.puzzleId").value(
                        puzzleId.toString()
                ))
                .andExpect(jsonPath("$.contribution.id").value(
                        contributionId.toString()
                ))
                .andExpect(jsonPath("$.contribution.key").value("ledger"))
                .andExpect(jsonPath("$.attemptsUsed").value(2))
                .andExpect(jsonPath("$.solved").value(false))
                .andExpect(jsonPath("$.totalContributions").value(2))
                .andExpect(jsonPath("$.completedContributions").value(1))
                .andExpect(jsonPath("$.puzzleSolved").value(false))
                .andExpect(jsonPath("$.correctAnswer").doesNotExist())
                .andExpect(jsonPath("$.contribution.correctAnswer").doesNotExist());

        verify(service).getContributionForPlayer(
                sessionId,
                puzzleId,
                userId
        );
    }

    @Test
    void submitContributionReturnsIndependentProgress() throws Exception {

        when(service.submitContribution(
                sessionId,
                puzzleId,
                "1894",
                userId
        )).thenReturn(
                new CollaborativeContributionAnswerResponse(
                        puzzleId,
                        contributionId,
                        true,
                        true,
                        1,
                        2,
                        1,
                        false,
                        false,
                        "Correct! Your contribution is complete."
                )
        );

        mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/contributions/submit",
                        sessionId,
                        puzzleId
                )
                        .requestAttr(
                                CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE,
                                userId
                        )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "answer": "1894"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correct").value(true))
                .andExpect(jsonPath("$.contributionSolved").value(true))
                .andExpect(jsonPath("$.attemptsUsed").value(1))
                .andExpect(jsonPath("$.totalContributions").value(2))
                .andExpect(jsonPath("$.completedContributions").value(1))
                .andExpect(jsonPath("$.puzzleSolved").value(false))
                .andExpect(jsonPath("$.missionCompleted").value(false));

        verify(service).submitContribution(
                sessionId,
                puzzleId,
                "1894",
                userId
        );
    }

    @Test
    void blankAnswerReturnsBadRequest() throws Exception {

        mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/contributions/submit",
                        sessionId,
                        puzzleId
                )
                        .requestAttr(
                                CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE,
                                userId
                        )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "answer": "   "
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void missingAnswerReturnsBadRequest() throws Exception {

        mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/contributions/submit",
                        sessionId,
                        puzzleId
                )
                        .requestAttr(
                                CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE,
                                userId
                        )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void oversizedAnswerReturnsBadRequest() throws Exception {

        String answer = "a".repeat(256);

        mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/contributions/submit",
                        sessionId,
                        puzzleId
                )
                        .requestAttr(
                                CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE,
                                userId
                        )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"" + answer + "\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }
}
