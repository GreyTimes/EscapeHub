package com.escapehub.escapehub.auth.security;

import com.escapehub.escapehub.user.entity.UserRole;

import java.util.UUID;

public record AuthenticatedUser(
        UUID userId,
        String username,
        String email,
        String displayName,
        UserRole role,
        UUID authSessionId
) {
}