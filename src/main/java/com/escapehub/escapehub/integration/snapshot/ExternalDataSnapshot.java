package com.escapehub.escapehub.integration.snapshot;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import com.escapehub.escapehub.mission.definition.entity.MissionVersion;
import com.escapehub.escapehub.puzzle.entity.Puzzle;

@Entity
@Table(
        name = "external_data_snapshots",
        uniqueConstraints = {
                @UniqueConstraint(
                        columnNames = {"mission_version_id", "puzzle_id", "source"}
                )
        }
)
public class ExternalDataSnapshot {

    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne
    @JoinColumn(name = "mission_version_id", nullable = false)
    private MissionVersion missionVersion;

    @ManyToOne
    @JoinColumn(name = "puzzle_id", nullable = false)
    private Puzzle puzzle;

    @Column(nullable = false)
    private String source;

    @Column(name = "normalized_data", columnDefinition = "TEXT", nullable = false)
    private String normalizedData;

    @Column(name = "retrieved_at", nullable = false)
    private Instant retrievedAt;

    public ExternalDataSnapshot() {
    }

    public ExternalDataSnapshot(
            MissionVersion missionVersion,
            Puzzle puzzle,
            String source,
            String normalizedData
    ) {
        this.missionVersion = missionVersion;
        this.puzzle = puzzle;
        this.source = source;
        this.normalizedData = normalizedData;
        this.retrievedAt = Instant.now();
    }

    @PrePersist
    protected void onCreate() {
        if (retrievedAt == null) {
            retrievedAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getMissionVersionId() {
        return missionVersion.getId();
    }

    public UUID getPuzzleId() {
        return puzzle.getId();
    }

    public String getSource() {
        return source;
    }

    public String getNormalizedData() {
        return normalizedData;
    }

    public Instant getRetrievedAt() {
        return retrievedAt;
    }
}