package com.escapehub.escapehub.mission.session.dto;

import java.time.Instant;
import java.util.UUID;

public record EvidenceDiscoveryResponse(
        UUID evidenceId,
        UUID nodeId,
        Instant discoveredAt
) {
}