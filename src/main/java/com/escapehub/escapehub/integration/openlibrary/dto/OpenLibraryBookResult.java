package com.escapehub.escapehub.integration.openlibrary.dto;

import java.util.List;

public record OpenLibraryBookResult(
        String workKey,
        String title,
        List<String> authors,
        Integer firstPublishYear,
        Integer editionCount
) {
}