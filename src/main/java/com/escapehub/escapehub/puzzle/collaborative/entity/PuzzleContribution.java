package com.escapehub.escapehub.puzzle.collaborative.entity;

import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(
        name = "puzzle_contributions",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_puzzle_contribution_key",
                        columnNames = {"puzzle_id", "contribution_key"}
                )
        }
)
public class PuzzleContribution {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "puzzle_id", nullable = false, updatable = false)
    private UUID puzzleId;

    @Column(name = "contribution_key", nullable = false, length = 100)
    private String contributionKey;

    @Column(name = "question", nullable = false, columnDefinition = "TEXT")
    private String question;

    @Column(name = "correct_answer", nullable = false, columnDefinition = "TEXT")
    private String correctAnswer;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    public PuzzleContribution() {
    }

    public PuzzleContribution(
            UUID puzzleId,
            String contributionKey,
            String question,
            String correctAnswer,
            int displayOrder
    ) {
        this.puzzleId = puzzleId;
        this.contributionKey = contributionKey;
        this.question = question;
        this.correctAnswer = correctAnswer;
        this.displayOrder = displayOrder;
    }

    public UUID getId() {
        return id;
    }

    public UUID getPuzzleId() {
        return puzzleId;
    }

    public String getContributionKey() {
        return contributionKey;
    }

    public String getQuestion() {
        return question;
    }

    public String getCorrectAnswer() {
        return correctAnswer;
    }

    public int getDisplayOrder() {
        return displayOrder;
    }
}
