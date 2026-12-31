package com.escapehub.escapehub.mission.resolution.model;

import com.escapehub.escapehub.mission.session.entity.SessionMode;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public record ResolvedMissionPlan(
        UUID missionVersionId,
        SessionMode mode,
        List<ResolvedPuzzleEntry> puzzles,
        Set<UUID> blockedNodeIds
) {
    public ResolvedMissionPlan {
        puzzles = puzzles == null ? List.of() : List.copyOf(puzzles);
        blockedNodeIds = blockedNodeIds == null ? Set.of() : Set.copyOf(blockedNodeIds);
    }

    public record ResolvedPuzzleEntry(
            UUID puzzleId,
            UUID nodeId,
            String puzzleKey,
            UUID replacesPuzzleId,
            String replacesPuzzleKey,
            boolean effectiveFinalPuzzle,
            Set<String> requiredEvidenceKeys
    ) {
        public ResolvedPuzzleEntry {
            requiredEvidenceKeys = requiredEvidenceKeys == null
                    ? Set.of()
                    : Set.copyOf(requiredEvidenceKeys);
        }
    }
}