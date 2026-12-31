package com.escapehub.escapehub.puzzle.dto;

import java.util.UUID;

public record CollaborativeContributionAnswerResponse(
        UUID puzzleId,
        UUID contributionId,
        boolean correct,
        boolean contributionSolved,
        int attemptsUsed,
        int totalContributions,
        int completedContributions,
        boolean puzzleSolved,
        boolean missionCompleted,
        String message
) {
}
