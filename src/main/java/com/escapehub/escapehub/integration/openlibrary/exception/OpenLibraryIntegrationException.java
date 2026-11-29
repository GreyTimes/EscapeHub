package com.escapehub.escapehub.integration.openlibrary.exception;

public class OpenLibraryIntegrationException extends RuntimeException {

    public OpenLibraryIntegrationException(String message) {
        super(message);
    }

    public OpenLibraryIntegrationException(String message, Throwable cause) {
        super(message, cause);
    }
}