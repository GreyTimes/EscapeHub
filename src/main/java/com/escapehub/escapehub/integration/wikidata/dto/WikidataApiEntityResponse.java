package com.escapehub.escapehub.integration.wikidata.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
public record WikidataApiEntityResponse(
        Map<String, EntityItem> entities
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record EntityItem(
            String id,
            String missing,
            Map<String, LanguageValue> labels,
            Map<String, LanguageValue> descriptions
    ) {
        public boolean isMissing() {
            return missing != null;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record LanguageValue(
            String language,
            String value
    ) {
    }
}