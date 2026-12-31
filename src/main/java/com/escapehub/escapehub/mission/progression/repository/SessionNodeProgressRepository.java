package com.escapehub.escapehub.mission.progression.repository;

import com.escapehub.escapehub.mission.progression.entity.NodeProgressStatus;
import com.escapehub.escapehub.mission.progression.entity.SessionNodeProgress;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SessionNodeProgressRepository extends JpaRepository<SessionNodeProgress, UUID> {

    List<SessionNodeProgress> findBySessionId(UUID sessionId);

    Optional<SessionNodeProgress> findBySessionIdAndNodeId(UUID sessionId, UUID nodeId);

    boolean existsBySessionIdAndNodeIdAndStatus(UUID sessionId, UUID nodeId, NodeProgressStatus status);

    List<SessionNodeProgress> findBySessionIdAndStatus(UUID sessionId, NodeProgressStatus status);
}