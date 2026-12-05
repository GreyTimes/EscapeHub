package com.escapehub.escapehub.auth.dto;

import java.time.Instant;

public record AuthCookieResponse(
        Instant expiresAt,
        UserProfileResponse user
) {
}
