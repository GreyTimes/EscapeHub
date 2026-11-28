# Wikidata API Integration

## Overview
EscapeHub integrates with the Wikidata MediaWiki API (`https://www.wikidata.org/w/api.php`) exclusively from the Backend to support external-data puzzles without exposing raw external API responses to the rest of the application.

## Architecture
* **`ExternalApiClientConfig`** (`integration/config/`): Shared HTTP client configuration providing connect/read timeouts and a `User-Agent` header for external APIs.
* **`WikidataClient`** (`integration/wikidata/client/`): Performs HTTP `GET` requests for `wbsearchentities` and `wbgetentities`, translating HTTP 4xx/5xx errors, timeouts, and invalid JSON into `WikidataIntegrationException`.
* **`WikidataService`** (`integration/wikidata/service/`): Orchestrates client calls, handles blank queries, empty results, and missing optional fields, and maps raw API responses into internal DTOs (`WikidataSearchResult`, `WikidataEntityDetails`).

## Configuration (`application.properties`)
```properties
escapehub.external-api.connect-timeout-ms=5000
escapehub.external-api.read-timeout-ms=5000
escapehub.external-api.user-agent=EscapeHub/1.0 https://github.com/GreyTimes/EscapeHub https://github.com/GreyTimes/EscapeHub
escapehub.external-api.wikidata.base-url=https://www.wikidata.org/w/api.php https://www.wikidata.org/w/api.php