package com.escapehub.escapehub.puzzle.collaborative.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "session_puzzle_assignments",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_session_puzzle_assignment_player",
                        columnNames = {"session_id", "puzzle_id", "user_id"}
                ),
                @UniqueConstraint(
                        name = "uk_session_puzzle_assignment_contribution",
                        columnNames = {"session_id", "puzzle_id", "contribution_id"}
                )
        }
)
public class SessionPuzzleAssignment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "session_id", nullable = false, updatable = false)
    private UUID sessionId;

    @Column(name = "puzzle_id", nullable = false, updatable = false)
    private UUID puzzleId;

    @Column(name = "contribution_id", nullable = false, updatable = false)
    private UUID contributionId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "attempts_used", nullable = false)
    private int attemptsUsed;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private SessionPuzzleAssignmentStatus status =
            SessionPuzzleAssignmentStatus.ASSIGNED;

    @Column(name = "assigned_at", nullable = false, updatable = false)
    private Instant assignedAt;

    @Column(name = "solved_at")
    private Instant solvedAt;

    public SessionPuzzleAssignment() {
    }

    public SessionPuzzleAssignment(
            UUID sessionId,
            UUID puzzleId,
            UUID contributionId,
            UUID userId
    ) {
        this.sessionId = sessionId;
        this.puzzleId = puzzleId;
        this.contributionId = contributionId;
        this.userId = userId;
        this.attemptsUsed = 0;
        this.status = SessionPuzzleAssignmentStatus.ASSIGNED;
    }

    @PrePersist
    protected void onCreate() {
        if (assignedAt == null) {
            assignedAt = Instant.now();
        }
    }

    public void recordAttempt() {
        if (!isSolved()) {
            attemptsUsed++;
        }
    }

    public void markSolved() {
        if (isSolved()) {
            return;
        }

        status = SessionPuzzleAssignmentStatus.SOLVED;
        solvedAt = Instant.now();
    }

    public boolean isSolved() {
        return status == SessionPuzzleAssignmentStatus.SOLVED;
    }

    public UUID getId() {
        return id;
    }

    public UUID getSessionId() {
        return sessionId;
    }

    public UUID getPuzzleId() {
        return puzzleId;
    }

    public UUID getContributionId() {
        return contributionId;
    }

    public UUID getUserId() {
        return userId;
    }

    public int getAttemptsUsed() {
        return attemptsUsed;
    }

    public SessionPuzzleAssignmentStatus getStatus() {
        return status;
    }

    public Instant getAssignedAt() {
        return assignedAt;
    }

    public Instant getSolvedAt() {
        return solvedAt;
    }
}
