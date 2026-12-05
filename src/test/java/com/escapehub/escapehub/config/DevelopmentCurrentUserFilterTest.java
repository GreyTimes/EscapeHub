package com.escapehub.escapehub.config;

import com.escapehub.escapehub.auth.security.AuthCookieService;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DevelopmentCurrentUserFilterTest {

    private AuthCookieService authCookieService;
    private DevelopmentCurrentUserFilter filter;

    @BeforeEach
    void setUp() {
        authCookieService = mock(AuthCookieService.class);
        filter = new DevelopmentCurrentUserFilter(authCookieService);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void validUserIdIsAddedToRequest() throws Exception {

        UUID userId = UUID.randomUUID();

        MockHttpServletRequest request =
                new MockHttpServletRequest();

        request.addHeader(
                DevelopmentCurrentUserFilter.HEADER_NAME,
                userId.toString()
        );

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        filter.doFilter(
                request,
                response,
                new MockFilterChain()
        );

        assertEquals(
                userId,
                request.getAttribute(
                        DevelopmentCurrentUserFilter.CURRENT_USER_ID_ATTRIBUTE
                )
        );

        assertNotNull(
                SecurityContextHolder.getContext().getAuthentication()
        );

        assertEquals(200, response.getStatus());
    }

    @Test
    void missingUserIdDoesNotPreventRequest() throws Exception {

        MockHttpServletRequest request =
                new MockHttpServletRequest();

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        filter.doFilter(
                request,
                response,
                new MockFilterChain()
        );

        assertNull(
                request.getAttribute(
                        DevelopmentCurrentUserFilter.CURRENT_USER_ID_ATTRIBUTE
                )
        );

        assertNull(
                SecurityContextHolder.getContext().getAuthentication()
        );

        assertEquals(200, response.getStatus());
    }

    @Test
    void invalidUserIdReturnsBadRequest() throws Exception {

        MockHttpServletRequest request =
                new MockHttpServletRequest();

        request.addHeader(
                DevelopmentCurrentUserFilter.HEADER_NAME,
                "not-a-valid-uuid"
        );

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(400, response.getStatus());
        assertNull(chain.getRequest());
    }

    @Test
    void devHeaderIsIgnoredWhenAuthorizationHeaderIsPresent() throws Exception {

        MockHttpServletRequest request =
                new MockHttpServletRequest();

        request.addHeader(
                HttpHeaders.AUTHORIZATION,
                "Bearer some-token"
        );

        request.addHeader(
                DevelopmentCurrentUserFilter.HEADER_NAME,
                UUID.randomUUID().toString()
        );

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        filter.doFilter(
                request,
                response,
                new MockFilterChain()
        );

        assertNull(
                request.getAttribute(
                        DevelopmentCurrentUserFilter.CURRENT_USER_ID_ATTRIBUTE
                )
        );

        assertNull(
                SecurityContextHolder.getContext().getAuthentication()
        );

        assertEquals(200, response.getStatus());
    }

    @Test
    void devHeaderIsIgnoredWhenAuthenticationCookieIsPresent() throws Exception {

        MockHttpServletRequest request =
                new MockHttpServletRequest();

        request.addHeader(
                DevelopmentCurrentUserFilter.HEADER_NAME,
                UUID.randomUUID().toString()
        );

        when(authCookieService.hasSessionCookie(request))
                .thenReturn(true);

        MockHttpServletResponse response =
                new MockHttpServletResponse();

        filter.doFilter(
                request,
                response,
                new MockFilterChain()
        );

        assertNull(
                request.getAttribute(
                        DevelopmentCurrentUserFilter.CURRENT_USER_ID_ATTRIBUTE
                )
        );

        assertNull(
                SecurityContextHolder.getContext().getAuthentication()
        );

        assertEquals(200, response.getStatus());

        verify(authCookieService).hasSessionCookie(request);
    }
}