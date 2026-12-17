package com.escapehub.escapehub.mission.lobby.dto;

import com.escapehub.escapehub.mission.lobby.entity.Lobby;
import com.escapehub.escapehub.mission.lobby.entity.LobbyMember;
import com.escapehub.escapehub.mission.lobby.entity.LobbyStatus;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record LobbyResponse(
        UUID id,
        UUID teamId,
        UUID missionVersionId,
        UUID createdByUserId,
        LobbyStatus status,
        Instant createdAt,
        Instant startedAt,
        List<LobbyMemberResponse> members,
        UUID sessionId
) {
    public LobbyResponse(
            UUID id,
            UUID teamId,
            UUID missionVersionId,
            UUID createdByUserId,
            LobbyStatus status,
            Instant createdAt,
            Instant startedAt,
            List<LobbyMemberResponse> members
    ) {
        this(
                id,
                teamId,
                missionVersionId,
                createdByUserId,
                status,
                createdAt,
                startedAt,
                members,
                null
        );
    }

    public static LobbyResponse from(Lobby lobby, List<LobbyMember> members) {
        return from(lobby, members, Map.of(), null);
    }

    public static LobbyResponse from(
            Lobby lobby,
            List<LobbyMember> members,
            Map<UUID, String> displayNamesByUserId,
            UUID sessionId
    ) {
        List<LobbyMemberResponse> memberResponses = members.stream()
                .map(member -> LobbyMemberResponse.from(
                        member,
                        displayNamesByUserId.get(member.getUserId())
                ))
                .toList();

        return new LobbyResponse(
                lobby.getId(),
                lobby.getTeamId(),
                lobby.getMissionVersionId(),
                lobby.getCreatedByUserId(),
                lobby.getStatus(),
                lobby.getCreatedAt(),
                lobby.getStartedAt(),
                memberResponses,
                sessionId
        );
    }
}