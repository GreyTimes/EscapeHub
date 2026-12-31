package com.escapehub.escapehub.mission.session.dto;

import com.escapehub.escapehub.mission.session.entity.MissionSessionStatus;
import com.escapehub.escapehub.mission.session.entity.SessionMode;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record MissionResultResponse(
        UUID sessionId,
        UUID missionVersionId,
        SessionMode mode,
        MissionSessionStatus status,
        Instant startedAt,
        Instant completedAt,
        long totalDurationSeconds,
        List<SolvedPuzzle> solvedPuzzles,
        List<DiscoveredEvidence> discoveredEvidence,
        List<PlayerContribution> playerContributions
) {

    public record SolvedPuzzle(
            UUID puzzleId,
            String question,
            boolean finalPuzzle,
            int attemptsUsed,
            UUID solvedByUserId,
            String solvedByDisplayName,
            Instant solvedAt
    ) {
    }

    public record DiscoveredEvidence(
            UUID evidenceId,
            String title,
            UUID discoveredByUserId,
            String discoveredByDisplayName,
            Instant discoveredAt
    ) {
    }

    public record PlayerContribution(
            UUID userId,
            String displayName,
            int puzzlesSolved,
            int evidenceDiscovered
    ) {
    }
}
