
package com.escapehub.escapehub.puzzle.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PuzzleSearchRequest(

        @NotBlank(message = "query is required")
        @Size(max = 255, message = "query must be at most 255 characters")
        String query

) {
}
