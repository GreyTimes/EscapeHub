package com.escapehub.escapehub.auth.controller;

import com.escapehub.escapehub.auth.dto.AuthCookieResponse;
import com.escapehub.escapehub.auth.dto.AuthResponse;
import com.escapehub.escapehub.auth.dto.LoginRequest;
import com.escapehub.escapehub.auth.dto.RegisterRequest;
import com.escapehub.escapehub.auth.dto.UserProfileResponse;
import com.escapehub.escapehub.auth.security.AuthCookieService;
import com.escapehub.escapehub.auth.security.AuthenticatedUser;
import com.escapehub.escapehub.auth.service.AuthService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final AuthCookieService authCookieService;

    public AuthController(
            AuthService authService,
            AuthCookieService authCookieService
    ) {
        this.authService = authService;
        this.authCookieService = authCookieService;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthCookieResponse register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletResponse response
    ) {
        AuthResponse authResponse = authService.register(request);

        return createCookieResponse(authResponse, response);
    }

    @PostMapping("/login")
    public AuthCookieResponse login(
            @Valid @RequestBody LoginRequest request,
            HttpServletResponse response
    ) {
        AuthResponse authResponse = authService.login(request);

        return createCookieResponse(authResponse, response);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            HttpServletResponse response
    ) {
        authService.logout(authenticatedUser);
        authCookieService.clearSessionCookie(response);
    }

    @GetMapping("/me")
    public UserProfileResponse getCurrentUser(
            @AuthenticationPrincipal AuthenticatedUser authenticatedUser
    ) {
        return authService.getCurrentUser(authenticatedUser);
    }

    private AuthCookieResponse createCookieResponse(
            AuthResponse authResponse,
            HttpServletResponse response
    ) {
        authCookieService.writeSessionCookie(
                response,
                authResponse.accessToken(),
                authResponse.expiresAt()
        );

        return new AuthCookieResponse(
                authResponse.expiresAt(),
                authResponse.user()
        );
    }
}
