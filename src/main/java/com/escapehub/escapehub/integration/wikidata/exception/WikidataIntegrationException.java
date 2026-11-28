package com.escapehub.escapehub.integration.wikidata.exception;

public class WikidataIntegrationException extends RuntimeException {

    public WikidataIntegrationException(String message) {
        super(message);
    }

    public WikidataIntegrationException(String message, Throwable cause) {
        super(message, cause);
    }
}