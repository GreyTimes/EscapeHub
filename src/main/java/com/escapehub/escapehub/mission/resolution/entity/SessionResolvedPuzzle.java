package com.escapehub.escapehub.mission.resolution.entity;

import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(
        name = "session_resolved_puzzles",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_session_resolved_puzzle",
                        columnNames = {"session_id", "puzzle_id"}
                )
        },
        indexes = {
                @Index(
                        name = "idx_session_resolved_puzzles_session_node",
                        columnList = "session_id, node_id"
                )
        }
)
public class SessionResolvedPuzzle {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "session_id", nullable = false, updatable = false)
    private UUID sessionId;

    @Column(name = "puzzle_id", nullable = false, updatable = false)
    private UUID puzzleId;

    @Column(name = "node_id", nullable = false, updatable = false)
    private UUID nodeId;

    @Column(name = "puzzle_key", nullable = false, updatable = false, length = 100)
    private String puzzleKey;

    @Column(name = "replaces_puzzle_id", updatable = false)
    private UUID replacesPuzzleId;

    @Column(name = "replaces_puzzle_key", updatable = false, length = 100)
    private String replacesPuzzleKey;

    @Column(name = "effective_final_puzzle", nullable = false, updatable = false)
    private boolean effectiveFinalPuzzle;

    public SessionResolvedPuzzle() {
    }

    public SessionResolvedPuzzle(
            UUID sessionId,
            UUID puzzleId,
            UUID nodeId,
            String puzzleKey,
            UUID replacesPuzzleId,
            String replacesPuzzleKey,
            boolean effectiveFinalPuzzle
    ) {
        this.sessionId = sessionId;
        this.puzzleId = puzzleId;
        this.nodeId = nodeId;
        this.puzzleKey = puzzleKey;
        this.replacesPuzzleId = replacesPuzzleId;
        this.replacesPuzzleKey = replacesPuzzleKey;
        this.effectiveFinalPuzzle = effectiveFinalPuzzle;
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

    public UUID getPuzzleId() {
        return puzzleId;
    }

    public UUID getNodeId() {
        return nodeId;
    }

    public String getPuzzleKey() {
        return puzzleKey;
    }

    public UUID getReplacesPuzzleId() {
        return replacesPuzzleId;
    }

    public String getReplacesPuzzleKey() {
        return replacesPuzzleKey;
    }

    public boolean isEffectiveFinalPuzzle() {
        return effectiveFinalPuzzle;
    }
}