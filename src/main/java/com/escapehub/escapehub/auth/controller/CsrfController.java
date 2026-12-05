package com.escapehub.escapehub.auth.controller;

import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CsrfController {

    public record CsrfMetadataResponse(
            String headerName,
            String cookieName
    ) {
    }

    @GetMapping("/api/v1/csrf")
    public CsrfMetadataResponse getCsrfMetadata(CsrfToken csrfToken) {

        // Force generation of the deferred token.
        // Spring Security writes it to the XSRF-TOKEN cookie.
        csrfToken.getToken();

        return new CsrfMetadataResponse(
                csrfToken.getHeaderName(),
                "XSRF-TOKEN"
        );
    }
}