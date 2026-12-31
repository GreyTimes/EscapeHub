package com.escapehub.escapehub.mission.session.dto;

import java.util.UUID;

public record PlayerPositionResponse(
        UUID userId,
        UUID currentNodeId
) {
}