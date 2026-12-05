package com.escapehub.escapehub.auth;

import com.escapehub.escapehub.auth.entity.AuthSession;
import com.escapehub.escapehub.auth.repository.AuthSessionRepository;
import com.escapehub.escapehub.auth.security.TokenService;
import com.escapehub.escapehub.config.DevelopmentCurrentUserFilter;
import com.escapehub.escapehub.user.entity.User;
import com.escapehub.escapehub.user.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class AuthSecurityIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AuthSessionRepository authSessionRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TokenService tokenService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
    }

    @Test
    void registerCreatesAccountHashesPasswordAndReturnsToken() throws Exception {
        String suffix = uniqueSuffix();
        String username = "user_" + suffix;
        String email = "user_" + suffix + "@example.com";
        String rawPassword = "MySecretPassword1!";

        String responseBody = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "email", email,
                                "password", rawPassword,
                                "displayName", "Player " + suffix
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresAt").isNotEmpty())
                .andExpect(jsonPath("$.user.username").value(username))
                .andExpect(jsonPath("$.user.email").value(email))
                .andExpect(jsonPath("$.user.role").value("PLAYER"))
                .andExpect(jsonPath("$.user.password").doesNotExist())
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist())
                .andReturn()
                .getResponse()
                .getContentAsString();

        String token = JsonPath.read(responseBody, "$.accessToken");
        UUID userId = UUID.fromString(JsonPath.read(responseBody, "$.user.id"));

        User storedUser = userRepository.findById(userId).orElseThrow();
        assertNotEquals(rawPassword, storedUser.getPasswordHash());
        assertTrue(passwordEncoder.matches(rawPassword, storedUser.getPasswordHash()));

        String expectedTokenHash = tokenService.hashToken(token);
        AuthSession storedSession = authSessionRepository.findByTokenHash(expectedTokenHash).orElseThrow();
        assertEquals(userId, storedSession.getUserId());
        assertNotEquals(token, storedSession.getTokenHash());
        assertNull(storedSession.getRevokedAt());
    }

    @Test
    void registerPreventsDuplicateUsernameAndEmail() throws Exception {
        String suffix = uniqueSuffix();
        String username = "dup_" + suffix;
        String email = "dup_" + suffix + "@example.com";

        registerUser(username, email, "StrongPass123!", "Original User");

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username.toUpperCase(),
                                "email", "other_" + suffix + "@example.com",
                                "password", "StrongPass123!",
                                "displayName", "Duplicate Username"
                        ))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").exists());

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "other_" + suffix,
                                "email", email.toUpperCase(),
                                "password", "StrongPass123!",
                                "displayName", "Duplicate Email"
                        ))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    void registerValidatesRequestFields() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "ab",
                                "email", "not-an-email",
                                "password", "short",
                                "displayName", "A"
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    void loginSupportsEmailAndUsernameAndRejectsInvalidCredentials() throws Exception {
        String suffix = uniqueSuffix();
        String username = "login_" + suffix;
        String email = "login_" + suffix + "@example.com";
        String password = "ValidPassword123!";

        RegisteredUser user = registerUser(username, email, password, "Login User");

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "identifier", email,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.user.id").value(user.id().toString()));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "identifier", username,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.user.id").value(user.id().toString()));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "identifier", email,
                                "password", "WrongPassword123!"
                        ))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").exists());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "identifier", "unknown_" + suffix + "@example.com",
                                "password", password
                        ))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    void publicEndpointsAllowAnonymousAccessWhileProtectedEndpointsRequireAuth() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/missions"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Authentication is required."));

        mockMvc.perform(get("/api/v1/sessions/active"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/teams")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Unauthorized Team\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token-value"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void authenticatedRequestsAccessMeAndProtectedEndpoints() throws Exception {
        String suffix = uniqueSuffix();
        RegisteredUser user = registerUser(
                "auth_" + suffix,
                "auth_" + suffix + "@example.com",
                "StrongPass123!",
                "Auth Player"
        );

        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(user.id().toString()))
                .andExpect(jsonPath("$.username").value("auth_" + suffix))
                .andExpect(jsonPath("$.displayName").value("Auth Player"));

        mockMvc.perform(get("/api/v1/sessions/active")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.token()))
                .andExpect(status().isNoContent());
    }

    @Test
    void logoutRevokesSessionAndRejectsSubsequentRequestsWithSameToken() throws Exception {
        String suffix = uniqueSuffix();
        RegisteredUser user = registerUser(
                "logout_" + suffix,
                "logout_" + suffix + "@example.com",
                "StrongPass123!",
                "Logout Player"
        );

        mockMvc.perform(post("/api/v1/auth/logout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.token()))
                .andExpect(status().isNoContent());

        AuthSession revokedSession = authSessionRepository
                .findByTokenHash(tokenService.hashToken(user.token()))
                .orElseThrow();
        assertNotNull(revokedSession.getRevokedAt());

        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.token()))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/sessions/active")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.token()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void preventsImpersonationViaDevHeaderOrClientSuppliedUserId() throws Exception {
        String suffixA = uniqueSuffix();
        String suffixB = uniqueSuffix();

        RegisteredUser userA = registerUser(
                "alice_" + suffixA,
                "alice_" + suffixA + "@example.com",
                "StrongPass123!",
                "Alice"
        );
        RegisteredUser userB = registerUser(
                "bob_" + suffixB,
                "bob_" + suffixB + "@example.com",
                "StrongPass123!",
                "Bob"
        );

        // X-Dev-User-Id must not authenticate requests outside the dev profile.
        mockMvc.perform(get("/api/v1/sessions/active")
                        .header(DevelopmentCurrentUserFilter.HEADER_NAME, userB.id().toString()))
                .andExpect(status().isUnauthorized());

        // Sending another user's ID in headers or query params must not override the authenticated principal.
        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userA.token())
                        .header(DevelopmentCurrentUserFilter.HEADER_NAME, userB.id().toString())
                        .queryParam("userId", userB.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(userA.id().toString()));

        mockMvc.perform(post("/api/v1/teams")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userA.token())
                        .header(DevelopmentCurrentUserFilter.HEADER_NAME, userB.id().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Team Alice " + suffixA
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.leaderUserId").value(userA.id().toString()));
    }

    private RegisteredUser registerUser(
            String username,
            String email,
            String password,
            String displayName
    ) throws Exception {
        String body = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "email", email,
                                "password", password,
                                "displayName", displayName
                        ))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return new RegisteredUser(
                UUID.fromString(JsonPath.read(body, "$.user.id")),
                JsonPath.read(body, "$.accessToken")
        );
    }

    private String uniqueSuffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private record RegisteredUser(UUID id, String token) {
    }
}