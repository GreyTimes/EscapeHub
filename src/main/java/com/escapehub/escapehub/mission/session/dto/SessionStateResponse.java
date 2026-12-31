package com.escapehub.escapehub.mission.session.dto;

import com.escapehub.escapehub.mission.session.entity.MissionSessionStatus;

import java.util.List;
import java.util.UUID;

public record SessionStateResponse(
        UUID sessionId,
        long stateVersion,
        MissionSessionStatus status,
        List<PlayerPositionResponse> playerPositions,
        List<RoomProgressResponse> roomProgress,
        List<CompletedPuzzleResponse> completedPuzzles,
        List<EvidenceDiscoveryResponse> discoveredEvidence,
        boolean hasChanges
) {
}