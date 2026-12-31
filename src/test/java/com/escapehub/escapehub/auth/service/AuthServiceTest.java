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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuthServiceTest {

    private UserRepository userRepository;
    private AuthSessionRepository authSessionRepository;
    private PasswordEncoder passwordEncoder;
    private TokenService tokenService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        authSessionRepository = mock(AuthSessionRepository.class);
        passwordEncoder = new BCryptPasswordEncoder();
        tokenService = new TokenService(24);
        authService = new AuthService(
                userRepository,
                authSessionRepository,
                passwordEncoder,
                tokenService
        );
    }

    @Test
    void registerHashesPasswordNormalizesEmailAndStoresHashedToken() {
        when(userRepository.existsByUsernameIgnoreCase("detective_1")).thenReturn(false);
        when(userRepository.existsByEmailIgnoreCase("detective@example.com")).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setId(UUID.randomUUID());
            user.setCreatedAt(Instant.now());
            return user;
        });
        when(authSessionRepository.save(any(AuthSession.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        RegisterRequest request = new RegisterRequest(
                " detective_1 ",
                " Detective@Example.com ",
                "StrongPass123!",
                "Sherlock Holmes"
        );

        AuthResponse response = authService.register(request);

        assertNotNull(response.accessToken());
        assertEquals("Bearer", response.tokenType());
        assertNotNull(response.expiresAt());
        assertEquals("detective_1", response.user().username());
        assertEquals("detective@example.com", response.user().email());
        assertEquals("Sherlock Holmes", response.user().displayName());
        assertEquals(UserRole.PLAYER, response.user().role());

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(userCaptor.capture());
        User savedUser = userCaptor.getValue();
        assertNotEquals("StrongPass123!", savedUser.getPasswordHash());
        assertTrue(passwordEncoder.matches("StrongPass123!", savedUser.getPasswordHash()));

        ArgumentCaptor<AuthSession> sessionCaptor = ArgumentCaptor.forClass(AuthSession.class);
        verify(authSessionRepository).save(sessionCaptor.capture());
        AuthSession savedSession = sessionCaptor.getValue();
        assertNotEquals(response.accessToken(), savedSession.getTokenHash());
        assertEquals(tokenService.hashToken(response.accessToken()), savedSession.getTokenHash());
    }

    @Test
    void registerRejectsDuplicateUsername() {
        when(userRepository.existsByUsernameIgnoreCase("taken_user")).thenReturn(true);

        RegisterRequest request = new RegisterRequest(
                "taken_user",
                "new@example.com",
                "StrongPass123!",
                "Player One"
        );

        AuthException exception = assertThrows(
                AuthException.class,
                () -> authService.register(request)
        );

        assertEquals(AuthException.Reason.USERNAME_ALREADY_EXISTS, exception.getReason());
        verify(userRepository, never()).saveAndFlush(any());
        verifyNoInteractions(authSessionRepository);
    }

    @Test
    void registerRejectsDuplicateEmail() {
        when(userRepository.existsByUsernameIgnoreCase("fresh_user")).thenReturn(false);
        when(userRepository.existsByEmailIgnoreCase("taken@example.com")).thenReturn(true);

        RegisterRequest request = new RegisterRequest(
                "fresh_user",
                "TAKEN@example.com",
                "StrongPass123!",
                "Player One"
        );

        AuthException exception = assertThrows(
                AuthException.class,
                () -> authService.register(request)
        );

        assertEquals(AuthException.Reason.EMAIL_ALREADY_EXISTS, exception.getReason());
        verify(userRepository, never()).saveAndFlush(any());
        verifyNoInteractions(authSessionRepository);
    }

    @Test
    void loginWithValidCredentialsReturnsSessionToken() {
        User user = new User(
                "detective_1",
                "detective@example.com",
                passwordEncoder.encode("SecretPass123!"),
                "Detective One",
                UserRole.PLAYER
        );
        user.setId(UUID.randomUUID());
        user.setCreatedAt(Instant.now());

        when(userRepository.findByEmailIgnoreCase("detective@example.com"))
                .thenReturn(Optional.of(user));
        when(authSessionRepository.save(any(AuthSession.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        AuthResponse response = authService.login(
                new LoginRequest("detective@example.com", "SecretPass123!")
        );

        assertNotNull(response.accessToken());
        assertEquals(user.getId(), response.user().id());
        verify(authSessionRepository).save(any(AuthSession.class));
    }

    @Test
    void loginWithWrongPasswordThrowsInvalidCredentials() {
        User user = new User(
                "detective_1",
                "detective@example.com",
                passwordEncoder.encode("SecretPass123!"),
                "Detective One",
                UserRole.PLAYER
        );
        user.setId(UUID.randomUUID());

        when(userRepository.findByUsernameIgnoreCase("detective_1"))
                .thenReturn(Optional.of(user));

        AuthException exception = assertThrows(
                AuthException.class,
                () -> authService.login(new LoginRequest("detective_1", "WrongPass999!"))
        );

        assertEquals(AuthException.Reason.INVALID_CREDENTIALS, exception.getReason());
        verifyNoInteractions(authSessionRepository);
    }

    @Test
    void logoutRevokesActiveAuthSession() {
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        AuthSession session = new AuthSession(
                userId,
                tokenService.hashToken("sample-token"),
                Instant.now(),
                Instant.now().plusSeconds(3600)
        );
        session.setId(sessionId);

        when(authSessionRepository.findById(sessionId)).thenReturn(Optional.of(session));

        AuthenticatedUser principal = new AuthenticatedUser(
                userId,
                "detective_1",
                "detective@example.com",
                "Detective One",
                UserRole.PLAYER,
                sessionId
        );

        authService.logout(principal);

        assertNotNull(session.getRevokedAt());
        assertFalse(session.isActiveAt(Instant.now()));
        verify(authSessionRepository).save(session);
    }

    @Test
    void getCurrentUserReturnsUserProfile() {
        UUID userId = UUID.randomUUID();
        User user = new User(
                "detective_1",
                "detective@example.com",
                passwordEncoder.encode("SecretPass123!"),
                "Detective One",
                UserRole.PLAYER
        );
        user.setId(userId);
        user.setCreatedAt(Instant.now());

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        AuthenticatedUser principal = new AuthenticatedUser(
                userId,
                "detective_1",
                "detective@example.com",
                "Detective One",
                UserRole.PLAYER,
                UUID.randomUUID()
        );

        UserProfileResponse profile = authService.getCurrentUser(principal);

        assertEquals(userId, profile.id());
        assertEquals("detective_1", profile.username());
        assertEquals("detective@example.com", profile.email());
    }
}