package com.escapehub.escapehub.mission.map.dto;

import com.escapehub.escapehub.mission.map.entity.MissionNode;
import com.escapehub.escapehub.mission.progression.entity.NodeProgressStatus;

import java.util.List;
import java.util.UUID;

public record MapNodeResponse(
        UUID id,
        String nodeKey,
        String title,
        String description,
        int mapX,
        int mapY,
        boolean startingNode,
        List<UUID> connectedNodeIds,
        NodeProgressStatus progressStatus,
        boolean unlocked
) {
    public MapNodeResponse(
            UUID id,
            String nodeKey,
            String title,
            String description,
            int mapX,
            int mapY,
            boolean startingNode,
            List<UUID> connectedNodeIds
    ) {
        this(
                id,
                nodeKey,
                title,
                description,
                mapX,
                mapY,
                startingNode,
                connectedNodeIds,
                NodeProgressStatus.NOT_VISITED,
                true
        );
    }

    public static MapNodeResponse from(MissionNode node, List<UUID> connectedNodeIds) {
        return from(node, connectedNodeIds, NodeProgressStatus.NOT_VISITED, true);
    }

    public static MapNodeResponse from(
            MissionNode node,
            List<UUID> connectedNodeIds,
            NodeProgressStatus progressStatus,
            boolean unlocked
    ) {
        return new MapNodeResponse(
                node.getId(),
                node.getNodeKey(),
                node.getTitle(),
                node.getDescription(),
                node.getMapX(),
                node.getMapY(),
                node.isStartingNode(),
                connectedNodeIds,
                progressStatus != null ? progressStatus : NodeProgressStatus.NOT_VISITED,
                unlocked
        );
    }
}