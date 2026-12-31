package com.escapehub.escapehub.auth.service;

public class AuthException extends RuntimeException {

    public enum Reason {
        USERNAME_ALREADY_EXISTS,
        EMAIL_ALREADY_EXISTS,
        DUPLICATE_ACCOUNT,
        INVALID_CREDENTIALS,
        UNAUTHENTICATED
    }

    private final Reason reason;

    public AuthException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}