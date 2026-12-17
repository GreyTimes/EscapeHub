package com.escapehub.escapehub.mission.lobby.dto;

import com.escapehub.escapehub.mission.lobby.entity.LobbyMember;

import java.time.Instant;
import java.util.UUID;

public record LobbyMemberResponse(
        UUID id,
        UUID userId,
        String displayName,
        Instant joinedAt
) {
    public LobbyMemberResponse(UUID id, UUID userId, Instant joinedAt) {
        this(id, userId, null, joinedAt);
    }

    public static LobbyMemberResponse from(LobbyMember member) {
        return from(member, null);
    }

    public static LobbyMemberResponse from(LobbyMember member, String displayName) {
        return new LobbyMemberResponse(
                member.getId(),
                member.getUserId(),
                displayName,
                member.getJoinedAt()
        );
    }
}