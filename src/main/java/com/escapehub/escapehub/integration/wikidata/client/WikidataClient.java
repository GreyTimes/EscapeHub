package com.escapehub.escapehub.integration.wikidata.client;

import com.escapehub.escapehub.integration.wikidata.dto.WikidataApiEntityResponse;
import com.escapehub.escapehub.integration.wikidata.dto.WikidataApiSearchResponse;
import com.escapehub.escapehub.integration.wikidata.exception.WikidataIntegrationException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
public class WikidataClient {

    private final RestClient restClient;

    public WikidataClient(@Qualifier("wikidataRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    public WikidataApiSearchResponse searchEntities(String query, String language, int limit) {
        try {
            WikidataApiSearchResponse response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .queryParam("action", "wbsearchentities")
                            .queryParam("search", query)
                            .queryParam("language", language)
                            .queryParam("limit", limit)
                            .queryParam("format", "json")
                            .build())
                    .retrieve()
                    .body(WikidataApiSearchResponse.class);

            if (response == null) {
                throw new WikidataIntegrationException("Empty response received from Wikidata search API.");
            }
            return response;
        } catch (RestClientResponseException ex) {
            throw new WikidataIntegrationException(
                    "Wikidata search API returned HTTP " + ex.getStatusCode().value(), ex);
        } catch (ResourceAccessException ex) {
            throw new WikidataIntegrationException("Wikidata search API request timed out or failed to connect.", ex);
        } catch (RestClientException ex) {
            throw new WikidataIntegrationException("Failed to parse Wikidata search API response.", ex);
        }
    }

    public WikidataApiEntityResponse getEntity(String entityId, String language) {
        try {
            WikidataApiEntityResponse response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .queryParam("action", "wbgetentities")
                            .queryParam("ids", entityId)
                            .queryParam("languages", language)
                            .queryParam("props", "labels|descriptions")
                            .queryParam("format", "json")
                            .build())
                    .retrieve()
                    .body(WikidataApiEntityResponse.class);

            if (response == null) {
                throw new WikidataIntegrationException("Empty response received from Wikidata entity API.");
            }
            return response;
        } catch (RestClientResponseException ex) {
            throw new WikidataIntegrationException(
                    "Wikidata entity API returned HTTP " + ex.getStatusCode().value(), ex);
        } catch (ResourceAccessException ex) {
            throw new WikidataIntegrationException("Wikidata entity API request timed out or failed to connect.", ex);
        } catch (RestClientException ex) {
            throw new WikidataIntegrationException("Failed to parse Wikidata entity API response.", ex);
        }
    }
}