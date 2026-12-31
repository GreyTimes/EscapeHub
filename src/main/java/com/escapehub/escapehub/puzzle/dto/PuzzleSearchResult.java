
package com.escapehub.escapehub.puzzle.dto;

import com.escapehub.escapehub.integration.openlibrary.dto.OpenLibraryBookResult;
import com.escapehub.escapehub.integration.wikidata.dto.WikidataSearchResult;

import java.util.List;

public record PuzzleSearchResult(
        String id,
        String title,
        String description,
        String url,
        List<String> authors,
        Integer firstPublishYear,
        Integer editionCount
) {

    public static PuzzleSearchResult fromWikidata(
            WikidataSearchResult result
    ) {
        return new PuzzleSearchResult(
                result.id(),
                result.label(),
                result.description(),
                result.entityUrl(),
                List.of(),
                null,
                null
        );
    }

    public static PuzzleSearchResult fromOpenLibrary(
            OpenLibraryBookResult result
    ) {
        return new PuzzleSearchResult(
                result.workKey(),
                result.title(),
                null,
                resolveOpenLibraryUrl(result.workKey()),
                result.authors() == null
                        ? List.of()
                        : List.copyOf(result.authors()),
                result.firstPublishYear(),
                result.editionCount()
        );
    }

    private static String resolveOpenLibraryUrl(String workKey) {
        if (workKey == null || workKey.isBlank()) {
            return null;
        }

        return "https://openlibrary.org"
                + (workKey.startsWith("/")
                ? workKey
                : "/works/" + workKey);
    }
}
