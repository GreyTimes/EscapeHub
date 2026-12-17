package com.escapehub.escapehub.chat.repository;

import com.escapehub.escapehub.chat.entity.ChatMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, UUID> {

    List<ChatMessage> findBySessionIdOrderBySentAtAscIdAsc(UUID sessionId);

    Optional<ChatMessage> findByIdAndSessionId(UUID id, UUID sessionId);

    @Query("""
            SELECT m FROM ChatMessage m
            WHERE m.sessionId = :sessionId
              AND (
                  m.sentAt > :sentAt
                  OR (m.sentAt = :sentAt AND m.id > :messageId)
              )
            ORDER BY m.sentAt ASC, m.id ASC
            """)
    List<ChatMessage> findMessagesAfter(
            @Param("sessionId") UUID sessionId,
            @Param("sentAt") Instant sentAt,
            @Param("messageId") UUID messageId
    );
}