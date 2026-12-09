package com.escapehub.escapehub.mission.resolution.repository;

import com.escapehub.escapehub.mission.resolution.entity.SessionMissionResolution;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface SessionMissionResolutionRepository
        extends JpaRepository<SessionMissionResolution, UUID> {

    Optional<SessionMissionResolution> findBySessionId(UUID sessionId);

    boolean existsBySessionId(UUID sessionId);
}