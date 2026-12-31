
package com.escapehub.escapehub.chat.controller;

import com.escapehub.escapehub.auth.security.CurrentUserRequestAttributes;
import com.escapehub.escapehub.chat.dto.ChatMessageResponse;
import com.escapehub.escapehub.chat.dto.SendChatMessageRequest;
import com.escapehub.escapehub.chat.service.ChatService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;


@WebMvcTest(ChatController.class)
class ChatControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ChatService chatService;

    @Test
    void authenticatedUserCanSendMessage() throws Exception {

        UUID sessionId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID messageId = UUID.randomUUID();

        ChatMessageResponse response = new ChatMessageResponse(
                messageId,
                userId,
                "Hello team!",
                Instant.parse("2026-12-13T20:00:00Z")
        );

        when(chatService.sendMessage(
                eq(sessionId),
                eq(userId),
                any(SendChatMessageRequest.class)
        )).thenReturn(response);

        mockMvc.perform(post("/api/v1/sessions/{sessionId}/chat", sessionId)
                        .with(csrf())
                        .with(user("testuser"))
                        .requestAttr(
                                CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE,
                                userId
                        )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "content": "Hello team!"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(messageId.toString()))
                .andExpect(jsonPath("$.senderUserId").value(userId.toString()))
                .andExpect(jsonPath("$.content").value("Hello team!"));
    }

    @Test
    void authenticatedUserCanRetrieveMessages() throws Exception {

        UUID sessionId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID messageId = UUID.randomUUID();

        ChatMessageResponse message = new ChatMessageResponse(
                messageId,
                userId,
                "Hello team!",
                Instant.parse("2026-12-13T20:00:00Z")
        );

        when(chatService.getMessages(
                eq(sessionId),
                eq(userId),
                eq(null)
        )).thenReturn(List.of(message));

        mockMvc.perform(get("/api/v1/sessions/{sessionId}/chat", sessionId)
                        .with(user("testuser"))
                        .requestAttr(
                                CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE,
                                userId
                        ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(messageId.toString()))
                .andExpect(jsonPath("$[0].senderUserId").value(userId.toString()))
                .andExpect(jsonPath("$[0].content").value("Hello team!"));
    }

    @Test
    void authenticatedUserCanRetrieveMessagesAfterSpecificMessage() throws Exception {

        UUID sessionId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID previousMessageId = UUID.randomUUID();
        UUID newMessageId = UUID.randomUUID();

        ChatMessageResponse newMessage = new ChatMessageResponse(
                newMessageId,
                userId,
                "New message!",
                Instant.parse("2026-12-13T20:05:00Z")
        );

        when(chatService.getMessages(
                eq(sessionId),
                eq(userId),
                eq(previousMessageId)
        )).thenReturn(List.of(newMessage));

        mockMvc.perform(get("/api/v1/sessions/{sessionId}/chat", sessionId)
                        .with(user("testuser"))
                        .requestAttr(
                                CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE,
                                userId
                        )
                        .param("afterMessageId", previousMessageId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(newMessageId.toString()))
                .andExpect(jsonPath("$[0].content").value("New message!"));
    }

    @Test
    void blankMessageIsRejected() throws Exception {

        UUID sessionId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        mockMvc.perform(post("/api/v1/sessions/{sessionId}/chat", sessionId)
                        .with(csrf())
                        .with(user("testuser"))
                        .requestAttr(
                                CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE,
                                userId
                        )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                                "content": "   "
                            }
                            """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void messageExceeding2000CharactersIsRejected() throws Exception {

        UUID sessionId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        String longMessage = "a".repeat(2001);

        mockMvc.perform(post("/api/v1/sessions/{sessionId}/chat", sessionId)
                        .with(csrf())
                        .with(user("testuser"))
                        .requestAttr(
                                CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE,
                                userId
                        )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                                "content": "%s"
                            }
                            """.formatted(longMessage)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unauthenticatedUserCannotRetrieveMessages() throws Exception {

        UUID sessionId = UUID.randomUUID();

        mockMvc.perform(get("/api/v1/sessions/{sessionId}/chat", sessionId))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unauthenticatedUserCannotSendMessage() throws Exception {

        UUID sessionId = UUID.randomUUID();

        mockMvc.perform(post("/api/v1/sessions/{sessionId}/chat", sessionId)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                                "content": "Hello team!"
                            }
                            """))
                .andExpect(status().isUnauthorized());
    }
    @Test
    void invalidAfterMessageIdIsRejected() throws Exception {

        UUID sessionId = UUID.randomUUID();

        mockMvc.perform(get("/api/v1/sessions/{sessionId}/chat", sessionId)
                        .with(user("testuser"))
                        .requestAttr(
                                CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE,
                                UUID.randomUUID()
                        )
                        .param("afterMessageId", "not-a-valid-uuid"))
                .andExpect(status().isBadRequest());
    }
    @Test
    void messagesAreRequestedForCorrectSession() throws Exception {

        UUID sessionId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        when(chatService.getMessages(
                eq(sessionId),
                eq(userId),
                eq(null)
        )).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/sessions/{sessionId}/chat", sessionId)
                        .with(user("testuser"))
                        .requestAttr(
                                CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE,
                                userId
                        ))
                .andExpect(status().isOk());

        verify(chatService).getMessages(sessionId, userId, null);
    }
    @Test
    void malformedJsonIsRejected() throws Exception {

        UUID sessionId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        mockMvc.perform(post("/api/v1/sessions/{sessionId}/chat", sessionId)
                        .with(csrf())
                        .with(user("testuser"))
                        .requestAttr(
                                CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE,
                                userId
                        )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                                "content": "Hello team!"

                            """))
                .andExpect(status().isBadRequest());
    }


}
