package com.escapehub.escapehub.chat.controller;

import com.escapehub.escapehub.auth.security.CurrentUserRequestAttributes;
import com.escapehub.escapehub.chat.dto.ChatMessageResponse;
import com.escapehub.escapehub.chat.dto.SendChatMessageRequest;
import com.escapehub.escapehub.chat.service.ChatService;

import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/sessions/{sessionId}/chat")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @PostMapping
    public ChatMessageResponse sendMessage(
            @PathVariable UUID sessionId,
            @Valid @RequestBody SendChatMessageRequest request,
            @RequestAttribute(
                    name = CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE,
                    required = false
            )
            UUID currentUserId
    ) {
        return chatService.sendMessage(sessionId, currentUserId, request);
    }

    @GetMapping
    public List<ChatMessageResponse> getMessages(
            @PathVariable UUID sessionId,
            @RequestAttribute(
                    name = CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE,
                    required = false
            )
            UUID currentUserId,
            @RequestParam(required = false) UUID afterMessageId
    ) {
        return chatService.getMessages(sessionId, currentUserId, afterMessageId);
    }
}