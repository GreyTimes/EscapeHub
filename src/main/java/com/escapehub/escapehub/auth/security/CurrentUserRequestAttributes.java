package com.escapehub.escapehub.auth.security;

public final class CurrentUserRequestAttributes {

    public static final String CURRENT_USER_ID_ATTRIBUTE = "currentUserId";

    private CurrentUserRequestAttributes() {
        throw new UnsupportedOperationException("Utility class");
    }
}