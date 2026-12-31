
package com.escapehub.escapehub.puzzle.collaborative.repository;

import com.escapehub.escapehub.puzzle.collaborative.entity.SessionPuzzleAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SessionPuzzleAssignmentRepository
        extends JpaRepository<SessionPuzzleAssignment, UUID> {

    List<SessionPuzzleAssignment> findBySessionIdAndPuzzleId(
            UUID sessionId,
            UUID puzzleId
    );

    Optional<SessionPuzzleAssignment> findBySessionIdAndPuzzleIdAndUserId(
            UUID sessionId,
            UUID puzzleId,
            UUID userId
    );

    Optional<SessionPuzzleAssignment> findBySessionIdAndPuzzleIdAndContributionId(
            UUID sessionId,
            UUID puzzleId,
            UUID contributionId
    );
}
