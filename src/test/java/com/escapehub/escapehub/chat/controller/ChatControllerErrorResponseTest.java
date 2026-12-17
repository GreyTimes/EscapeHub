package com.escapehub.escapehub.chat.controller;

import com.escapehub.escapehub.auth.security.CurrentUserRequestAttributes;
import com.escapehub.escapehub.chat.dto.SendChatMessageRequest;
import com.escapehub.escapehub.chat.service.ChatService;
import com.escapehub.escapehub.mission.session.service.SessionException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ChatController.class)
class ChatControllerErrorResponseTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ChatService chatService;

    private final UUID sessionId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    private void givenReadFailsWith(SessionException.Reason reason, String message) {
        when(chatService.getMessages(eq(sessionId), eq(userId), isNull()))
                .thenThrow(new SessionException(reason, message));
    }

    private ResultActions readMessages() throws Exception {
        return mockMvc.perform(get("/api/v1/sessions/{sessionId}/chat", sessionId)
                .with(user("testuser"))
                .requestAttr(CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE, userId));
    }

    private ResultActions sendMessage(String json) throws Exception {
        return mockMvc.perform(post("/api/v1/sessions/{sessionId}/chat", sessionId)
                .with(csrf())
                .with(user("testuser"))
                .requestAttr(CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE, userId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    @Test
    void missingCurrentUserReturnsUnauthorized() throws Exception {
        givenReadFailsWith(SessionException.Reason.MISSING_CURRENT_USER, "Authentication required");

        readMessages()
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Authentication required"));
    }

    @Test
    void nonMemberReturnsForbidden() throws Exception {
        givenReadFailsWith(
                SessionException.Reason.NOT_A_SESSION_MEMBER,
                "User is not an active member of this session"
        );

        readMessages()
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("User is not an active member of this session"));
    }

    @Test
    void missingSessionReturnsNotFound() throws Exception {
        givenReadFailsWith(SessionException.Reason.SESSION_NOT_FOUND, "Session not found");

        readMessages()
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Session not found"));
    }

    @Test
    void finishedSessionReturnsConflict() throws Exception {
        givenReadFailsWith(SessionException.Reason.SESSION_NOT_ACTIVE, "Session is not active");

        readMessages()
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Session is not active"));
    }

    @Test
    void soloSessionReturnsForbidden() throws Exception {
        givenReadFailsWith(
                SessionException.Reason.FORBIDDEN_ACTION,
                "Team chat is only available in Team Mode"
        );

        readMessages()
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Team chat is only available in Team Mode"));
    }

    @Test
    void soloSessionCannotSendMessages() throws Exception {
        when(chatService.sendMessage(eq(sessionId), eq(userId), any(SendChatMessageRequest.class)))
                .thenThrow(new SessionException(
                        SessionException.Reason.FORBIDDEN_ACTION,
                        "Team chat is only available in Team Mode"
                ));

        sendMessage("""
                {
                    "content": "Hello?"
                }
                """)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Team chat is only available in Team Mode"));
    }

    @Test
    void unknownMessageCursorReturnsBadRequestWithMessage() throws Exception {
        UUID cursor = UUID.randomUUID();

        when(chatService.getMessages(sessionId, userId, cursor))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Message cursor not found in this session"
                ));

        mockMvc.perform(get("/api/v1/sessions/{sessionId}/chat", sessionId)
                        .param("afterMessageId", cursor.toString())
                        .with(user("testuser"))
                        .requestAttr(CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE, userId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Message cursor not found in this session"));
    }

    @Test
    void invalidMessageCursorReturnsBadRequestWithMessage() throws Exception {
        mockMvc.perform(get("/api/v1/sessions/{sessionId}/chat", sessionId)
                        .param("afterMessageId", "not-a-uuid")
                        .with(user("testuser"))
                        .requestAttr(CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE, userId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("afterMessageId must be a valid UUID."));
    }

    @Test
    void blankMessageReturnsValidationMessage() throws Exception {
        sendMessage("""
                {
                    "content": "   "
                }
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Message cannot be empty."));

        verify(chatService, never()).sendMessage(any(), any(), any());
    }
}
