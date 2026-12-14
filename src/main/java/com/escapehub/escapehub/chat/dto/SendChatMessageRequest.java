package com.escapehub.escapehub.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SendChatMessageRequest(

        @NotBlank(message = "Message cannot be empty.")
        @Size(max = 2000, message = "Message cannot exceed 2000 characters.")
        String content

) {
}