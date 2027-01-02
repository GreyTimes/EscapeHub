package com.escapehub.escapehub.mission.definition.importer;

import com.escapehub.escapehub.puzzle.entity.PuzzleType;
import com.escapehub.escapehub.puzzle.handler.ExternalDataPuzzleConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MissionDefinitionValidatorTest {

    private final MissionDefinitionValidator validator = new MissionDefinitionValidator();

    @Test
    void acceptsValidMissionDefinition() {
        assertDoesNotThrow(() -> validator.validate(validDocument(List.of())));
    }

    @Test
    void acceptsSchemaVersion2WithExplicitRoomEnvironments() {
        MissionDefinitionDocument document = new MissionDefinitionDocument(
                2,
                new MissionDefinitionDocument.MissionData(
                        "sample-v2",
                        "Sample V2",
                        "A schema version 2 test mission.",
                        1
                ),
                List.of(
                        new MissionDefinitionDocument.NodeData(
                                "room-1",
                                "First Room",
                                "Start room.",
                                new MissionDefinitionDocument.Position(25, 25),
                                true,
                                "ARCHIVE"
                        ),
                        new MissionDefinitionDocument.NodeData(
                                "room-2",
                                "Second Room",
                                "Office room.",
                                new MissionDefinitionDocument.Position(75, 50),
                                false,
                                "OFFICE"
                        )
                ),
                List.of(new MissionDefinitionDocument.ConnectionData("room-1", "room-2")),
                List.of(),
                List.of(),
                List.of(),
                List.of()
        );

        assertDoesNotThrow(() -> validator.validate(document));
    }

    @Test
    void rejectsUnsupportedSchemaVersion() {
        MissionDefinitionDocument document = new MissionDefinitionDocument(
                3,
                new MissionDefinitionDocument.MissionData(
                        "sample-v3",
                        "Sample V3",
                        "Unsupported schema version.",
                        1
                ),
                List.of(node("entry", true)),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of()
        );

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );

        assertTrue(exception.getMessage().contains("schemaVersion"));
    }

    @Test
    void acceptsExistingMissionDefinitionWithoutUnlockRules() {
        assertDoesNotThrow(() -> validator.validate(validDocument(null)));
    }

    @Test
    void acceptsValidExternalDataPuzzleDefinition() {
        MissionDefinitionDocument document = externalDataDocument(
                new ExternalDataPuzzleConfiguration(
                        ExternalDataPuzzleConfiguration.ExternalSource.WIKIDATA,
                        "Napoleon Bonaparte",
                        "Napoleon Bonaparte",
                        List.of("Napoleon", "Napoleon I"),
                        true
                )
        );

        assertDoesNotThrow(() -> validator.validate(document));
    }

    @Test
    void rejectsExternalDataPuzzleWithoutConfiguration() {
        MissionDefinitionDocument document = externalDataDocument(null);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );

        assertTrue(exception.getMessage().contains("externalConfig"));
    }

    @Test
    void rejectsExternalDataPuzzleWithBlankQuery() {
        MissionDefinitionDocument document = externalDataDocument(
                new ExternalDataPuzzleConfiguration(
                        ExternalDataPuzzleConfiguration.ExternalSource.OPEN_LIBRARY,
                        " ",
                        "Fantastic Mr. Fox",
                        List.of(),
                        true
                )
        );

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );

        assertTrue(exception.getMessage().contains("query"));
    }

    @Test
    void rejectsExternalDataPuzzleWithoutExpectedOrAcceptedAnswers() {
        MissionDefinitionDocument document = externalDataDocument(
                new ExternalDataPuzzleConfiguration(
                        ExternalDataPuzzleConfiguration.ExternalSource.WIKIDATA,
                        "Napoleon",
                        null,
                        List.of(),
                        true
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );
    }

    @Test
    void acceptsAndOrRulesAndAllSupportedConditionTypes() {
        MissionDefinitionDocument document = validDocument(List.of(
                new MissionDefinitionDocument.UnlockRuleData(
                        "vault",
                        "AND",
                        List.of(
                                new MissionDefinitionDocument.UnlockConditionData("NODE_COMPLETED", "entry"),
                                new MissionDefinitionDocument.UnlockConditionData("PUZZLE_SOLVED", "archive-code"),
                                new MissionDefinitionDocument.UnlockConditionData("EVIDENCE_DISCOVERED", "catalogue-card")
                        )
                ),
                new MissionDefinitionDocument.UnlockRuleData(
                        "vault",
                        "OR",
                        List.of(new MissionDefinitionDocument.UnlockConditionData("PUZZLE_SOLVED", "archive-code"))
                )
        ));

        assertDoesNotThrow(() -> validator.validate(document));
    }

    @Test
    void rejectsUnknownPuzzleDependencyReference() {
        MissionDefinitionDocument base = validDocument(List.of());

        MissionDefinitionDocument.PuzzleData dependentPuzzle =
                new MissionDefinitionDocument.PuzzleData(
                        "dependent-puzzle",
                        "entry",
                        "What is the answer?",
                        "ANSWER",
                        false,
                        List.of(),
                        PuzzleType.QUESTION,
                        null,
                        null,
                        false,
                        null,
                        List.of("missing-puzzle")
                );

        MissionDefinitionDocument document = new MissionDefinitionDocument(
                base.schemaVersion(),
                base.mission(),
                base.nodes(),
                base.connections(),
                List.of(base.puzzles().get(0), dependentPuzzle),
                base.evidence(),
                base.inventoryItems(),
                base.unlockRules()
        );

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );

        assertTrue(exception.getMessage().contains("unknown puzzle"));
        assertTrue(exception.getMessage().contains("missing-puzzle"));
    }

    @Test
    void rejectsPuzzleDependingOnItself() {
        MissionDefinitionDocument base = validDocument(List.of());

        MissionDefinitionDocument.PuzzleData selfDependentPuzzle =
                new MissionDefinitionDocument.PuzzleData(
                        "self-dependent",
                        "entry",
                        "What is the answer?",
                        "ANSWER",
                        false,
                        List.of(),
                        PuzzleType.QUESTION,
                        null,
                        null,
                        false,
                        null,
                        List.of("self-dependent")
                );

        MissionDefinitionDocument document = new MissionDefinitionDocument(
                base.schemaVersion(),
                base.mission(),
                base.nodes(),
                base.connections(),
                List.of(base.puzzles().get(0), selfDependentPuzzle),
                base.evidence(),
                base.inventoryItems(),
                base.unlockRules()
        );

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );

        assertTrue(exception.getMessage().contains("itself"));
    }

    @Test
    void rejectsCircularPuzzleDependencies() {
        MissionDefinitionDocument base = validDocument(List.of());

        MissionDefinitionDocument.PuzzleData puzzleA =
                new MissionDefinitionDocument.PuzzleData(
                        "puzzle-a", "entry", "Question A?", "A",
                        false, List.of(), PuzzleType.QUESTION,
                        null, null, false, null, List.of("puzzle-b")
                );

        MissionDefinitionDocument.PuzzleData puzzleB =
                new MissionDefinitionDocument.PuzzleData(
                        "puzzle-b", "entry", "Question B?", "B",
                        false, List.of(), PuzzleType.QUESTION,
                        null, null, false, null, List.of("puzzle-c")
                );

        MissionDefinitionDocument.PuzzleData puzzleC =
                new MissionDefinitionDocument.PuzzleData(
                        "puzzle-c", "entry", "Question C?", "C",
                        false, List.of(), PuzzleType.QUESTION,
                        null, null, false, null, List.of("puzzle-a")
                );

        MissionDefinitionDocument document = new MissionDefinitionDocument(
                base.schemaVersion(),
                base.mission(),
                base.nodes(),
                base.connections(),
                List.of(puzzleA, puzzleB, puzzleC),
                base.evidence(),
                base.inventoryItems(),
                base.unlockRules()
        );

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );

        assertTrue(exception.getMessage().toLowerCase().contains("circular"));
    }

    @Test
    void acceptsPuzzleWithOneValidDependency() {
        MissionDefinitionDocument base = validDocument(List.of());

        MissionDefinitionDocument.PuzzleData dependentPuzzle =
                new MissionDefinitionDocument.PuzzleData(
                        "dependent-puzzle",
                        "entry",
                        "What is the answer?",
                        "ANSWER",
                        false,
                        List.of(),
                        PuzzleType.QUESTION,
                        null,
                        null,
                        false,
                        null,
                        List.of("archive-code")
                );

        MissionDefinitionDocument document = new MissionDefinitionDocument(
                base.schemaVersion(),
                base.mission(),
                base.nodes(),
                base.connections(),
                List.of(base.puzzles().get(0), dependentPuzzle),
                base.evidence(),
                base.inventoryItems(),
                base.unlockRules()
        );

        assertDoesNotThrow(() -> validator.validate(document));
    }

    @Test
    void acceptsPuzzleWithMultipleValidDependencies() {
        MissionDefinitionDocument base = validDocument(List.of());

        MissionDefinitionDocument.PuzzleData secondPuzzle =
                new MissionDefinitionDocument.PuzzleData(
                        "second-puzzle", "entry", "Question 2?", "B",
                        false, List.of(), PuzzleType.QUESTION,
                        null, null, false, null, List.of()
                );

        MissionDefinitionDocument.PuzzleData dependentPuzzle =
                new MissionDefinitionDocument.PuzzleData(
                        "dependent-puzzle", "entry", "Final question?", "FINAL",
                        false, List.of(), PuzzleType.QUESTION,
                        null, null, false, null,
                        List.of("archive-code", "second-puzzle")
                );

        MissionDefinitionDocument document = new MissionDefinitionDocument(
                base.schemaVersion(),
                base.mission(),
                base.nodes(),
                base.connections(),
                List.of(base.puzzles().get(0), secondPuzzle, dependentPuzzle),
                base.evidence(),
                base.inventoryItems(),
                base.unlockRules()
        );

        assertDoesNotThrow(() -> validator.validate(document));
    }

    @Test
    void rejectsDependencyOnSoloAlternativePuzzle() {
        MissionDefinitionDocument base = validDocument(List.of());

        MissionDefinitionDocument.PuzzleData alternativePuzzle =
                new MissionDefinitionDocument.PuzzleData(
                        "alternative-puzzle", "entry", "Alternative question?", "A",
                        false, List.of(), PuzzleType.QUESTION,
                        null, null, false, null, List.of()
                );

        MissionDefinitionDocument.PuzzleData dependentPuzzle =
                new MissionDefinitionDocument.PuzzleData(
                        "dependent-puzzle", "entry", "Final question?", "B",
                        false, List.of(), PuzzleType.QUESTION,
                        null, null, false, null,
                        List.of("alternative-puzzle")
                );

        MissionDefinitionDocument document = new MissionDefinitionDocument(
                base.schemaVersion(),
                base.mission(),
                base.nodes(),
                base.connections(),
                List.of(base.puzzles().get(0), dependentPuzzle),
                base.evidence(),
                base.inventoryItems(),
                base.unlockRules(),
                List.of(alternativePuzzle)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );
    }

    @Test
    void rejectsDependenciesOnSoloAlternativePuzzle() {
        MissionDefinitionDocument base = validDocument(List.of());

        MissionDefinitionDocument.PuzzleData collaborative =
                new MissionDefinitionDocument.PuzzleData(
                        "team-gate",
                        "entry",
                        "Work together.",
                        null,
                        false,
                        List.of(),
                        PuzzleType.COLLABORATIVE,
                        null,
                        new MissionDefinitionDocument.CollaborativePuzzleConfiguration(
                                2,
                                List.of(
                                        new MissionDefinitionDocument.ContributionData("a", "QA?", "A"),
                                        new MissionDefinitionDocument.ContributionData("b", "QB?", "B")
                                )
                        ),
                        false,
                        "solo-gate"
                );

        MissionDefinitionDocument.PuzzleData alternative =
                new MissionDefinitionDocument.PuzzleData(
                        "solo-gate",
                        "entry",
                        "Solve solo.",
                        "SOLO",
                        false,
                        List.of(),
                        PuzzleType.QUESTION,
                        null,
                        null,
                        false,
                        null,
                        List.of("archive-code")
                );

        MissionDefinitionDocument document = new MissionDefinitionDocument(
                base.schemaVersion(),
                base.mission(),
                base.nodes(),
                base.connections(),
                List.of(base.puzzles().get(0), collaborative),
                base.evidence(),
                base.inventoryItems(),
                base.unlockRules(),
                List.of(alternative)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );
    }

    @Test
    void rejectsDuplicatePuzzleDependencies() {
        MissionDefinitionDocument base = validDocument(List.of());

        MissionDefinitionDocument.PuzzleData dependentPuzzle =
                new MissionDefinitionDocument.PuzzleData(
                        "dependent-puzzle", "entry", "Question?", "A",
                        false, List.of(), PuzzleType.QUESTION,
                        null, null, false, null,
                        List.of("archive-code", "archive-code")
                );

        MissionDefinitionDocument document = new MissionDefinitionDocument(
                base.schemaVersion(),
                base.mission(),
                base.nodes(),
                base.connections(),
                List.of(base.puzzles().get(0), dependentPuzzle),
                base.evidence(),
                base.inventoryItems(),
                base.unlockRules()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );
    }

    @Test
    void rejectsBlankPuzzleDependencyReference() {
        MissionDefinitionDocument base = validDocument(List.of());

        MissionDefinitionDocument.PuzzleData dependentPuzzle =
                new MissionDefinitionDocument.PuzzleData(
                        "dependent-puzzle", "entry", "Question?", "A",
                        false, List.of(), PuzzleType.QUESTION,
                        null, null, false, null,
                        List.of("")
                );

        MissionDefinitionDocument document = new MissionDefinitionDocument(
                base.schemaVersion(),
                base.mission(),
                base.nodes(),
                base.connections(),
                List.of(base.puzzles().get(0), dependentPuzzle),
                base.evidence(),
                base.inventoryItems(),
                base.unlockRules()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );
    }

    @Test
    void rejectsIndirectCircularPuzzleDependencies() {
        MissionDefinitionDocument base = validDocument(List.of());

        MissionDefinitionDocument.PuzzleData puzzleB =
                new MissionDefinitionDocument.PuzzleData(
                        "puzzle-b", "entry", "Question B?", "B",
                        false, List.of(), PuzzleType.QUESTION,
                        null, null, false, null,
                        List.of("puzzle-c")
                );

        MissionDefinitionDocument.PuzzleData puzzleC =
                new MissionDefinitionDocument.PuzzleData(
                        "puzzle-c", "entry", "Question C?", "C",
                        false, List.of(), PuzzleType.QUESTION,
                        null, null, false, null,
                        List.of("archive-code")
                );

        MissionDefinitionDocument.PuzzleData puzzleA =
                new MissionDefinitionDocument.PuzzleData(
                        "puzzle-a", "entry", "Question A?", "A",
                        false, List.of(), PuzzleType.QUESTION,
                        null, null, false, null,
                        List.of("puzzle-b")
                );

        MissionDefinitionDocument.PuzzleData archiveCode =
                new MissionDefinitionDocument.PuzzleData(
                        "archive-code",
                        "entry",
                        "What is the code?",
                        "B-1894",
                        false,
                        List.of(),
                        PuzzleType.QUESTION,
                        null,
                        null,
                        false,
                        null,
                        List.of("puzzle-a")
                );

        MissionDefinitionDocument document = new MissionDefinitionDocument(
                base.schemaVersion(),
                base.mission(),
                base.nodes(),
                base.connections(),
                List.of(puzzleA, puzzleB, puzzleC, archiveCode),
                base.evidence(),
                base.inventoryItems(),
                base.unlockRules()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );
    }

    @Test
    void acceptsAcyclicPuzzleDependencyChain() {
        MissionDefinitionDocument base = validDocument(List.of());

        MissionDefinitionDocument.PuzzleData puzzleB =
                new MissionDefinitionDocument.PuzzleData(
                        "puzzle-b", "entry", "Question B?", "B",
                        false, List.of(), PuzzleType.QUESTION,
                        null, null, false, null,
                        List.of("archive-code")
                );

        MissionDefinitionDocument.PuzzleData puzzleC =
                new MissionDefinitionDocument.PuzzleData(
                        "puzzle-c", "entry", "Question C?", "C",
                        false, List.of(), PuzzleType.QUESTION,
                        null, null, false, null,
                        List.of("puzzle-b")
                );

        MissionDefinitionDocument document = new MissionDefinitionDocument(
                base.schemaVersion(),
                base.mission(),
                base.nodes(),
                base.connections(),
                List.of(base.puzzles().get(0), puzzleB, puzzleC),
                base.evidence(),
                base.inventoryItems(),
                base.unlockRules()
        );

        assertDoesNotThrow(() -> validator.validate(document));
    }

    @Test
    void acceptsPuzzleWithoutDependencies() {
        MissionDefinitionDocument document = validDocument(List.of());

        assertDoesNotThrow(() -> validator.validate(document));
    }

    @Test
    void acceptsFinalPuzzleWithKnownRequiredEvidence() {
        assertDoesNotThrow(() -> validator.validate(documentWithFinalPuzzleRequiring("catalogue-card")));
    }

    @Test
    void rejectsFinalPuzzleRequiringUnknownEvidence() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(documentWithFinalPuzzleRequiring("missing-note"))
        );

        assertTrue(exception.getMessage().contains("requiredEvidence"));
        assertTrue(exception.getMessage().contains("missing-note"));
    }

    private MissionDefinitionDocument documentWithFinalPuzzleRequiring(String evidenceKey) {
        return new MissionDefinitionDocument(
                1,
                new MissionDefinitionDocument.MissionData("sample", "Sample", "", 1),
                List.of(node("entry", true)),
                List.of(),
                List.of(new MissionDefinitionDocument.PuzzleData(
                        "final", "entry", "Question?", "Answer", true, List.of(evidenceKey)
                )),
                List.of(new MissionDefinitionDocument.EvidenceData(
                        "catalogue-card", "entry", "Catalogue Card", "A card."
                )),
                List.of(),
                List.of()
        );
    }

    @Test
    void rejectsUnknownConnectionTarget() {
        MissionDefinitionDocument document = new MissionDefinitionDocument(
                1,
                new MissionDefinitionDocument.MissionData("sample", "Sample", "", 1),
                List.of(node("entry", true)),
                List.of(new MissionDefinitionDocument.ConnectionData("entry", "missing")),
                List.of(), List.of(), List.of(), List.of()
        );

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );

        assertTrue(exception.getMessage().contains("unknown node"));
    }

    @Test
    void rejectsDuplicateNodeKeys() {
        MissionDefinitionDocument document = new MissionDefinitionDocument(
                1,
                new MissionDefinitionDocument.MissionData("sample", "Sample", "", 1),
                List.of(node("entry", true), node("entry", false)),
                List.of(), List.of(), List.of(), List.of(), List.of()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );
    }

    @Test
    void acceptsValidCollaborativePuzzleDefinition() {
        MissionDefinitionDocument document =
                collaborativeDocument(
                        2,
                        List.of(
                                new MissionDefinitionDocument.ContributionData(
                                        "ledger",
                                        "What year appears in the ledger?",
                                        "1894"
                                ),
                                new MissionDefinitionDocument.ContributionData(
                                        "letter",
                                        "What surname appears in the letter?",
                                        "Blackwood"
                                )
                        )
                );

        assertDoesNotThrow(() -> validator.validate(document));
    }

    @Test
    void rejectsCollaborativePuzzleWithOnlyOneRequiredPlayer() {
        MissionDefinitionDocument document =
                collaborativeDocument(
                        1,
                        List.of(
                                new MissionDefinitionDocument.ContributionData(
                                        "ledger",
                                        "Read the ledger.",
                                        "1894"
                                )
                        )
                );

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );

        assertTrue(exception.getMessage().contains("requiredPlayers"));
    }

    @Test
    void rejectsCollaborativePuzzleWithInsufficientContributions() {
        MissionDefinitionDocument document =
                collaborativeDocument(
                        3,
                        List.of(
                                new MissionDefinitionDocument.ContributionData(
                                        "ledger",
                                        "Read the ledger.",
                                        "1894"
                                ),
                                new MissionDefinitionDocument.ContributionData(
                                        "letter",
                                        "Read the letter.",
                                        "Blackwood"
                                )
                        )
                );

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );

        assertTrue(exception.getMessage().contains("count must equal requiredPlayers"));
    }

    @Test
    void rejectsCollaborativePuzzleWithDuplicateContributionKeys() {
        MissionDefinitionDocument document =
                collaborativeDocument(
                        2,
                        List.of(
                                new MissionDefinitionDocument.ContributionData(
                                        "ledger",
                                        "Read the ledger.",
                                        "1894"
                                ),
                                new MissionDefinitionDocument.ContributionData(
                                        "ledger",
                                        "Read the second ledger.",
                                        "1895"
                                )
                        )
                );

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );

        assertTrue(exception.getMessage().contains("Duplicate contribution key"));
    }

    @Test
    void rejectsUnknownUnlockTargetNode() {
        assertInvalidRule(
                new MissionDefinitionDocument.UnlockRuleData(
                        "missing",
                        "AND",
                        List.of(
                                new MissionDefinitionDocument.UnlockConditionData(
                                        "NODE_COMPLETED",
                                        "entry"
                                )
                        )
                ),
                "targetNode references an unknown node"
        );
    }

    @Test
    void rejectsUnknownNodeCompletedReference() {
        assertInvalidRule(
                new MissionDefinitionDocument.UnlockRuleData(
                        "vault",
                        "AND",
                        List.of(
                                new MissionDefinitionDocument.UnlockConditionData(
                                        "NODE_COMPLETED",
                                        "missing"
                                )
                        )
                ),
                "references an unknown node"
        );
    }

    @Test
    void rejectsUnknownPuzzleReference() {
        assertInvalidRule(
                new MissionDefinitionDocument.UnlockRuleData(
                        "vault",
                        "AND",
                        List.of(
                                new MissionDefinitionDocument.UnlockConditionData(
                                        "PUZZLE_SOLVED",
                                        "missing-puzzle"
                                )
                        )
                ),
                "references an unknown puzzle"
        );
    }

    @Test
    void rejectsUnknownEvidenceReference() {
        assertInvalidRule(
                new MissionDefinitionDocument.UnlockRuleData(
                        "vault",
                        "AND",
                        List.of(
                                new MissionDefinitionDocument.UnlockConditionData(
                                        "EVIDENCE_DISCOVERED",
                                        "missing-evidence"
                                )
                        )
                ),
                "references an unknown evidence"
        );
    }

    @Test
    void rejectsUnknownOperator() {
        assertInvalidRule(
                new MissionDefinitionDocument.UnlockRuleData(
                        "vault",
                        "XOR",
                        List.of(
                                new MissionDefinitionDocument.UnlockConditionData(
                                        "NODE_COMPLETED",
                                        "entry"
                                )
                        )
                ),
                "operator must be AND or OR"
        );
    }

    @Test
    void rejectsUnknownConditionType() {
        assertInvalidRule(
                new MissionDefinitionDocument.UnlockRuleData(
                        "vault",
                        "AND",
                        List.of(
                                new MissionDefinitionDocument.UnlockConditionData(
                                        "ITEM_USED",
                                        "brass-key"
                                )
                        )
                ),
                "must be one of NODE_COMPLETED"
        );
    }

    @Test
    void rejectsUnlockRuleWithoutConditions() {
        assertInvalidRule(
                new MissionDefinitionDocument.UnlockRuleData(
                        "vault",
                        "AND",
                        List.of()
                ),
                "conditions must contain at least one condition"
        );
    }

    private void assertInvalidRule(
            MissionDefinitionDocument.UnlockRuleData rule,
            String expectedMessage
    ) {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(validDocument(List.of(rule)))
        );

        assertTrue(
                exception.getMessage().contains(expectedMessage),
                exception.getMessage()
        );
    }

    private MissionDefinitionDocument collaborativeDocument(
            Integer requiredPlayers,
            List<MissionDefinitionDocument.ContributionData> contributions
    ) {
        MissionDefinitionDocument base = validDocument(List.of());

        MissionDefinitionDocument.PuzzleData puzzle =
                new MissionDefinitionDocument.PuzzleData(
                        "team-investigation",
                        "entry",
                        "Work together to investigate.",
                        null,
                        false,
                        List.of(),
                        PuzzleType.COLLABORATIVE,
                        null,
                        new MissionDefinitionDocument.CollaborativePuzzleConfiguration(
                                requiredPlayers,
                                contributions
                        )
                );

        return new MissionDefinitionDocument(
                base.schemaVersion(),
                base.mission(),
                base.nodes(),
                base.connections(),
                List.of(puzzle),
                base.evidence(),
                base.inventoryItems(),
                base.unlockRules()
        );
    }

    private MissionDefinitionDocument validDocument(
            List<MissionDefinitionDocument.UnlockRuleData> unlockRules
    ) {
        return new MissionDefinitionDocument(
                1,
                new MissionDefinitionDocument.MissionData(
                        "sample",
                        "Sample",
                        "A test mission.",
                        1
                ),
                List.of(
                        node("entry", true),
                        node("vault", false)
                ),
                List.of(
                        new MissionDefinitionDocument.ConnectionData(
                                "entry",
                                "vault"
                        )
                ),
                List.of(
                        new MissionDefinitionDocument.PuzzleData(
                                "archive-code",
                                "entry",
                                "What is the code?",
                                "B-1894",
                                false
                        )
                ),
                List.of(
                        new MissionDefinitionDocument.EvidenceData(
                                "catalogue-card",
                                "entry",
                                "Catalogue Card",
                                "A reference card."
                        )
                ),
                List.of(),
                unlockRules
        );
    }

    private MissionDefinitionDocument externalDataDocument(
            ExternalDataPuzzleConfiguration externalConfig
    ) {
        return new MissionDefinitionDocument(
                1,
                new MissionDefinitionDocument.MissionData(
                        "sample",
                        "Sample",
                        "A test mission.",
                        1
                ),
                List.of(
                        node("entry", true),
                        node("vault", false)
                ),
                List.of(
                        new MissionDefinitionDocument.ConnectionData(
                                "entry",
                                "vault"
                        )
                ),
                List.of(
                        new MissionDefinitionDocument.PuzzleData(
                                "napoleon",
                                "entry",
                                "Identify the historical figure.",
                                null,
                                false,
                                List.of(),
                                PuzzleType.EXTERNAL_DATA,
                                externalConfig
                        )
                ),
                List.of(),
                List.of(),
                List.of()
        );
    }

    @Test
    void acceptsCollaborativePuzzleWithValidSoloAlternative() {
        MissionDefinitionDocument base = validDocument(List.of());

        MissionDefinitionDocument.PuzzleData collaborative =
                new MissionDefinitionDocument.PuzzleData(
                        "team-gate",
                        "entry",
                        "Work together.",
                        null,
                        false,
                        List.of(),
                        PuzzleType.COLLABORATIVE,
                        null,
                        new MissionDefinitionDocument.CollaborativePuzzleConfiguration(
                                2,
                                List.of(
                                        new MissionDefinitionDocument.ContributionData("a", "QA?", "A"),
                                        new MissionDefinitionDocument.ContributionData("b", "QB?", "B")
                                )
                        ),
                        false,
                        "solo-gate"
                );

        MissionDefinitionDocument.PuzzleData alternative =
                new MissionDefinitionDocument.PuzzleData(
                        "solo-gate",
                        "entry",
                        "Solve solo.",
                        "SOLO",
                        false
                );

        MissionDefinitionDocument document = new MissionDefinitionDocument(
                base.schemaVersion(),
                base.mission(),
                base.nodes(),
                base.connections(),
                List.of(collaborative),
                base.evidence(),
                base.inventoryItems(),
                base.unlockRules(),
                List.of(alternative)
        );

        assertDoesNotThrow(() -> validator.validate(document));
    }

    @Test
    void rejectsUnknownSoloAlternativeReference() {
        MissionDefinitionDocument base = validDocument(List.of());

        MissionDefinitionDocument.PuzzleData collaborative =
                new MissionDefinitionDocument.PuzzleData(
                        "team-gate",
                        "entry",
                        "Work together.",
                        null,
                        false,
                        List.of(),
                        PuzzleType.COLLABORATIVE,
                        null,
                        new MissionDefinitionDocument.CollaborativePuzzleConfiguration(
                                2,
                                List.of(
                                        new MissionDefinitionDocument.ContributionData("a", "QA?", "A"),
                                        new MissionDefinitionDocument.ContributionData("b", "QB?", "B")
                                )
                        ),
                        false,
                        "missing-alternative"
                );

        MissionDefinitionDocument document = new MissionDefinitionDocument(
                base.schemaVersion(),
                base.mission(),
                base.nodes(),
                base.connections(),
                List.of(collaborative),
                base.evidence(),
                base.inventoryItems(),
                base.unlockRules(),
                List.of()
        );

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );

        assertTrue(exception.getMessage().contains("unknown alternative puzzle"));
    }

    @Test
    void rejectsCollaborativePuzzleInsideAlternativePuzzles() {
        MissionDefinitionDocument base = validDocument(List.of());

        MissionDefinitionDocument.PuzzleData badAlternative =
                new MissionDefinitionDocument.PuzzleData(
                        "bad-alt",
                        "entry",
                        "Cannot be collaborative.",
                        null,
                        false,
                        List.of(),
                        PuzzleType.COLLABORATIVE,
                        null,
                        null
                );

        MissionDefinitionDocument document = new MissionDefinitionDocument(
                base.schemaVersion(),
                base.mission(),
                base.nodes(),
                base.connections(),
                base.puzzles(),
                base.evidence(),
                base.inventoryItems(),
                base.unlockRules(),
                List.of(badAlternative)
        );

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );

        assertTrue(exception.getMessage().contains("must not be COLLABORATIVE"));
    }

    // ---------------------------------------------------------
    // Interaction definition validation tests
    // ---------------------------------------------------------

    @Test
    void acceptsValidInteractionDefinitionsForAllTargetTypes() {
        MissionDefinitionDocument document = documentWithInteractions(List.of(
                new MissionDefinitionDocument.InteractionData(
                        "int-puzzle",
                        "entry",
                        "archive.accession-plaque",
                        MissionDefinitionDocument.InteractionTargetType.PUZZLE,
                        "archive-code"
                ),
                new MissionDefinitionDocument.InteractionData(
                        "int-evidence",
                        "entry",
                        "archive.left-cabinet",
                        MissionDefinitionDocument.InteractionTargetType.EVIDENCE,
                        "catalogue-card"
                ),
                new MissionDefinitionDocument.InteractionData(
                        "int-item",
                        "entry",
                        "archive.central-counter",
                        MissionDefinitionDocument.InteractionTargetType.ITEM,
                        "brass-key"
                ),
                new MissionDefinitionDocument.InteractionData(
                        "int-vault-puzzle",
                        "vault",
                        "vault.security-panel",
                        MissionDefinitionDocument.InteractionTargetType.PUZZLE,
                        "vault-lock"
                )
        ));

        assertDoesNotThrow(() -> validator.validate(document));
    }

    @Test
    void acceptsSameAnchorUsedInDifferentNodesWithSameEnvironment() {
        MissionDefinitionDocument document = new MissionDefinitionDocument(
                2,
                new MissionDefinitionDocument.MissionData("sample-v2", "Sample V2", "Test", 1),
                List.of(
                        nodeWithEnvironment("office-a", true, "office"),
                        nodeWithEnvironment("office-b", false, "office")
                ),
                List.of(new MissionDefinitionDocument.ConnectionData("office-a", "office-b")),
                List.of(
                        new MissionDefinitionDocument.PuzzleData("puzzle-a", "office-a", "QA?", "A", false),
                        new MissionDefinitionDocument.PuzzleData("puzzle-b", "office-b", "QB?", "B", false)
                ),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(
                        new MissionDefinitionDocument.InteractionData(
                                "int-a",
                                "office-a",
                                "office.central-desk",
                                MissionDefinitionDocument.InteractionTargetType.PUZZLE,
                                "puzzle-a"
                        ),
                        new MissionDefinitionDocument.InteractionData(
                                "int-b",
                                "office-b",
                                "office.central-desk",
                                MissionDefinitionDocument.InteractionTargetType.PUZZLE,
                                "puzzle-b"
                        )
                )
        );

        assertDoesNotThrow(() -> validator.validate(document));
    }

    @Test
    void rejectsDuplicateInteractionKeys() {
        MissionDefinitionDocument document = documentWithInteractions(List.of(
                new MissionDefinitionDocument.InteractionData(
                        "dup-key",
                        "entry",
                        "archive.accession-plaque",
                        MissionDefinitionDocument.InteractionTargetType.PUZZLE,
                        "archive-code"
                ),
                new MissionDefinitionDocument.InteractionData(
                        "dup-key",
                        "entry",
                        "archive.left-cabinet",
                        MissionDefinitionDocument.InteractionTargetType.EVIDENCE,
                        "catalogue-card"
                )
        ));

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );

        assertTrue(exception.getMessage().contains("Duplicate interaction key"));
    }

    @Test
    void rejectsInteractionWithUnknownNode() {
        MissionDefinitionDocument document = documentWithInteractions(List.of(
                new MissionDefinitionDocument.InteractionData(
                        "int-bad-node",
                        "missing-room",
                        "archive.accession-plaque",
                        MissionDefinitionDocument.InteractionTargetType.PUZZLE,
                        "archive-code"
                )
        ));

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );

        assertTrue(exception.getMessage().contains("unknown node"));
        assertTrue(exception.getMessage().contains("missing-room"));
    }

    @Test
    void rejectsInteractionWithUnknownAnchor() {
        MissionDefinitionDocument document = documentWithInteractions(List.of(
                new MissionDefinitionDocument.InteractionData(
                        "int-bad-anchor",
                        "entry",
                        "archive.non-existent-object",
                        MissionDefinitionDocument.InteractionTargetType.PUZZLE,
                        "archive-code"
                )
        ));

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );

        assertTrue(exception.getMessage().contains("unknown anchor"));
        assertTrue(exception.getMessage().contains("archive.non-existent-object"));
    }

    @Test
    void rejectsInteractionWithAnchorBelongingToDifferentEnvironment() {
        MissionDefinitionDocument document = documentWithInteractions(List.of(
                new MissionDefinitionDocument.InteractionData(
                        "int-wrong-env-anchor",
                        "entry",
                        "office.central-desk",
                        MissionDefinitionDocument.InteractionTargetType.PUZZLE,
                        "archive-code"
                )
        ));

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );

        assertTrue(exception.getMessage().contains("unknown anchor"));
        assertTrue(exception.getMessage().contains("office.central-desk"));
    }

    @Test
    void rejectsInteractionWhenNodeHasNoDeclaredEnvironment() {
        MissionDefinitionDocument base = validDocument(List.of());

        MissionDefinitionDocument document = new MissionDefinitionDocument(
                base.schemaVersion(),
                base.mission(),
                base.nodes(),
                base.connections(),
                base.puzzles(),
                base.evidence(),
                base.inventoryItems(),
                base.unlockRules(),
                List.of(),
                List.of(
                        new MissionDefinitionDocument.InteractionData(
                                "int-no-env",
                                "entry",
                                "archive.accession-plaque",
                                MissionDefinitionDocument.InteractionTargetType.PUZZLE,
                                "archive-code"
                        )
                )
        );

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );

        assertTrue(exception.getMessage().contains("does not declare an environment"));
    }

    @Test
    void rejectsInteractionWithUnknownPuzzleTarget() {
        MissionDefinitionDocument document = documentWithInteractions(List.of(
                new MissionDefinitionDocument.InteractionData(
                        "int-missing-puzzle",
                        "entry",
                        "archive.accession-plaque",
                        MissionDefinitionDocument.InteractionTargetType.PUZZLE,
                        "missing-puzzle"
                )
        ));

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );

        assertTrue(exception.getMessage().contains("unknown puzzle"));
        assertTrue(exception.getMessage().contains("missing-puzzle"));
    }

    @Test
    void rejectsInteractionReferencingSoloAlternativePuzzle() {
        MissionDefinitionDocument base = documentWithInteractions(List.of());

        MissionDefinitionDocument.PuzzleData collaborative =
                new MissionDefinitionDocument.PuzzleData(
                        "team-gate",
                        "entry",
                        "Work together.",
                        null,
                        false,
                        List.of(),
                        PuzzleType.COLLABORATIVE,
                        null,
                        new MissionDefinitionDocument.CollaborativePuzzleConfiguration(
                                2,
                                List.of(
                                        new MissionDefinitionDocument.ContributionData("a", "QA?", "A"),
                                        new MissionDefinitionDocument.ContributionData("b", "QB?", "B")
                                )
                        ),
                        false,
                        "solo-gate"
                );

        MissionDefinitionDocument.PuzzleData alternative =
                new MissionDefinitionDocument.PuzzleData(
                        "solo-gate",
                        "entry",
                        "Solve solo.",
                        "SOLO",
                        false
                );

        MissionDefinitionDocument document = new MissionDefinitionDocument(
                base.schemaVersion(),
                base.mission(),
                base.nodes(),
                base.connections(),
                List.of(collaborative),
                base.evidence(),
                base.inventoryItems(),
                base.unlockRules(),
                List.of(alternative),
                List.of(
                        new MissionDefinitionDocument.InteractionData(
                                "int-alt-puzzle",
                                "entry",
                                "archive.accession-plaque",
                                MissionDefinitionDocument.InteractionTargetType.PUZZLE,
                                "solo-gate"
                        )
                )
        );

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );

        assertTrue(exception.getMessage().contains("original puzzle key"));
        assertTrue(exception.getMessage().contains("solo-gate"));
    }

    @Test
    void rejectsInteractionWithUnknownEvidenceTarget() {
        MissionDefinitionDocument document = documentWithInteractions(List.of(
                new MissionDefinitionDocument.InteractionData(
                        "int-missing-evidence",
                        "entry",
                        "archive.left-cabinet",
                        MissionDefinitionDocument.InteractionTargetType.EVIDENCE,
                        "missing-evidence"
                )
        ));

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );

        assertTrue(exception.getMessage().contains("unknown evidence"));
        assertTrue(exception.getMessage().contains("missing-evidence"));
    }

    @Test
    void rejectsInteractionWithUnknownInventoryItemTarget() {
        MissionDefinitionDocument document = documentWithInteractions(List.of(
                new MissionDefinitionDocument.InteractionData(
                        "int-missing-item",
                        "entry",
                        "archive.central-counter",
                        MissionDefinitionDocument.InteractionTargetType.ITEM,
                        "missing-item"
                )
        ));

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );

        assertTrue(exception.getMessage().contains("unknown inventory item"));
        assertTrue(exception.getMessage().contains("missing-item"));
    }

    @Test
    void rejectsInteractionWhenTargetBelongsToDifferentNode() {
        MissionDefinitionDocument document = documentWithInteractions(List.of(
                new MissionDefinitionDocument.InteractionData(
                        "int-cross-node",
                        "entry",
                        "archive.accession-plaque",
                        MissionDefinitionDocument.InteractionTargetType.PUZZLE,
                        "vault-lock"
                )
        ));

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );

        assertTrue(exception.getMessage().contains("belongs to node 'vault'"));
        assertTrue(exception.getMessage().contains("not 'entry'"));
    }

    @Test
    void rejectsDuplicateGameplayAssignmentsToSameAnchor() {
        MissionDefinitionDocument document = documentWithInteractions(List.of(
                new MissionDefinitionDocument.InteractionData(
                        "int-first",
                        "entry",
                        "archive.accession-plaque",
                        MissionDefinitionDocument.InteractionTargetType.PUZZLE,
                        "archive-code"
                ),
                new MissionDefinitionDocument.InteractionData(
                        "int-second",
                        "entry",
                        "archive.accession-plaque",
                        MissionDefinitionDocument.InteractionTargetType.EVIDENCE,
                        "catalogue-card"
                )
        ));

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );

        assertTrue(exception.getMessage().contains("Duplicate interaction assignment"));
        assertTrue(exception.getMessage().contains("archive.accession-plaque"));
    }

    @Test
    void rejectsInteractionWithInvalidOrMissingTargetType() {
        MissionDefinitionDocument document = documentWithInteractions(List.of(
                new MissionDefinitionDocument.InteractionData(
                        "int-null-type",
                        "entry",
                        "archive.accession-plaque",
                        null,
                        "archive-code"
                )
        ));

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> validator.validate(document)
        );

        assertTrue(exception.getMessage().contains("targetType is required"));
    }

    private MissionDefinitionDocument documentWithInteractions(
            List<MissionDefinitionDocument.InteractionData> interactions
    ) {
        return new MissionDefinitionDocument(
                2,
                new MissionDefinitionDocument.MissionData(
                        "sample-v2",
                        "Sample V2",
                        "A test mission with room environments and interactions.",
                        1
                ),
                List.of(
                        nodeWithEnvironment("entry", true, "archive"),
                        nodeWithEnvironment("vault", false, "vault")
                ),
                List.of(
                        new MissionDefinitionDocument.ConnectionData("entry", "vault")
                ),
                List.of(
                        new MissionDefinitionDocument.PuzzleData(
                                "archive-code",
                                "entry",
                                "What is the code?",
                                "B-1894",
                                false
                        ),
                        new MissionDefinitionDocument.PuzzleData(
                                "vault-lock",
                                "vault",
                                "What opens the vault?",
                                "OPEN",
                                true
                        )
                ),
                List.of(
                        new MissionDefinitionDocument.EvidenceData(
                                "catalogue-card",
                                "entry",
                                "Catalogue Card",
                                "A reference card."
                        )
                ),
                List.of(
                        new MissionDefinitionDocument.InventoryItemData(
                                "brass-key",
                                "entry",
                                "Brass Key",
                                "An old key."
                        )
                ),
                List.of(),
                List.of(),
                interactions
        );
    }

    private MissionDefinitionDocument.NodeData node(
            String key,
            boolean startNode
    ) {
        return new MissionDefinitionDocument.NodeData(
                key,
                key,
                "Description for " + key,
                new MissionDefinitionDocument.Position(50, 50),
                startNode
        );
    }

    private MissionDefinitionDocument.NodeData nodeWithEnvironment(
            String key,
            boolean startNode,
            String environment
    ) {
        return new MissionDefinitionDocument.NodeData(
                key,
                key,
                "Description for " + key,
                new MissionDefinitionDocument.Position(50, 50),
                startNode,
                environment
        );
    }
}
