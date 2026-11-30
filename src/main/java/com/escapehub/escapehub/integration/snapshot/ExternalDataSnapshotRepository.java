package com.escapehub.escapehub.integration.snapshot;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ExternalDataSnapshotRepository
        extends JpaRepository<ExternalDataSnapshot, UUID> {

    Optional<ExternalDataSnapshot> findByMissionVersion_IdAndPuzzle_IdAndSource(
            UUID missionVersionId,
            UUID puzzleId,
            String source
    );
}