package com.escapehub.escapehub.integration.wikidata.dto;

public record WikidataSearchResult(
        String id,
        String label,
        String description,
        String entityUrl
) {
}