package com.escapehub.escapehub.puzzle.entity;

import jakarta.persistence.*;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(
        name = "puzzles",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_puzzle_node_key",
                        columnNames = {"node_id", "puzzle_key"}
                )
        }
)
public class Puzzle {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "node_id", nullable = false)
    private UUID nodeId;

    @Column(name = "puzzle_key", nullable = false, length = 100)
    private String puzzleKey;

    @Column(name = "question", nullable = false, columnDefinition = "TEXT")
    private String question;

    /**
     * Null for COLLABORATIVE puzzles.
     * Their expected answers belong to individual contributions.
     */
    @Column(name = "correct_answer", columnDefinition = "TEXT")
    private String correctAnswer;

    @Column(name = "required_players")
    private Integer requiredPlayers;

    @Column(name = "final_puzzle", nullable = false)
    private boolean finalPuzzle;

    @Column(
            name = "optional",
            nullable = false,
            columnDefinition = "boolean default false not null"
    )
    private boolean optional;

    @Column(name = "solo_alternative_key", length = 100)
    private String soloAlternativeKey;

    @Column(
            name = "alternative_only",
            nullable = false,
            columnDefinition = "boolean default false not null"
    )
    private boolean alternativeOnly;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "type",
            nullable = false,
            length = 30,
            columnDefinition = "varchar(30) default 'QUESTION' not null"
    )
    private PuzzleType type = PuzzleType.QUESTION;

    /*
     * External puzzle configuration.
     *
     * These fields remain empty for ordinary QUESTION puzzles.
     */

    @Column(name = "external_source", length = 32)
    private String externalSource;

    @Column(name = "external_query", columnDefinition = "TEXT")
    private String externalQuery;

    @Column(name = "external_expected_answer", columnDefinition = "TEXT")
    private String externalExpectedAnswer;

    @ElementCollection
    @CollectionTable(
            name = "puzzle_external_accepted_answers",
            joinColumns = @JoinColumn(name = "puzzle_id")
    )
    @Column(name = "accepted_answer", nullable = false, columnDefinition = "TEXT")
    private Set<String> externalAcceptedAnswers = new LinkedHashSet<>();

    @Column(
            name = "external_case_insensitive",
            nullable = false,
            columnDefinition = "boolean default false not null"
    )
    private boolean externalCaseInsensitive;

    @ElementCollection
    @CollectionTable(
            name = "puzzle_required_evidence",
            joinColumns = @JoinColumn(name = "puzzle_id")
    )
    @Column(name = "evidence_key", nullable = false, length = 100)
    private Set<String> requiredEvidenceKeys = new LinkedHashSet<>();

    /**
     * Puzzle keys that must be solved before this Puzzle becomes available.
     * All listed dependencies must be satisfied (AND semantics).
     */
    @ElementCollection
    @CollectionTable(
            name = "puzzle_required_puzzles",
            joinColumns = @JoinColumn(name = "puzzle_id")
    )
    @Column(name = "required_puzzle_key", nullable = false, length = 100)
    private Set<String> requiredPuzzleKeys = new LinkedHashSet<>();

    public Puzzle() {
    }

    public Puzzle(
            UUID nodeId,
            String puzzleKey,
            String question,
            String correctAnswer,
            boolean finalPuzzle
    ) {
        this(nodeId, puzzleKey, question, correctAnswer, finalPuzzle, Set.of());
    }

    public Puzzle(
            UUID nodeId,
            String puzzleKey,
            String question,
            String correctAnswer,
            boolean finalPuzzle,
            Set<String> requiredEvidenceKeys
    ) {
        this.nodeId = nodeId;
        this.puzzleKey = puzzleKey;
        this.question = question;
        this.correctAnswer = correctAnswer;
        this.finalPuzzle = finalPuzzle;
        this.type = PuzzleType.QUESTION;
        setRequiredEvidenceKeys(requiredEvidenceKeys);
    }

    public Set<String> getRequiredEvidenceKeys() {
        return requiredEvidenceKeys;
    }

    public void setRequiredEvidenceKeys(Set<String> requiredEvidenceKeys) {
        this.requiredEvidenceKeys = requiredEvidenceKeys == null
                ? new LinkedHashSet<>()
                : new LinkedHashSet<>(requiredEvidenceKeys);
    }

    public Set<String> getRequiredPuzzleKeys() {
        return requiredPuzzleKeys;
    }

    public void setRequiredPuzzleKeys(Set<String> requiredPuzzleKeys) {
        this.requiredPuzzleKeys = requiredPuzzleKeys == null
                ? new LinkedHashSet<>()
                : new LinkedHashSet<>(requiredPuzzleKeys);
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getNodeId() {
        return nodeId;
    }

    public void setNodeId(UUID nodeId) {
        this.nodeId = nodeId;
    }

    public String getPuzzleKey() {
        return puzzleKey;
    }

    public void setPuzzleKey(String puzzleKey) {
        this.puzzleKey = puzzleKey;
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }

    public String getCorrectAnswer() {
        return correctAnswer;
    }

    public void setCorrectAnswer(String correctAnswer) {
        this.correctAnswer = correctAnswer;
    }

    public boolean isFinalPuzzle() {
        return finalPuzzle;
    }

    public void setFinalPuzzle(boolean finalPuzzle) {
        this.finalPuzzle = finalPuzzle;
    }

    public boolean isOptional() {
        return optional;
    }

    public void setOptional(boolean optional) {
        this.optional = optional;
    }

    public String getSoloAlternativeKey() {
        return soloAlternativeKey;
    }

    public void setSoloAlternativeKey(String soloAlternativeKey) {
        this.soloAlternativeKey = soloAlternativeKey;
    }

    public boolean isAlternativeOnly() {
        return alternativeOnly;
    }

    public void setAlternativeOnly(boolean alternativeOnly) {
        this.alternativeOnly = alternativeOnly;
    }

    public PuzzleType getType() {
        return type;
    }

    public void setType(PuzzleType type) {
        this.type = type == null ? PuzzleType.QUESTION : type;
    }

    public String getExternalSource() {
        return externalSource;
    }

    public void setExternalSource(String externalSource) {
        this.externalSource = externalSource;
    }

    public String getExternalQuery() {
        return externalQuery;
    }

    public void setExternalQuery(String externalQuery) {
        this.externalQuery = externalQuery;
    }

    public String getExternalExpectedAnswer() {
        return externalExpectedAnswer;
    }

    public void setExternalExpectedAnswer(String externalExpectedAnswer) {
        this.externalExpectedAnswer = externalExpectedAnswer;
    }

    public Set<String> getExternalAcceptedAnswers() {
        return externalAcceptedAnswers;
    }

    public void setExternalAcceptedAnswers(Set<String> externalAcceptedAnswers) {
        this.externalAcceptedAnswers = externalAcceptedAnswers == null
                ? new LinkedHashSet<>()
                : new LinkedHashSet<>(externalAcceptedAnswers);
    }

    public boolean isExternalCaseInsensitive() {
        return externalCaseInsensitive;
    }

    public void setExternalCaseInsensitive(boolean externalCaseInsensitive) {
        this.externalCaseInsensitive = externalCaseInsensitive;
    }

    public Integer getRequiredPlayers() {
        return requiredPlayers;
    }

    public void setRequiredPlayers(Integer requiredPlayers) {
        this.requiredPlayers = requiredPlayers;
    }
}