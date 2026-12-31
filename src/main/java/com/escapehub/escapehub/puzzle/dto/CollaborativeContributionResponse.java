package com.escapehub.escapehub.puzzle.dto;

import java.util.UUID;

public record CollaborativeContributionResponse(
        UUID puzzleId,
        Contribution contribution,
        int attemptsUsed,
        boolean solved,
        int totalContributions,
        int completedContributions,
        boolean puzzleSolved
) {
    public record Contribution(
            UUID id,
            String key,
            String question
    ) {
    }
}
