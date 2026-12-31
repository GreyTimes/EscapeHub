package com.escapehub.escapehub.mission.definition;

import com.escapehub.escapehub.mission.definition.importer.MissionDefinitionDocument;
import com.escapehub.escapehub.mission.definition.importer.MissionDefinitionDocument.CollaborativePuzzleConfiguration;
import com.escapehub.escapehub.mission.definition.importer.MissionDefinitionDocument.ContributionData;
import com.escapehub.escapehub.mission.definition.importer.MissionDefinitionDocument.EvidenceData;
import com.escapehub.escapehub.mission.definition.importer.MissionDefinitionDocument.InventoryItemData;
import com.escapehub.escapehub.mission.definition.importer.MissionDefinitionDocument.MissionData;
import com.escapehub.escapehub.mission.definition.importer.MissionDefinitionDocument.NodeData;
import com.escapehub.escapehub.mission.definition.importer.MissionDefinitionDocument.Position;
import com.escapehub.escapehub.mission.definition.importer.MissionDefinitionDocument.PuzzleData;
import com.escapehub.escapehub.puzzle.entity.PuzzleType;
import com.escapehub.escapehub.puzzle.handler.ExternalDataPuzzleConfiguration;
import com.escapehub.escapehub.puzzle.handler.ExternalDataPuzzleConfiguration.ExternalSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MissionClueCoverageTest {

    private static final List<Path> MISSION_DIRECTORIES = List.of(
            Path.of("src", "main", "resources", "missions"),
            Path.of("src", "test", "resources", "missions")
    );

    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    static Stream<Path> missionFiles() throws IOException {
        List<Path> files = new ArrayList<>();

        for (Path directory : MISSION_DIRECTORIES) {
            if (!Files.isDirectory(directory)) {
                continue;
            }

            try (Stream<Path> entries = Files.walk(directory)) {
                entries
                        .filter(Files::isRegularFile)
                        .filter(path ->
                                path.getFileName().toString().endsWith(".json"))
                        .sorted()
                        .forEach(files::add);
            }
        }

        return files.stream();
    }

    @Test
    void missionFilesAreFound() throws IOException {
        assertFalse(missionFiles().toList().isEmpty(), "No mission files were found");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("missionFiles")
    void everyPuzzleHasTheInformationNeededToSolveIt(Path file) throws IOException {
        MissionDefinitionDocument mission = MAPPER.readValue(
                Files.readString(file),
                MissionDefinitionDocument.class
        );

        List<String> problems = findProblems(mission);

        assertTrue(
                problems.isEmpty(),
                () -> file.getFileName() + " has puzzles that cannot be solved:\n" + String.join("\n", problems)
        );
    }

    @Test
    void acceptsAMissionWhoseAnswersAreGivenInTheRooms() {
        MissionDefinitionDocument mission = mission(
                List.of(
                        new PuzzleData("plaque", "hall", "What code is on the plaque?", "B-1894", false),
                        new PuzzleData("letter", "hall", "Which letter starts the code?", "B", false),
                        new PuzzleData("final", "hall", "Enter YEAR-NAME.", "1894-ASHFORD", true)
                ),
                List.of(new EvidenceData("note", "hall", "Note", "The note is signed by Ashford."))
        );

        assertTrue(findProblems(mission).isEmpty(), () -> String.join("\n", findProblems(mission)));
    }

    @Test
    void reportsAnAnswerThatNoRoomEvidenceOrItemMentions() {
        MissionDefinitionDocument mission = mission(
                List.of(new PuzzleData("final", "hall", "What year was the hall built?", "1923", true)),
                List.of()
        );

        assertTrue(findProblems(mission).stream().anyMatch(problem -> problem.contains("'final'")));
    }

    @Test
    void reportsASingleLetterAnswerThatOnlyAppearsAsAWord() {
        MissionDefinitionDocument mission = mission(
                List.of(new PuzzleData("final", "hall", "Which letter starts the code?", "A", true)),
                List.of()
        );

        assertTrue(findProblems(mission).stream().anyMatch(problem -> problem.contains("'final'")));
    }

    @Test
    void reportsACombinedAnswerWithAMissingPart() {
        MissionDefinitionDocument mission = mission(
                List.of(new PuzzleData("final", "hall", "Enter YEAR-NAME.", "1894-HARGREAVE", true)),
                List.of()
        );

        assertTrue(findProblems(mission).stream().anyMatch(problem -> problem.contains("'final'")));
    }

    @Test
    void reportsAnExternalPuzzleThatNeverSaysWhatToSearchFor() {
        PuzzleData external = new PuzzleData(
                "external",
                "hall",
                "Who wrote the book on the desk?",
                null,
                false,
                null,
                PuzzleType.EXTERNAL_DATA,
                new ExternalDataPuzzleConfiguration(
                        ExternalSource.OPEN_LIBRARY,
                        "Moonstone Collins",
                        "Wilkie Collins",
                        List.of(),
                        true
                ),
                null,
                false,
                null,
                null
        );

        MissionDefinitionDocument mission = mission(
                List.of(external, new PuzzleData("final", "hall", "What code?", "B-1894", true)),
                List.of()
        );

        assertTrue(findProblems(mission).stream().anyMatch(problem -> problem.contains("'external'")));
    }

    @Test
    void reportsACollaborativeContributionWithoutAClue() {
        PuzzleData collaborative = new PuzzleData(
                "seal",
                "hall",
                "Open the seal together.",
                null,
                false,
                null,
                PuzzleType.COLLABORATIVE,
                null,
                new CollaborativePuzzleConfiguration(
                        2,
                        List.of(
                                new ContributionData("code", "What code is on the plaque?", "B-1894"),
                                new ContributionData("item", "What lies in the drawer?", "Silver Ring")
                        )
                ),
                false,
                null,
                null
        );

        MissionDefinitionDocument mission = mission(
                List.of(collaborative, new PuzzleData("final", "hall", "What code?", "B-1894", true)),
                List.of()
        );

        List<String> problems = findProblems(mission);

        assertTrue(problems.stream().anyMatch(problem -> problem.contains("'item'")));
        assertTrue(problems.stream().noneMatch(problem -> problem.contains("'code'")));
    }

    @Test
    void reportsReferencesToRoomsOrEvidenceThatDoNotExist() {
        MissionDefinitionDocument mission = mission(
                List.of(
                        new PuzzleData("lost", "cellar", "What code?", "B-1894", false),
                        new PuzzleData("final", "hall", "What code?", "B-1894", true, List.of("missing-card"))
                ),
                List.of()
        );

        List<String> problems = findProblems(mission);

        assertTrue(problems.stream().anyMatch(problem -> problem.contains("'cellar'")));
        assertTrue(problems.stream().anyMatch(problem -> problem.contains("'missing-card'")));
    }

    private static MissionDefinitionDocument mission(List<PuzzleData> puzzles, List<EvidenceData> evidence) {
        return new MissionDefinitionDocument(
                1,
                new MissionData("test", "Test Mission", "A test mission.", 1),
                List.of(new NodeData(
                        "hall",
                        "Hall",
                        "A plaque above the door shows the code B-1894. A drawer holds an old brass key.",
                        new Position(50, 50),
                        true
                )),
                List.of(),
                puzzles,
                evidence,
                List.of(),
                List.of()
        );
    }

    static List<String> findProblems(MissionDefinitionDocument mission) {
        List<String> problems = new ArrayList<>();

        List<NodeData> nodes = orEmpty(mission.nodes());
        List<EvidenceData> evidence = orEmpty(mission.evidence());
        List<InventoryItemData> items = orEmpty(mission.inventoryItems());

        List<PuzzleData> puzzles = new ArrayList<>(orEmpty(mission.puzzles()));
        puzzles.addAll(orEmpty(mission.alternativePuzzles()));

        Set<String> nodeKeys = nodes.stream().map(NodeData::key).collect(Collectors.toSet());
        Set<String> evidenceKeys = evidence.stream().map(EvidenceData::key).collect(Collectors.toSet());
        Set<String> puzzleKeys = puzzles.stream().map(PuzzleData::key).collect(Collectors.toSet());

        List<String> clues = new ArrayList<>();

        for (NodeData node : nodes) {
            clues.add(node.description());
        }

        for (EvidenceData entry : evidence) {
            clues.add(entry.title());
            clues.add(entry.description());
        }

        for (InventoryItemData item : items) {
            clues.add(item.title());
            clues.add(item.description());
        }

        long finalPuzzles = orEmpty(mission.puzzles()).stream()
                .filter(puzzle -> Boolean.TRUE.equals(puzzle.finalPuzzle()))
                .count();

        if (finalPuzzles != 1) {
            problems.add("the mission must have exactly one final puzzle but has " + finalPuzzles);
        }

        for (PuzzleData puzzle : puzzles) {
            String label = "puzzle '" + puzzle.key() + "'";

            if (!nodeKeys.contains(puzzle.node())) {
                problems.add(label + " is placed in unknown room '" + puzzle.node() + "'");
            }

            for (String reference : orEmpty(puzzle.requiredEvidence())) {
                if (!evidenceKeys.contains(reference)) {
                    problems.add(label + " requires unknown evidence '" + reference + "'");
                }
            }

            for (String reference : orEmpty(puzzle.requiresPuzzles())) {
                if (!puzzleKeys.contains(reference)) {
                    problems.add(label + " depends on unknown puzzle '" + reference + "'");
                }
            }

            if (puzzle.type() == PuzzleType.EXTERNAL_DATA) {
                checkExternalPuzzle(puzzle, label, clues, problems);
            } else if (puzzle.type() == PuzzleType.COLLABORATIVE) {
                checkCollaborativePuzzle(puzzle, label, clues, problems);
            } else {
                checkAnswer(label, puzzle.correctAnswer(), clues, problems);
            }
        }

        return problems;
    }

    private static void checkExternalPuzzle(
            PuzzleData puzzle,
            String label,
            List<String> clues,
            List<String> problems
    ) {
        ExternalDataPuzzleConfiguration config = puzzle.externalConfig();

        if (config == null) {
            problems.add(label + " has no external data configuration");
            return;
        }

        if (config.source() == null) {
            problems.add(label + " has no external data source");
        }

        if (isBlank(config.query())) {
            problems.add(label + " has no external search query");
        }

        if (isBlank(config.expectedAnswer())) {
            problems.add(label + " has no expected external answer");
        }

        Set<String> hintWords = new HashSet<>(tokens(puzzle.question()));

        for (String clue : clues) {
            hintWords.addAll(tokens(clue));
        }

        List<String> missingWords = tokens(config.query()).stream()
                .filter(word -> !hintWords.contains(word))
                .toList();

        if (!missingWords.isEmpty()) {
            problems.add(label + " never tells the player to search for " + missingWords);
        }

        if (!isBlank(puzzle.correctAnswer()) && !config.matches(puzzle.correctAnswer())) {
            problems.add(label + " has a correct answer that its external data check rejects");
        }
    }

    private static void checkCollaborativePuzzle(
            PuzzleData puzzle,
            String label,
            List<String> clues,
            List<String> problems
    ) {
        CollaborativePuzzleConfiguration config = puzzle.collaborativeConfig();

        if (config == null || orEmpty(config.contributions()).isEmpty()) {
            problems.add(label + " has no contributions for the players");
            return;
        }

        for (ContributionData contribution : config.contributions()) {
            checkAnswer(
                    label + " contribution '" + contribution.key() + "'",
                    contribution.correctAnswer(),
                    clues,
                    problems
            );
        }
    }

    private static void checkAnswer(String label, String answer, List<String> clues, List<String> problems) {
        if (isBlank(answer)) {
            problems.add(label + " has no correct answer");
            return;
        }

        if (!isFindable(answer, clues)) {
            problems.add(label + " expects '" + answer + "' but no room, evidence or item mentions it");
        }
    }

    static boolean isFindable(String answer, List<String> clues) {
        String trimmed = answer.trim();
        List<String> texts = clues.stream().filter(Objects::nonNull).toList();

        if (trimmed.length() == 1) {
            Pattern codeStart = Pattern.compile(
                    "(?<![\\p{L}\\p{N}])" + Pattern.quote(trimmed) + "-?\\d",
                    Pattern.CASE_INSENSITIVE
            );

            return texts.stream().anyMatch(text -> codeStart.matcher(text).find());
        }

        List<List<String>> clueTokens = texts.stream().map(MissionClueCoverageTest::tokens).toList();

        if (clueTokens.stream().anyMatch(words -> containsSequence(words, tokens(trimmed)))) {
            return true;
        }

        String[] parts = trimmed.split("\\s*-\\s*");

        if (parts.length < 2) {
            return false;
        }

        for (String part : parts) {
            List<String> partTokens = tokens(part);

            if (partTokens.isEmpty() || clueTokens.stream().noneMatch(words -> containsSequence(words, partTokens))) {
                return false;
            }
        }

        return true;
    }

    private static List<String> tokens(String text) {
        if (text == null) {
            return List.of();
        }

        return Arrays.stream(text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+"))
                .filter(token -> !token.isEmpty())
                .toList();
    }

    private static boolean containsSequence(List<String> words, List<String> sequence) {
        if (sequence.isEmpty() || sequence.size() > words.size()) {
            return false;
        }

        for (int start = 0; start <= words.size() - sequence.size(); start++) {
            if (words.subList(start, start + sequence.size()).equals(sequence)) {
                return true;
            }
        }

        return false;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static <T> List<T> orEmpty(List<T> values) {
        return values == null ? List.of() : values;
    }
}
