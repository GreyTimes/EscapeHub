
package com.escapehub.escapehub.puzzle.service;

import com.escapehub.escapehub.integration.openlibrary.exception.OpenLibraryIntegrationException;
import com.escapehub.escapehub.integration.openlibrary.service.OpenLibraryService;
import com.escapehub.escapehub.integration.wikidata.exception.WikidataIntegrationException;
import com.escapehub.escapehub.integration.wikidata.service.WikidataService;
import com.escapehub.escapehub.puzzle.dto.PuzzleSearchResult;
import com.escapehub.escapehub.puzzle.handler.ExternalDataPuzzleConfiguration.ExternalSource;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Component
public class ExternalPuzzleSearchDelegate {

    private final WikidataService wikidataService;
    private final OpenLibraryService openLibraryService;

    public ExternalPuzzleSearchDelegate(
            WikidataService wikidataService,
            OpenLibraryService openLibraryService
    ) {
        this.wikidataService = wikidataService;
        this.openLibraryService = openLibraryService;
    }

    public List<PuzzleSearchResult> search(
            ExternalSource source,
            String query
    ) {
        try {
            return switch (source) {

                case WIKIDATA ->
                        wikidataService.searchEntities(query)
                                .stream()
                                .map(PuzzleSearchResult::fromWikidata)
                                .toList();

                case OPEN_LIBRARY ->
                        openLibraryService.searchBooks(query)
                                .stream()
                                .map(PuzzleSearchResult::fromOpenLibrary)
                                .toList();
            };

        } catch (
                WikidataIntegrationException |
                OpenLibraryIntegrationException exception
        ) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "External data search is currently unavailable. Please try again.",
                    exception
            );
        }
    }
}
