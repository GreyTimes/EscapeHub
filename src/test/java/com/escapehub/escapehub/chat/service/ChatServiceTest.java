
package com.escapehub.escapehub.chat.service;

import com.escapehub.escapehub.chat.dto.ChatMessageResponse;
import com.escapehub.escapehub.chat.dto.SendChatMessageRequest;
import com.escapehub.escapehub.chat.entity.ChatMessage;
import com.escapehub.escapehub.chat.repository.ChatMessageRepository;
import com.escapehub.escapehub.mission.session.entity.MissionSessionStatus;
import com.escapehub.escapehub.mission.session.entity.ParticipationStatus;
import com.escapehub.escapehub.mission.session.entity.SessionMode;
import com.escapehub.escapehub.mission.session.repository.MissionSessionRepository;
import com.escapehub.escapehub.mission.session.repository.SessionMemberRepository;
import com.escapehub.escapehub.mission.session.service.SessionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ChatServiceTest {

    @Mock
    private ChatMessageRepository chatMessageRepository;

    @Mock
    private SessionMemberRepository sessionMemberRepository;

    @Mock
    private MissionSessionRepository missionSessionRepository;

    private ChatService service;

    private final UUID sessionId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new ChatService(
                chatMessageRepository,
                sessionMemberRepository,
                missionSessionRepository
        );
    }

    private void mockActiveMember() {
        when(missionSessionRepository.findStatusById(sessionId))
                .thenReturn(Optional.of(MissionSessionStatus.ACTIVE));

        when(missionSessionRepository.findModeById(sessionId))
                .thenReturn(Optional.of(SessionMode.TEAM));

        when(sessionMemberRepository
                .existsBySessionIdAndUserIdAndParticipationStatus(
                        sessionId,
                        userId,
                        ParticipationStatus.ACTIVE
                ))
                .thenReturn(true);
    }

    @Test
    void activeMemberCanSendMessage() {
        mockActiveMember();

        when(chatMessageRepository.save(any(ChatMessage.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ChatMessageResponse response = service.sendMessage(
                sessionId,
                userId,
                new SendChatMessageRequest("Hello team!")
        );

        assertEquals(userId, response.senderUserId());
        assertEquals("Hello team!", response.content());

        ArgumentCaptor<ChatMessage> captor =
                ArgumentCaptor.forClass(ChatMessage.class);

        verify(chatMessageRepository).save(captor.capture());

        assertEquals(sessionId, captor.getValue().getSessionId());
        assertEquals(userId, captor.getValue().getSenderUserId());
        assertEquals("Hello team!", captor.getValue().getContent());
    }

    @Test
    void missingUserCannotSendMessage() {
        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.sendMessage(
                        sessionId,
                        null,
                        new SendChatMessageRequest("Hello!")
                )
        );

        assertEquals(
                SessionException.Reason.MISSING_CURRENT_USER,
                exception.getReason()
        );

        verifyNoInteractions(
                chatMessageRepository,
                sessionMemberRepository,
                missionSessionRepository
        );
    }

    @Test
    void nonMemberCannotSendMessage() {
        when(missionSessionRepository.findStatusById(sessionId))
                .thenReturn(Optional.of(MissionSessionStatus.ACTIVE));

        when(sessionMemberRepository
                .existsBySessionIdAndUserIdAndParticipationStatus(
                        sessionId,
                        userId,
                        ParticipationStatus.ACTIVE
                ))
                .thenReturn(false);

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.sendMessage(
                        sessionId,
                        userId,
                        new SendChatMessageRequest("Hello!")
                )
        );

        assertEquals(
                SessionException.Reason.NOT_A_SESSION_MEMBER,
                exception.getReason()
        );

        verify(chatMessageRepository, never()).save(any());
    }

    @Test
    void blankMessageIsRejected() {
        mockActiveMember();

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.sendMessage(
                        sessionId,
                        userId,
                        new SendChatMessageRequest("   ")
                )
        );

        assertEquals(
                HttpStatus.BAD_REQUEST.value(),
                exception.getStatusCode().value()
        );

        verify(chatMessageRepository, never()).save(any());
    }

    @Test
    void memberCanRetrieveMessages() {
        mockActiveMember();

        when(chatMessageRepository
                .findBySessionIdOrderBySentAtAscIdAsc(sessionId))
                .thenReturn(List.of());

        List<ChatMessageResponse> messages =
                service.getMessages(sessionId, userId, null);

        assertNotNull(messages);
        assertTrue(messages.isEmpty());

        verify(chatMessageRepository)
                .findBySessionIdOrderBySentAtAscIdAsc(sessionId);
    }

    @Test
    void cannotSendMessageToNonExistingSession() {
        when(missionSessionRepository.findStatusById(sessionId))
                .thenReturn(Optional.empty());

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.sendMessage(
                        sessionId,
                        userId,
                        new SendChatMessageRequest("Hello!")
                )
        );

        assertEquals(
                SessionException.Reason.SESSION_NOT_FOUND,
                exception.getReason()
        );

        verify(chatMessageRepository, never()).save(any());
    }

    @Test
    void cannotSendMessageToInactiveSession() {
        when(missionSessionRepository.findStatusById(sessionId))
                .thenReturn(Optional.of(MissionSessionStatus.COMPLETED));

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.sendMessage(
                        sessionId,
                        userId,
                        new SendChatMessageRequest("Hello!")
                )
        );

        assertEquals(
                SessionException.Reason.SESSION_NOT_ACTIVE,
                exception.getReason()
        );

        verify(chatMessageRepository, never()).save(any());
    }
    @Test
    void memberCanRetrieveMessagesAfterSpecificMessage() {
        mockActiveMember();

        UUID cursorId = UUID.randomUUID();
        UUID nextMessageId = UUID.randomUUID();
        java.time.Instant cursorTime = java.time.Instant.now();

        ChatMessage cursorMessage = mock(ChatMessage.class);
        when(cursorMessage.getId()).thenReturn(cursorId);
        when(cursorMessage.getSentAt()).thenReturn(cursorTime);

        ChatMessage nextMessage = mock(ChatMessage.class);
        when(nextMessage.getId()).thenReturn(nextMessageId);
        when(nextMessage.getSenderUserId()).thenReturn(userId);
        when(nextMessage.getContent()).thenReturn("New message!");
        when(nextMessage.getSentAt()).thenReturn(cursorTime.plusSeconds(1));

        when(chatMessageRepository.findByIdAndSessionId(cursorId, sessionId))
                .thenReturn(Optional.of(cursorMessage));

        when(chatMessageRepository.findMessagesAfter(
                sessionId, cursorTime, cursorId
        )).thenReturn(List.of(nextMessage));

        List<ChatMessageResponse> messages =
                service.getMessages(sessionId, userId, cursorId);

        assertEquals(1, messages.size());
        assertEquals("New message!", messages.get(0).content());

        verify(chatMessageRepository, never())
                .findBySessionIdOrderBySentAtAscIdAsc(sessionId);
    }
    @Test
    void cannotRetrieveMessagesUsingCursorFromAnotherSession() {
        mockActiveMember();

        UUID cursorId = UUID.randomUUID();

        when(chatMessageRepository.findByIdAndSessionId(cursorId, sessionId))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.getMessages(sessionId, userId, cursorId)
        );

        assertEquals(
                HttpStatus.BAD_REQUEST.value(),
                exception.getStatusCode().value()
        );

        verify(chatMessageRepository, never()).findMessagesAfter(
                any(), any(), any()
        );
    }
    @Test
    void messageExceeding2000CharactersIsRejected() {
        mockActiveMember();

        String longMessage = "a".repeat(2001);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.sendMessage(
                        sessionId,
                        userId,
                        new SendChatMessageRequest(longMessage)
                )
        );

        assertEquals(
                HttpStatus.BAD_REQUEST.value(),
                exception.getStatusCode().value()
        );

        verify(chatMessageRepository, never()).save(any());
    }
    @Test
    void messagesAreReturnedInChronologicalOrder() {
        mockActiveMember();

        ChatMessage olderMessage = mock(ChatMessage.class);
        when(olderMessage.getId()).thenReturn(UUID.randomUUID());
        when(olderMessage.getSenderUserId()).thenReturn(userId);
        when(olderMessage.getContent()).thenReturn("Older message");
        when(olderMessage.getSentAt())
                .thenReturn(java.time.Instant.parse("2026-12-13T10:00:00Z"));

        ChatMessage newerMessage = mock(ChatMessage.class);
        when(newerMessage.getId()).thenReturn(UUID.randomUUID());
        when(newerMessage.getSenderUserId()).thenReturn(userId);
        when(newerMessage.getContent()).thenReturn("Newer message");
        when(newerMessage.getSentAt())
                .thenReturn(java.time.Instant.parse("2026-12-13T10:01:00Z"));

        when(chatMessageRepository
                .findBySessionIdOrderBySentAtAscIdAsc(sessionId))
                .thenReturn(List.of(olderMessage, newerMessage));

        List<ChatMessageResponse> messages =
                service.getMessages(sessionId, userId, null);

        assertEquals(2, messages.size());
        assertEquals("Older message", messages.get(0).content());
        assertEquals("Newer message", messages.get(1).content());
    }

    @Test
    void nonMemberCannotRetrieveMessages() {
        when(missionSessionRepository.findStatusById(sessionId))
                .thenReturn(Optional.of(MissionSessionStatus.ACTIVE));

        when(sessionMemberRepository
                .existsBySessionIdAndUserIdAndParticipationStatus(
                        sessionId,
                        userId,
                        ParticipationStatus.ACTIVE
                ))
                .thenReturn(false);

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.getMessages(sessionId, userId, null)
        );

        assertEquals(
                SessionException.Reason.NOT_A_SESSION_MEMBER,
                exception.getReason()
        );

        verifyNoInteractions(chatMessageRepository);
    }

    @Test
    void memberWhoLeftCannotSendMessage() {
        when(missionSessionRepository.findStatusById(sessionId))
                .thenReturn(Optional.of(MissionSessionStatus.ACTIVE));

        when(sessionMemberRepository
                .existsBySessionIdAndUserIdAndParticipationStatus(
                        sessionId,
                        userId,
                        ParticipationStatus.ACTIVE
                ))
                .thenReturn(false);

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.sendMessage(
                        sessionId,
                        userId,
                        new SendChatMessageRequest("Hello!")
                )
        );

        assertEquals(
                SessionException.Reason.NOT_A_SESSION_MEMBER,
                exception.getReason()
        );

        verify(chatMessageRepository, never()).save(any());
    }

    @Test
    void memberWhoLeftCannotRetrieveMessages() {
        when(missionSessionRepository.findStatusById(sessionId))
                .thenReturn(Optional.of(MissionSessionStatus.ACTIVE));

        when(sessionMemberRepository
                .existsBySessionIdAndUserIdAndParticipationStatus(
                        sessionId,
                        userId,
                        ParticipationStatus.ACTIVE
                ))
                .thenReturn(false);

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.getMessages(sessionId, userId, null)
        );

        assertEquals(
                SessionException.Reason.NOT_A_SESSION_MEMBER,
                exception.getReason()
        );

        verifyNoInteractions(chatMessageRepository);
    }

    @Test
    void memberCannotAccessAnotherSession() {
        UUID anotherSessionId = UUID.randomUUID();

        when(missionSessionRepository.findStatusById(anotherSessionId))
                .thenReturn(Optional.of(MissionSessionStatus.ACTIVE));

        when(sessionMemberRepository
                .existsBySessionIdAndUserIdAndParticipationStatus(
                        anotherSessionId,
                        userId,
                        ParticipationStatus.ACTIVE
                ))
                .thenReturn(false);

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.getMessages(anotherSessionId, userId, null)
        );

        assertEquals(
                SessionException.Reason.NOT_A_SESSION_MEMBER,
                exception.getReason()
        );

        verifyNoInteractions(chatMessageRepository);
    }


    private void mockActiveSoloSession() {
        when(missionSessionRepository.findStatusById(sessionId))
                .thenReturn(Optional.of(MissionSessionStatus.ACTIVE));

        when(missionSessionRepository.findModeById(sessionId))
                .thenReturn(Optional.of(SessionMode.SOLO));
    }

    @Test
    void soloSessionCannotSendChatMessages() {
        mockActiveSoloSession();

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.sendMessage(
                        sessionId,
                        userId,
                        new SendChatMessageRequest("Hello?")
                )
        );

        assertEquals(SessionException.Reason.FORBIDDEN_ACTION, exception.getReason());
        verify(chatMessageRepository, never()).save(any(ChatMessage.class));
        verifyNoInteractions(sessionMemberRepository);
    }

    @Test
    void soloSessionCannotReadChatMessages() {
        mockActiveSoloSession();

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.getMessages(sessionId, userId, null)
        );

        assertEquals(SessionException.Reason.FORBIDDEN_ACTION, exception.getReason());
        verifyNoInteractions(chatMessageRepository);
    }

    @Test
    void teamSessionMemberCanReadChatMessages() {
        mockActiveMember();

        when(chatMessageRepository.findBySessionIdOrderBySentAtAscIdAsc(sessionId))
                .thenReturn(List.of());

        assertEquals(List.of(), service.getMessages(sessionId, userId, null));
        verify(missionSessionRepository).findModeById(sessionId);
    }
}
