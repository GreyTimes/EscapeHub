package com.escapehub.escapehub.chat.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "chat_messages",
        indexes = {
                @Index(name = "idx_chat_session_sent", columnList = "session_id, sent_at")
        }
)
public class ChatMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "session_id", nullable = false, updatable = false)
    private UUID sessionId;

    @Column(name = "sender_user_id", nullable = false, updatable = false)
    private UUID senderUserId;

    @Column(name = "content", nullable = false, length = 2000)
    private String content;

    @Column(name = "sent_at", nullable = false, updatable = false)
    private Instant sentAt;

    public ChatMessage() {
    }

    public ChatMessage(UUID sessionId, UUID senderUserId, String content) {
        if (sessionId == null || senderUserId == null) {
            throw new IllegalArgumentException("Session and sender are required");
        }
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("Message cannot be blank");
        }
        if (content.length() > 2000) {
            throw new IllegalArgumentException("Message cannot exceed 2000 characters");
        }

        this.sessionId = sessionId;
        this.senderUserId = senderUserId;
        this.content = content;
    }

    @PrePersist
    protected void onCreate() {
        if (this.sentAt == null) {
            this.sentAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getSessionId() {
        return sessionId;
    }

    public UUID getSenderUserId() {
        return senderUserId;
    }

    public String getContent() {
        return content;
    }

    public Instant getSentAt() {
        return sentAt;
    }
    public ChatMessage(
            UUID sessionId,
            UUID senderUserId,
            String content,
            Instant sentAt
    ) {
        this(sessionId, senderUserId, content);

        if (sentAt == null) {
            throw new IllegalArgumentException("Sent time is required");
        }

        this.sentAt = sentAt;
    }
}