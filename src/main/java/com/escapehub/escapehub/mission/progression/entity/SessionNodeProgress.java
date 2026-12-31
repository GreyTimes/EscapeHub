package com.escapehub.escapehub.mission.progression.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "session_node_progress",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_session_node_progress_session_node",
                        columnNames = {"session_id", "node_id"}
                )
        }
)
public class SessionNodeProgress {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "session_id", nullable = false, updatable = false)
    private UUID sessionId;

    @Column(name = "node_id", nullable = false, updatable = false)
    private UUID nodeId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private NodeProgressStatus status;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    public SessionNodeProgress() {
    }

    public SessionNodeProgress(UUID sessionId, UUID nodeId, NodeProgressStatus status) {
        if (sessionId == null || nodeId == null) {
            throw new IllegalArgumentException("Session and node are required");
        }
        this.sessionId = sessionId;
        this.nodeId = nodeId;
        this.status = status != null ? status : NodeProgressStatus.NOT_VISITED;
    }

    @PrePersist
    protected void onCreate() {
        if (this.status == null) {
            this.status = NodeProgressStatus.NOT_VISITED;
        }
    }

    public boolean isCompleted() {
        return this.status == NodeProgressStatus.COMPLETED;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getSessionId() {
        return sessionId;
    }

    public UUID getNodeId() {
        return nodeId;
    }

    public NodeProgressStatus getStatus() {
        return status;
    }

    public void setStatus(NodeProgressStatus status) {
        this.status = status;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(Instant startedAt) {
        this.startedAt = startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Instant completedAt) {
        this.completedAt = completedAt;
    }
}