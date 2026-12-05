
package com.escapehub.escapehub.auth.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

@Component
public class AuthCookieService {

    private final String cookieName;
    private final String cookiePath;
    private final String sameSite;
    private final boolean secure;

    public AuthCookieService(
            @Value("${app.auth.cookie.name:ESCAPEHUB_SESSION}") String cookieName,
            @Value("${app.auth.cookie.path:/api}") String cookiePath,
            @Value("${app.auth.cookie.same-site:Lax}") String sameSite,
            @Value("${app.auth.cookie.secure:true}") boolean secure
    ) {
        this.cookieName = cookieName;
        this.cookiePath = cookiePath;
        this.sameSite = sameSite;
        this.secure = secure;
    }

    public void writeSessionCookie(
            HttpServletResponse response,
            String rawToken,
            Instant expiresAt
    ) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new IllegalArgumentException("Session token is required.");
        }

        if (expiresAt == null) {
            throw new IllegalArgumentException("Session expiration is required.");
        }

        Duration maxAge = Duration.between(Instant.now(), expiresAt);

        if (maxAge.isNegative()) {
            maxAge = Duration.ZERO;
        }

        ResponseCookie cookie = createCookie(rawToken, maxAge);

        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    public void clearSessionCookie(HttpServletResponse response) {
        ResponseCookie cookie = createCookie("", Duration.ZERO);

        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    public String readSessionToken(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();

        if (cookies == null) {
            return null;
        }

        for (Cookie cookie : cookies) {
            if (cookieName.equals(cookie.getName())) {
                String value = cookie.getValue();

                return value == null || value.isBlank()
                        ? null
                        : value;
            }
        }

        return null;
    }

    public boolean hasSessionCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();

        if (cookies == null) {
            return false;
        }

        for (Cookie cookie : cookies) {
            if (cookieName.equals(cookie.getName())) {
                return true;
            }
        }

        return false;
    }

    private ResponseCookie createCookie(String value, Duration maxAge) {
        return ResponseCookie.from(cookieName, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite(sameSite)
                .path(cookiePath)
                .maxAge(maxAge)
                .build();
    }
}
