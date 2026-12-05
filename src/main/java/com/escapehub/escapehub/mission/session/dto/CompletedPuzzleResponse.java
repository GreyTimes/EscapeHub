package com.escapehub.escapehub.mission.session.dto;

import java.time.Instant;
import java.util.UUID;

public record CompletedPuzzleResponse(
        UUID puzzleId,
        boolean solved,
        Instant solvedAt
) {
}