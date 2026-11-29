package com.escapehub.escapehub.integration.openlibrary.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record OpenLibraryApiSearchResponse(
        Integer numFound,
        List<Doc> docs
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Doc(
            String key,
            String title,
            @JsonProperty("author_name") List<String> authorName,
            @JsonProperty("first_publish_year") Integer firstPublishYear,
            @JsonProperty("edition_count") Integer editionCount
    ) {
    }
}