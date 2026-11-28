package com.escapehub.escapehub.integration.wikidata.dto;

public record WikidataEntityDetails(
        String id,
        String label,
        String description,
        String entityUrl
) {
}
