package com.escapehub.escapehub.mission.session.repository;

import com.escapehub.escapehub.mission.session.entity.MissionSession;
import com.escapehub.escapehub.mission.session.entity.MissionSessionStatus;
import com.escapehub.escapehub.mission.session.entity.SessionMode;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface MissionSessionRepository extends JpaRepository<MissionSession, UUID> {
    boolean existsByTeamIdAndStatus(UUID teamId, MissionSessionStatus status);

    Optional<MissionSession> findByLobbyId(UUID lobbyId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from MissionSession s where s.id = :id")
    Optional<MissionSession> findByIdForUpdate(@Param("id") UUID id);

    @Query("select s.status from MissionSession s where s.id = :id")
    Optional<MissionSessionStatus> findStatusById(@Param("id") UUID id);

    @Query("select s.mode from MissionSession s where s.id = :id")
    Optional<SessionMode> findModeById(@Param("id") UUID id);
}