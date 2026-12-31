package com.escapehub.escapehub.mission.resolution.repository;

import com.escapehub.escapehub.mission.resolution.entity.SessionResolvedPuzzle;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SessionResolvedPuzzleRepository
        extends JpaRepository<SessionResolvedPuzzle, UUID> {

    List<SessionResolvedPuzzle> findBySessionId(UUID sessionId);

    List<SessionResolvedPuzzle> findBySessionIdAndNodeId(UUID sessionId, UUID nodeId);

    Optional<SessionResolvedPuzzle> findBySessionIdAndPuzzleId(UUID sessionId, UUID puzzleId);

    boolean existsBySessionIdAndPuzzleId(UUID sessionId, UUID puzzleId);
}