# Open Library API Integration

## Overview
The Backend integrates with the Open Library Search API (`GET https://openlibrary.org/search.json`) to search books and retrieve basic bibliographic metadata for future puzzle handlers. No public EscapeHub endpoints are exposed.

## Architecture
- **`ExternalApiClientConfig`**: Reuses the shared `ClientHttpRequestFactory` (connect/read timeouts) and `User-Agent` header to provide the `openLibraryRestClient` bean.
- **`OpenLibraryClient`**: Performs HTTP `GET /search.json` requests with `q`, `fields` (`key,title,author_name,first_publish_year,edition_count`), and `limit` query parameters. Wraps HTTP 4xx/5xx, timeouts, and JSON parsing errors into `OpenLibraryIntegrationException`.
- **`OpenLibraryService`**: Handles blank queries, empty result sets, and missing optional fields, mapping raw API responses (`OpenLibraryApiSearchResponse`) into normalized internal DTOs (`OpenLibraryBookResult`).

## Configuration (`application.properties`)
```properties
escapehub.external-api.open-library.base-url=[https://openlibrary.org](https://openlibrary.org)