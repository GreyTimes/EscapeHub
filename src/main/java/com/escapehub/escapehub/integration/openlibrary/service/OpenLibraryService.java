package com.escapehub.escapehub.integration.openlibrary.service;

import com.escapehub.escapehub.integration.openlibrary.client.OpenLibraryClient;
import com.escapehub.escapehub.integration.openlibrary.dto.OpenLibraryApiSearchResponse;
import com.escapehub.escapehub.integration.openlibrary.dto.OpenLibraryBookResult;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

@Service
public class OpenLibraryService {

    private static final int DEFAULT_LIMIT = 5;

    private final OpenLibraryClient openLibraryClient;

    public OpenLibraryService(OpenLibraryClient openLibraryClient) {
        this.openLibraryClient = openLibraryClient;
    }

    public List<OpenLibraryBookResult> searchBooks(String query) {
        return searchBooks(query, DEFAULT_LIMIT);
    }

    public List<OpenLibraryBookResult> searchBooks(String query, int limit) {
        if (query == null || query.isBlank()) {
            return Collections.emptyList();
        }

        int effectiveLimit = limit > 0 ? limit : DEFAULT_LIMIT;
        OpenLibraryApiSearchResponse response = openLibraryClient.searchBooks(query.trim(), effectiveLimit);

        if (response.docs() == null || response.docs().isEmpty()) {
            return Collections.emptyList();
        }

        return response.docs().stream()
                .filter(Objects::nonNull)
                .map(this::toBookResult)
                .toList();
    }

    private OpenLibraryBookResult toBookResult(OpenLibraryApiSearchResponse.Doc doc) {
        List<String> authors = doc.authorName() == null
                ? Collections.emptyList()
                : doc.authorName().stream()
                  .filter(Objects::nonNull)
                  .filter(name -> !name.isBlank())
                  .toList();

        return new OpenLibraryBookResult(
                doc.key(),
                doc.title(),
                authors,
                doc.firstPublishYear(),
                doc.editionCount()
        );
    }
}