package com.escapehub.escapehub.config;

import com.escapehub.escapehub.auth.security.AuthCookieService;
import com.escapehub.escapehub.auth.security.AuthenticatedUser;
import com.escapehub.escapehub.user.entity.UserRole;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

@Component
@Profile("dev")
public class DevelopmentCurrentUserFilter extends OncePerRequestFilter {

    public static final String HEADER_NAME = "X-Dev-User-Id";

    public static final String CURRENT_USER_ID_ATTRIBUTE = "currentUserId";

    private final AuthCookieService authCookieService;

    public DevelopmentCurrentUserFilter(
            AuthCookieService authCookieService
    ) {
        this.authCookieService = authCookieService;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);

        boolean hasBearerAttempt =
                authHeader != null && !authHeader.isBlank();

        boolean hasRealSession =
                request.getAttribute(CURRENT_USER_ID_ATTRIBUTE) != null
                        || authCookieService.hasSessionCookie(request);

        if (hasBearerAttempt || hasRealSession) {
            filterChain.doFilter(request, response);
            return;
        }

        String userIdHeader = request.getHeader(HEADER_NAME);

        if (userIdHeader != null) {
            try {
                UUID userId = UUID.fromString(userIdHeader);

                request.setAttribute(
                        CURRENT_USER_ID_ATTRIBUTE,
                        userId
                );

                AuthenticatedUser devPrincipal = new AuthenticatedUser(
                        userId,
                        null,
                        null,
                        "Development User",
                        UserRole.PLAYER,
                        null
                );

                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(
                                devPrincipal,
                                null,
                                List.of(
                                        new SimpleGrantedAuthority(
                                                "ROLE_" + UserRole.PLAYER.name()
                                        )
                                )
                        );

                SecurityContextHolder.getContext()
                        .setAuthentication(authentication);

            } catch (IllegalArgumentException exception) {

                response.sendError(
                        HttpServletResponse.SC_BAD_REQUEST,
                        HEADER_NAME + " must contain a valid UUID."
                );

                return;
            }
        }

        filterChain.doFilter(request, response);
    }
}