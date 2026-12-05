package com.escapehub.escapehub.auth.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "auth_sessions",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_auth_sessions_token_hash", columnNames = "token_hash")
        },
        indexes = {
                @Index(name = "idx_auth_sessions_user_id", columnList = "user_id")
        }
)
public class AuthSession {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "token_hash", nullable = false, updatable = false, length = 64)
    private String tokenHash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    public AuthSession() {
    }

    public AuthSession(UUID userId, String tokenHash, Instant createdAt, Instant expiresAt) {
        if (userId == null) {
            throw new IllegalArgumentException("User ID is required.");
        }
        if (tokenHash == null || tokenHash.isBlank()) {
            throw new IllegalArgumentException("Token hash is required.");
        }
        if (expiresAt == null) {
            throw new IllegalArgumentException("Expiration timestamp is required.");
        }
        this.userId = userId;
        this.tokenHash = tokenHash;
        this.createdAt = createdAt != null ? createdAt : Instant.now();
        this.expiresAt = expiresAt;
    }

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    public boolean isActiveAt(Instant now) {
        return this.revokedAt == null && this.expiresAt.isAfter(now);
    }

    public void revoke(Instant when) {
        if (this.revokedAt == null) {
            this.revokedAt = when != null ? when : Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public void setRevokedAt(Instant revokedAt) {
        this.revokedAt = revokedAt;
    }
}