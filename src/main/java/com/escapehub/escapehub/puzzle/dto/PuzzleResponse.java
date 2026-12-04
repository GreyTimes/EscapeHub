
package com.escapehub.escapehub.puzzle.dto;

import com.escapehub.escapehub.puzzle.entity.Puzzle;
import com.escapehub.escapehub.puzzle.entity.PuzzleType;
import com.escapehub.escapehub.puzzle.entity.SessionPuzzleProgress;

import java.util.UUID;

public record PuzzleResponse(
        UUID id,
        UUID nodeId,
        String question,
        boolean finalPuzzle,
        boolean solved,
        int attemptsUsed,
        PuzzleType type,
        String externalSource,
        String externalQuery
) {

    public static PuzzleResponse from(
            Puzzle puzzle,
            SessionPuzzleProgress progress
    ) {
        boolean isExternalData =
                puzzle.getType() == PuzzleType.EXTERNAL_DATA;

        return new PuzzleResponse(
                puzzle.getId(),
                puzzle.getNodeId(),
                puzzle.getQuestion(),
                puzzle.isFinalPuzzle(),
                progress != null && progress.isSolved(),
                progress != null ? progress.getAttemptsUsed() : 0,
                puzzle.getType(),
                isExternalData ? puzzle.getExternalSource() : null,
                isExternalData ? puzzle.getExternalQuery() : null
        );
    }
}
