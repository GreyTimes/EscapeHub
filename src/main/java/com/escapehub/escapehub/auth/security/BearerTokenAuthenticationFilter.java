
package com.escapehub.escapehub.auth.security;

import com.escapehub.escapehub.auth.entity.AuthSession;
import com.escapehub.escapehub.auth.repository.AuthSessionRepository;
import com.escapehub.escapehub.config.DevelopmentCurrentUserFilter;
import com.escapehub.escapehub.user.entity.User;
import com.escapehub.escapehub.user.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public class BearerTokenAuthenticationFilter extends OncePerRequestFilter {

    public static final String BEARER_PREFIX = "Bearer ";

    private final AuthSessionRepository authSessionRepository;
    private final UserRepository userRepository;
    private final TokenService tokenService;
    private final AuthCookieService authCookieService;

    public BearerTokenAuthenticationFilter(
            AuthSessionRepository authSessionRepository,
            UserRepository userRepository,
            TokenService tokenService,
            AuthCookieService authCookieService
    ) {
        this.authSessionRepository = authSessionRepository;
        this.userRepository = userRepository;
        this.tokenService = tokenService;
        this.authCookieService = authCookieService;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);

        String rawToken = null;

        if (authHeader != null && !authHeader.isBlank()) {

            if (authHeader.startsWith(BEARER_PREFIX)) {
                rawToken = authHeader.substring(BEARER_PREFIX.length()).trim();
            }

        } else {
            rawToken = authCookieService.readSessionToken(request);
        }

        if (rawToken != null && !rawToken.isBlank()) {
            authenticateToken(rawToken, request);
        }

        filterChain.doFilter(request, response);
    }

    private void authenticateToken(
            String rawToken,
            HttpServletRequest request
    ) {
        String tokenHash = tokenService.hashToken(rawToken);

        Optional<AuthSession> sessionOptional =
                authSessionRepository.findByTokenHash(tokenHash);

        if (sessionOptional.isEmpty()) {
            return;
        }

        AuthSession session = sessionOptional.get();

        if (!session.isActiveAt(Instant.now())) {
            return;
        }

        Optional<User> userOptional =
                userRepository.findById(session.getUserId());

        if (userOptional.isEmpty()) {
            return;
        }

        User user = userOptional.get();

        AuthenticatedUser principal = new AuthenticatedUser(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getDisplayName(),
                user.getRole(),
                session.getId()
        );

        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(
                        principal,
                        null,
                        List.of(
                                new SimpleGrantedAuthority(
                                        "ROLE_" + user.getRole().name()
                                )
                        )
                );

        SecurityContextHolder.getContext().setAuthentication(authentication);

        request.setAttribute(
                DevelopmentCurrentUserFilter.CURRENT_USER_ID_ATTRIBUTE,
                user.getId()
        );
    }
}
