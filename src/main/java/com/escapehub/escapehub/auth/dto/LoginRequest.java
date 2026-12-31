package com.escapehub.escapehub.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank(message = "identifier is required")
        @Size(max = 255, message = "identifier must not exceed 255 characters")
        String identifier,

        @NotBlank(message = "password is required")
        @Size(max = 100, message = "password must not exceed 100 characters")
        String password
) {
}