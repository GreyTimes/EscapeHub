package com.escapehub.escapehub.mission.resolution.entity;

import com.escapehub.escapehub.mission.session.entity.SessionMode;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(
        name = "session_mission_resolutions",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_session_mission_resolution_session",
                        columnNames = "session_id"
                )
        }
)
public class SessionMissionResolution {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "session_id", nullable = false, updatable = false)
    private UUID sessionId;

    @Column(name = "mission_version_id", nullable = false, updatable = false)
    private UUID missionVersionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "mode", nullable = false, updatable = false, length = 10)
    private SessionMode mode;

    @Column(name = "resolved_at", nullable = false, updatable = false)
    private Instant resolvedAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(
            name = "session_resolution_blocked_nodes",
            joinColumns = @JoinColumn(name = "resolution_id")
    )
    @Column(name = "node_id", nullable = false)
    private Set<UUID> blockedNodeIds = new LinkedHashSet<>();

    public SessionMissionResolution() {
    }

    public SessionMissionResolution(
            UUID sessionId,
            UUID missionVersionId,
            SessionMode mode,
            Set<UUID> blockedNodeIds
    ) {
        if (sessionId == null) {
            throw new IllegalArgumentException("Session ID is required.");
        }
        if (missionVersionId == null) {
            throw new IllegalArgumentException("Mission version ID is required.");
        }
        if (mode == null) {
            throw new IllegalArgumentException("Session mode is required.");
        }
        this.sessionId = sessionId;
        this.missionVersionId = missionVersionId;
        this.mode = mode;
        this.resolvedAt = Instant.now();
        if (blockedNodeIds != null) {
            this.blockedNodeIds = new LinkedHashSet<>(blockedNodeIds);
        }
    }

    @PrePersist
    protected void onCreate() {
        if (this.resolvedAt == null) {
            this.resolvedAt = Instant.now();
        }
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

    public UUID getMissionVersionId() {
        return missionVersionId;
    }

    public SessionMode getMode() {
        return mode;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }

    public Set<UUID> getBlockedNodeIds() {
        return blockedNodeIds;
    }
}