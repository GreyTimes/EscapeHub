
package com.escapehub.escapehub.chat.repository;

import com.escapehub.escapehub.chat.entity.ChatMessage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
class ChatMessageRepositoryTest {

    @Autowired
    private ChatMessageRepository chatMessageRepository;

    @Test
    void messagesAreStoredAndReturnedInChronologicalOrder() {
        UUID sessionId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();

        Instant olderTime = Instant.parse("2026-01-01T10:00:00Z");
        Instant newerTime = Instant.parse("2026-01-01T10:01:00Z");

        ChatMessage olderMessage = new ChatMessage(
                sessionId, senderId, "Older message", olderTime
        );

        ChatMessage newerMessage = new ChatMessage(
                sessionId, senderId, "Newer message", newerTime
        );

        chatMessageRepository.save(newerMessage);
        chatMessageRepository.save(olderMessage);

        chatMessageRepository.flush();

        List<ChatMessage> messages =
                chatMessageRepository.findBySessionIdOrderBySentAtAscIdAsc(sessionId);

        assertEquals(2, messages.size());
        assertEquals("Older message", messages.get(0).getContent());
        assertEquals("Newer message", messages.get(1).getContent());
    }

    @Test
    void messagesFromDifferentSessionsAreIsolated() {
        UUID firstSessionId = UUID.randomUUID();
        UUID secondSessionId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();

        chatMessageRepository.save(
                new ChatMessage(firstSessionId, senderId, "First session")
        );

        chatMessageRepository.save(
                new ChatMessage(secondSessionId, senderId, "Second session")
        );

        chatMessageRepository.flush();

        List<ChatMessage> messages =
                chatMessageRepository.findBySessionIdOrderBySentAtAscIdAsc(
                        firstSessionId
                );

        assertEquals(1, messages.size());
        assertEquals("First session", messages.get(0).getContent());
    }

    @Test
    void messageCanBeFoundByIdAndSessionId() {
        UUID sessionId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();

        ChatMessage saved = chatMessageRepository.save(
                new ChatMessage(sessionId, senderId, "Hello team!")
        );

        chatMessageRepository.flush();

        var result = chatMessageRepository.findByIdAndSessionId(
                saved.getId(),
                sessionId
        );

        assertTrue(result.isPresent());
        assertEquals("Hello team!", result.get().getContent());
    }

    @Test
    void messageCannotBeFoundUsingWrongSessionId() {
        UUID sessionId = UUID.randomUUID();
        UUID wrongSessionId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();

        ChatMessage saved = chatMessageRepository.save(
                new ChatMessage(sessionId, senderId, "Hello team!")
        );

        chatMessageRepository.flush();

        var result = chatMessageRepository.findByIdAndSessionId(
                saved.getId(),
                wrongSessionId
        );

        assertTrue(result.isEmpty());
    }

    @Test
    void findMessagesAfterReturnsOnlyNewerMessages() {
        UUID sessionId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();

        Instant firstTime = Instant.parse("2026-01-01T10:00:00Z");
        Instant secondTime = Instant.parse("2026-01-01T10:01:00Z");

        ChatMessage first = chatMessageRepository.save(
                new ChatMessage(sessionId, senderId, "First", firstTime)
        );

        ChatMessage second = chatMessageRepository.save(
                new ChatMessage(sessionId, senderId, "Second", secondTime)
        );

        chatMessageRepository.flush();

        List<ChatMessage> messages = chatMessageRepository.findMessagesAfter(
                sessionId,
                first.getSentAt(),
                first.getId()
        );

        assertEquals(1, messages.size());
        assertEquals(second.getId(), messages.get(0).getId());
    }
}
