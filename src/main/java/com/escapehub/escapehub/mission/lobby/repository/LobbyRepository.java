package com.escapehub.escapehub.mission.lobby.repository;

import com.escapehub.escapehub.mission.lobby.entity.Lobby;
import com.escapehub.escapehub.mission.lobby.entity.LobbyStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface LobbyRepository extends JpaRepository<Lobby, UUID> {

    boolean existsByTeamIdAndStatus(UUID teamId, LobbyStatus status);

    Optional<Lobby> findByTeamIdAndStatus(UUID teamId, LobbyStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from Lobby l where l.id = :id")
    Optional<Lobby> findByIdForUpdate(@Param("id") UUID id);
}