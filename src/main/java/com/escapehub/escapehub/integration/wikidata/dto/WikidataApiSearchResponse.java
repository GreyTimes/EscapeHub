package com.escapehub.escapehub.integration.wikidata.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record WikidataApiSearchResponse(
        List<SearchItem> search
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SearchItem(
            String id,
            String label,
            String description,
            String concepturi,
            String url
    ) {
    }
}
