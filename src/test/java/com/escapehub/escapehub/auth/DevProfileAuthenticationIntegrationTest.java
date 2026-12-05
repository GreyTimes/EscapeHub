package com.escapehub.escapehub.auth;

import com.escapehub.escapehub.config.DevelopmentCurrentUserFilter;
import com.escapehub.escapehub.config.DevelopmentDataInitializer;
import com.escapehub.escapehub.user.entity.User;
import com.escapehub.escapehub.user.entity.UserRole;
import com.escapehub.escapehub.user.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles({"dev", "test"})
class DevProfileAuthenticationIntegrationTest {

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
        User devUser = userRepository.saveAndFlush(new User("Dev Player", UserRole.PLAYER));

        mockMvc.perform(get("/api/v1/sessions/active")
                        .header(DevelopmentCurrentUserFilter.HEADER_NAME, devUser.getId().toString()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/auth/me")
                        .header(DevelopmentCurrentUserFilter.HEADER_NAME, devUser.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(devUser.getId().toString()))
                .andExpect(jsonPath("$.displayName").value("Dev Player"));
    }

    @Test
    void bearerTokenTakesPrecedenceOverDevHeaderInDevProfile() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String body = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "dev_auth_" + suffix,
                                "email", "dev_auth_" + suffix + "@example.com",
                                "password", "StrongPass123!",
                                "displayName", "Authenticated User"
                        ))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        String token = JsonPath.read(body, "$.accessToken");
        String realUserId = JsonPath.read(body, "$.user.id");
        UUID spoofedUserId = UUID.randomUUID();

        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(DevelopmentCurrentUserFilter.HEADER_NAME, spoofedUserId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(realUserId));
    }

    @Test
    void invalidDevHeaderReturnsBadRequestInDevProfile() throws Exception {
        mockMvc.perform(get("/api/v1/sessions/active")
                        .header(DevelopmentCurrentUserFilter.HEADER_NAME, "not-a-uuid"))
                .andExpect(status().isBadRequest());
    }
}