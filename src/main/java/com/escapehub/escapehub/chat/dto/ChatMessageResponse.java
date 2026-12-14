package com.escapehub.escapehub.chat.dto;

import java.time.Instant;
import java.util.UUID;

public record ChatMessageResponse(
        UUID id,
        UUID senderUserId,
        String content,
        Instant sentAt
) {
}