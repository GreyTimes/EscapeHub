package com.escapehub.escapehub.auth;

import com.escapehub.escapehub.config.DevelopmentCurrentUserFilter;
import com.escapehub.escapehub.config.DevelopmentDataInitializer;
import com.escapehub.escapehub.user.entity.User;
import com.escapehub.escapehub.user.entity.UserRole;
import com.escapehub.escapehub.user.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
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
@ActiveProfiles({"dev", "test"})
class DevProfileAuthenticationIntegrationTest {

    private static final String SESSION_COOKIE = "ESCAPEHUB_SESSION";
    private static final String CSRF_COOKIE = "XSRF-TOKEN";
    private static final String CSRF_HEADER = "X-XSRF-TOKEN";

    @MockitoBean
    private DevelopmentDataInitializer developmentDataInitializer;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ObjectMapper objectMapper;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
    }

    @Test
    void devHeaderAuthenticatesUserInDevProfile() throws Exception {
        User devUser = userRepository.saveAndFlush(
                new User("Dev Player", UserRole.PLAYER)
        );

        mockMvc.perform(get("/api/v1/sessions/active")
                        .header(
                                DevelopmentCurrentUserFilter.HEADER_NAME,
                                devUser.getId().toString()
                        ))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/auth/me")
                        .header(
                                DevelopmentCurrentUserFilter.HEADER_NAME,
                                devUser.getId().toString()
                        ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(devUser.getId().toString()))
                .andExpect(jsonPath("$.displayName").value("Dev Player"));
    }

    @Test
    void cookieAuthenticationTakesPrecedenceOverDevHeaderInDevProfile() throws Exception {
        RegisteredUser registeredUser = registerUser(
                "dev_cookie_" + uniqueSuffix(),
                "dev_cookie_" + uniqueSuffix() + "@example.com",
                "StrongPass123!",
                "Authenticated User"
        );

        UUID spoofedUserId = UUID.randomUUID();

        mockMvc.perform(get("/api/v1/auth/me")
                        .cookie(new Cookie(
                                SESSION_COOKIE,
                                registeredUser.token()
                        ))
                        .header(
                                DevelopmentCurrentUserFilter.HEADER_NAME,
                                spoofedUserId.toString()
                        ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(registeredUser.id().toString()))
                .andExpect(jsonPath("$.displayName").value("Authenticated User"));
    }

    @Test
    void bearerTokenStillTakesPrecedenceOverDevHeaderInDevProfile() throws Exception {
        RegisteredUser registeredUser = registerUser(
                "dev_bearer_" + uniqueSuffix(),
                "dev_bearer_" + uniqueSuffix() + "@example.com",
                "StrongPass123!",
                "Bearer Authenticated User"
        );

        UUID spoofedUserId = UUID.randomUUID();

        mockMvc.perform(get("/api/v1/auth/me")
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer " + registeredUser.token()
                        )
                        .header(
                                DevelopmentCurrentUserFilter.HEADER_NAME,
                                spoofedUserId.toString()
                        ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(registeredUser.id().toString()));
    }

    @Test
    void invalidAuthenticationCookieDoesNotFallbackToDevHeader() throws Exception {
        User devUser = userRepository.saveAndFlush(
                new User("Development Player", UserRole.PLAYER)
        );

        mockMvc.perform(get("/api/v1/sessions/active")
                        .cookie(new Cookie(
                                SESSION_COOKIE,
                                "invalid-session-token"
                        ))
                        .header(
                                DevelopmentCurrentUserFilter.HEADER_NAME,
                                devUser.getId().toString()
                        ))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidDevHeaderReturnsBadRequestInDevProfile() throws Exception {
        mockMvc.perform(get("/api/v1/sessions/active")
                        .header(
                                DevelopmentCurrentUserFilter.HEADER_NAME,
                                "not-a-uuid"
                        ))
                .andExpect(status().isBadRequest());
    }

    private RegisteredUser registerUser(
            String username,
            String email,
            String password,
            String displayName
    ) throws Exception {

        MvcResult result = mockMvc.perform(withCsrf(
                        post("/api/v1/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(Map.of(
                                        "username", username,
                                        "email", email,
                                        "password", password,
                                        "displayName", displayName
                                )))
                ))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();

        return new RegisteredUser(
                UUID.fromString(JsonPath.read(responseBody, "$.user.id")),
                readCookieValue(
                        result.getResponse(),
                        SESSION_COOKIE
                )
        );
    }

    private MockHttpServletRequestBuilder withCsrf(
            MockHttpServletRequestBuilder request
    ) throws Exception {

        MvcResult result = mockMvc.perform(get("/api/v1/csrf"))
                .andExpect(status().isOk())
                .andReturn();

        String csrfToken = readCookieValue(
                result.getResponse(),
                CSRF_COOKIE
        );

        return request
                .cookie(new Cookie(CSRF_COOKIE, csrfToken))
                .header(CSRF_HEADER, csrfToken);
    }

    private String readCookieValue(
            MockHttpServletResponse response,
            String cookieName
    ) {

        return response.getHeaders(HttpHeaders.SET_COOKIE)
                .stream()
                .map(header -> header.split(";", 2)[0])
                .filter(pair -> pair.startsWith(cookieName + "="))
                .map(pair -> pair.substring(cookieName.length() + 1))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "Expected cookie '" + cookieName + "' was not issued."
                ));
    }

    private String uniqueSuffix() {
        return UUID.randomUUID()
                .toString()
                .replace("-", "")
                .substring(0, 8);
    }

    private record RegisteredUser(UUID id, String token) {
    }
}