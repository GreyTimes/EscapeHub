package com.escapehub.escapehub.auth.service;

import com.escapehub.escapehub.auth.dto.AuthResponse;
import com.escapehub.escapehub.auth.dto.LoginRequest;
import com.escapehub.escapehub.auth.dto.RegisterRequest;
import com.escapehub.escapehub.auth.dto.UserProfileResponse;
import com.escapehub.escapehub.auth.entity.AuthSession;
import com.escapehub.escapehub.auth.repository.AuthSessionRepository;
import com.escapehub.escapehub.auth.security.AuthenticatedUser;
import com.escapehub.escapehub.auth.security.TokenService;
import com.escapehub.escapehub.user.entity.User;
import com.escapehub.escapehub.user.entity.UserRole;
import com.escapehub.escapehub.user.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final AuthSessionRepository authSessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;

    public AuthService(
            UserRepository userRepository,
            AuthSessionRepository authSessionRepository,
            PasswordEncoder passwordEncoder,
            TokenService tokenService
    ) {
        this.userRepository = userRepository;
        this.authSessionRepository = authSessionRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String username = request.username().trim();
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        String displayName = request.displayName().trim();

        if (userRepository.existsByUsernameIgnoreCase(username)) {
            throw new AuthException(
                    AuthException.Reason.USERNAME_ALREADY_EXISTS,
                    "An account with this username already exists."
            );
        }

        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new AuthException(
                    AuthException.Reason.EMAIL_ALREADY_EXISTS,
                    "An account with this email already exists."
            );
        }

        String passwordHash = passwordEncoder.encode(request.password());
        User user = new User(username, email, passwordHash, displayName, UserRole.PLAYER);

        try {
            user = userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException exception) {
            throw new AuthException(
                    AuthException.Reason.DUPLICATE_ACCOUNT,
                    "An account with this username or email already exists."
            );
        }

        return createSessionResponse(user);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        String identifier = request.identifier().trim();

        Optional<User> userOptional = identifier.contains("@")
                ? userRepository.findByEmailIgnoreCase(identifier.toLowerCase(Locale.ROOT))
                : userRepository.findByUsernameIgnoreCase(identifier);

        if (userOptional.isEmpty()) {
            userOptional = userRepository.findByEmailIgnoreCase(identifier.toLowerCase(Locale.ROOT));
        }

        User user = userOptional.orElseThrow(() -> new AuthException(
                AuthException.Reason.INVALID_CREDENTIALS,
                "Invalid username/email or password."
        ));

        if (user.getPasswordHash() == null
                || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new AuthException(
                    AuthException.Reason.INVALID_CREDENTIALS,
                    "Invalid username/email or password."
            );
        }

        return createSessionResponse(user);
    }

    @Transactional
    public void logout(AuthenticatedUser authenticatedUser) {
        if (authenticatedUser == null) {
            throw new AuthException(
                    AuthException.Reason.UNAUTHENTICATED,
                    "Authentication is required."
            );
        }

        if (authenticatedUser.authSessionId() == null) {
            return;
        }

        authSessionRepository.findById(authenticatedUser.authSessionId())
                .ifPresent(session -> {
                    session.revoke(Instant.now());
                    authSessionRepository.save(session);
                });
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getCurrentUser(AuthenticatedUser authenticatedUser) {
        if (authenticatedUser == null || authenticatedUser.userId() == null) {
            throw new AuthException(
                    AuthException.Reason.UNAUTHENTICATED,
                    "Authentication is required."
            );
        }

        User user = userRepository.findById(authenticatedUser.userId())
                .orElseThrow(() -> new AuthException(
                        AuthException.Reason.UNAUTHENTICATED,
                        "Authenticated user not found."
                ));

        return UserProfileResponse.from(user);
    }

    private AuthResponse createSessionResponse(User user) {
        Instant now = Instant.now();
        Instant expiresAt = tokenService.calculateExpiration(now);
        String rawToken = tokenService.generateRawToken();
        String tokenHash = tokenService.hashToken(rawToken);

        AuthSession session = new AuthSession(user.getId(), tokenHash, now, expiresAt);
        authSessionRepository.save(session);

        return AuthResponse.bearer(rawToken, expiresAt, UserProfileResponse.from(user));
    }
}