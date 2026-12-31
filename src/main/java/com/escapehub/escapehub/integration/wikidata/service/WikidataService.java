package com.escapehub.escapehub.integration.wikidata.service;

import com.escapehub.escapehub.integration.wikidata.client.WikidataClient;
import com.escapehub.escapehub.integration.wikidata.dto.WikidataApiEntityResponse;
import com.escapehub.escapehub.integration.wikidata.dto.WikidataApiSearchResponse;
import com.escapehub.escapehub.integration.wikidata.dto.WikidataEntityDetails;
import com.escapehub.escapehub.integration.wikidata.dto.WikidataSearchResult;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class WikidataService {

    private static final String DEFAULT_LANGUAGE = "en";
    private static final int DEFAULT_LIMIT = 10;
    private static final String ENTITY_URL_PREFIX = "https://www.wikidata.org/wiki/";

    private final WikidataClient wikidataClient;

    public WikidataService(WikidataClient wikidataClient) {
        this.wikidataClient = wikidataClient;
    }

    public List<WikidataSearchResult> searchEntities(String query) {
        return searchEntities(query, DEFAULT_LANGUAGE, DEFAULT_LIMIT);
    }

    public List<WikidataSearchResult> searchEntities(String query, String language, int limit) {
        if (query == null || query.isBlank()) {
            return Collections.emptyList();
        }

        String resolvedLanguage = (language == null || language.isBlank()) ? DEFAULT_LANGUAGE : language;
        int resolvedLimit = limit > 0 ? limit : DEFAULT_LIMIT;

        WikidataApiSearchResponse response = wikidataClient.searchEntities(query.trim(), resolvedLanguage, resolvedLimit);
        if (response.search() == null || response.search().isEmpty()) {
            return Collections.emptyList();
        }

        return response.search().stream()
                .filter(item -> item != null && item.id() != null && !item.id().isBlank())
                .map(this::toSearchResult)
                .toList();
    }

    public Optional<WikidataEntityDetails> getEntityDetails(String entityId) {
        return getEntityDetails(entityId, DEFAULT_LANGUAGE);
    }

    public Optional<WikidataEntityDetails> getEntityDetails(String entityId, String language) {
        if (entityId == null || entityId.isBlank()) {
            return Optional.empty();
        }

        String normalizedId = entityId.trim();
        String resolvedLanguage = (language == null || language.isBlank()) ? DEFAULT_LANGUAGE : language;

        WikidataApiEntityResponse response = wikidataClient.getEntity(normalizedId, resolvedLanguage);
        if (response.entities() == null || response.entities().isEmpty()) {
            return Optional.empty();
        }

        WikidataApiEntityResponse.EntityItem item = response.entities().get(normalizedId);
        if (item == null || item.isMissing()) {
            return Optional.empty();
        }

        String id = (item.id() != null && !item.id().isBlank()) ? item.id() : normalizedId;
        String label = extractLanguageValue(item.labels(), resolvedLanguage);
        String description = extractLanguageValue(item.descriptions(), resolvedLanguage);
        String entityUrl = ENTITY_URL_PREFIX + id;

        return Optional.of(new WikidataEntityDetails(id, label, description, entityUrl));
    }

    private WikidataSearchResult toSearchResult(WikidataApiSearchResponse.SearchItem item) {
        String entityUrl = resolveEntityUrl(item.id(), item.concepturi(), item.url());
        return new WikidataSearchResult(
                item.id(),
                item.label(),
                item.description(),
                entityUrl
        );
    }

    private String resolveEntityUrl(String id, String conceptUri, String rawUrl) {
        if (conceptUri != null && !conceptUri.isBlank()) {
            return conceptUri;
        }
        if (rawUrl != null && !rawUrl.isBlank()) {
            return rawUrl.startsWith("//") ? "https:" + rawUrl : rawUrl;
        }
        return ENTITY_URL_PREFIX + id;
    }

    private String extractLanguageValue(
            Map<String, WikidataApiEntityResponse.LanguageValue> values,
            String language
    ) {
        if (values == null || values.isEmpty()) {
            return null;
        }
        WikidataApiEntityResponse.LanguageValue exactMatch = values.get(language);
        if (exactMatch != null && exactMatch.value() != null) {
            return exactMatch.value();
        }
        return values.values().stream()
                .filter(v -> v != null && v.value() != null)
                .map(WikidataApiEntityResponse.LanguageValue::value)
                .findFirst()
                .orElse(null);
    }
}