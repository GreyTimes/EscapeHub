package com.escapehub.escapehub.mission.session.dto;

import com.escapehub.escapehub.mission.progression.entity.NodeProgressStatus;

import java.time.Instant;
import java.util.UUID;

public record RoomProgressResponse(
        UUID nodeId,
        NodeProgressStatus status,
        Instant startedAt,
        Instant completedAt
) {
}