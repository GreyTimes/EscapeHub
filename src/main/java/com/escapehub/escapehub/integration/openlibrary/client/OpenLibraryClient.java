package com.escapehub.escapehub.integration.openlibrary.client;

import com.escapehub.escapehub.integration.openlibrary.dto.OpenLibraryApiSearchResponse;
import com.escapehub.escapehub.integration.openlibrary.exception.OpenLibraryIntegrationException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
public class OpenLibraryClient {

    private static final String SEARCH_FIELDS = "key,title,author_name,first_publish_year,edition_count";

    private final RestClient restClient;

    public OpenLibraryClient(@Qualifier("openLibraryRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    public OpenLibraryApiSearchResponse searchBooks(String query, int limit) {
        try {
            OpenLibraryApiSearchResponse response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/search.json")
                            .queryParam("q", query)
                            .queryParam("fields", SEARCH_FIELDS)
                            .queryParam("limit", limit)
                            .build())
                    .retrieve()
                    .body(OpenLibraryApiSearchResponse.class);

            if (response == null) {
                throw new OpenLibraryIntegrationException("Open Library returned an empty response body.");
            }
            return response;
        } catch (RestClientResponseException ex) {
            throw new OpenLibraryIntegrationException(
                    "Open Library API returned HTTP " + ex.getStatusCode().value() + " during book search.", ex);
        } catch (ResourceAccessException ex) {
            throw new OpenLibraryIntegrationException(
                    "Open Library API request timed out or failed to connect.", ex);
        } catch (RestClientException ex) {
            throw new OpenLibraryIntegrationException(
                    "Failed to parse Open Library API response.", ex);
        }
    }
}