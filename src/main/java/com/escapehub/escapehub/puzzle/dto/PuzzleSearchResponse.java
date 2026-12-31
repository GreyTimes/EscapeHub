
package com.escapehub.escapehub.puzzle.dto;

import com.escapehub.escapehub.puzzle.handler.ExternalDataPuzzleConfiguration.ExternalSource;

import java.util.List;
import java.util.UUID;

public record PuzzleSearchResponse(
        UUID puzzleId,
        ExternalSource source,
        String query,
        List<PuzzleSearchResult> results
) {

    public PuzzleSearchResponse {
        results = results == null
                ? List.of()
                : List.copyOf(results);
    }
}
