
package com.escapehub.escapehub.puzzle.controller;

import com.escapehub.escapehub.auth.security.CurrentUserRequestAttributes;
import com.escapehub.escapehub.puzzle.collaborative.service.CollaborativePuzzleService;
import com.escapehub.escapehub.puzzle.dto.CollaborativeContributionAnswerResponse;
import com.escapehub.escapehub.puzzle.dto.CollaborativeContributionResponse;
import com.escapehub.escapehub.puzzle.dto.SubmitCollaborativeContributionRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/sessions/{sessionId}/puzzles/{puzzleId}")
public class CollaborativePuzzleController {

    private final CollaborativePuzzleService collaborativePuzzleService;

    public CollaborativePuzzleController(
            CollaborativePuzzleService collaborativePuzzleService
    ) {
        this.collaborativePuzzleService = collaborativePuzzleService;
    }

    @GetMapping("/contribution")
    public CollaborativeContributionResponse getContribution(
            @PathVariable UUID sessionId,
            @PathVariable UUID puzzleId,
            @RequestAttribute(
                    name = CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE,
                    required = false
            ) UUID currentUserId
    ) {
        return collaborativePuzzleService.getContributionForPlayer(
                sessionId,
                puzzleId,
                currentUserId
        );
    }

    @PostMapping("/contributions/submit")
    public CollaborativeContributionAnswerResponse submitContribution(
            @PathVariable UUID sessionId,
            @PathVariable UUID puzzleId,
            @Valid @RequestBody SubmitCollaborativeContributionRequest request,
            @RequestAttribute(
                    name = CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE,
                    required = false
            ) UUID currentUserId
    ) {
        return collaborativePuzzleService.submitContribution(
                sessionId,
                puzzleId,
                request.answer(),
                currentUserId
        );
    }
}
