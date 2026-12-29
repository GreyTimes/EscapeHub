package com.escapehub.escapehub.mission.definition.importer;

import com.escapehub.escapehub.mission.definition.importer.MissionDefinitionDocument.InteractionData;
import com.escapehub.escapehub.mission.definition.importer.MissionDefinitionDocument.InteractionTargetType;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MissionInteractionDeserializationTest {

    private final ObjectMapper objectMapper = JsonMapper.builder().build();

    private static String missionJson(String interactions) {
        return """
                {
                  "schemaVersion": 2,
                  "mission": {
                    "key": "interaction-test",
                    "title": "Interaction Test Mission",
                    "description": "Tests interactive object assignments.",
                    "versionNumber": 1
                  },
                  "nodes": [
                    {
                      "key": "office",
                      "title": "Curator Office",
                      "description": "A quiet office.",
                      "environment": "OFFICE",
                      "position": { "x": 50, "y": 50 },
                      "startNode": true
                    }
                  ],
                  "connections": [],
                  "puzzles": [
                    {
                      "key": "curator-name",
                      "node": "office",
                      "question": "What surname appears on the letter?",
                      "correctAnswer": "Blackwood",
                      "finalPuzzle": true
                    }
                  ],
                  "evidence": [
                    {
                      "key": "signed-note",
                      "node": "office",
                      "title": "Signed Note",
                      "description": "Signed by Blackwood."
                    }
                  ],
                  "inventoryItems": [
                    {
                      "key": "brass-key",
                      "node": "office",
                      "title": "Brass Key",
                      "description": "A small brass key."
                    }
                  ],
                  "unlockRules": []%s
                }
                """.formatted(interactions);
    }

    private MissionDefinitionDocument read(String json) {
        return objectMapper.readValue(json, MissionDefinitionDocument.class);
    }

    @Test
    void deserializesInteractionsForEveryTargetType() {
        MissionDefinitionDocument document = read(missionJson("""
                ,
                  "interactions": [
                    {
                      "key": "office-desk",
                      "node": "office",
                      "anchor": "office.central-desk",
                      "targetType": "PUZZLE",
                      "targetKey": "curator-name"
                    },
                    {
                      "key": "office-document",
                      "node": "office",
                      "anchor": "office.desk-document",
                      "targetType": "EVIDENCE",
                      "targetKey": "signed-note"
                    },
                    {
                      "key": "office-cabinet",
                      "node": "office",
                      "anchor": "office.right-cabinet",
                      "targetType": "ITEM",
                      "targetKey": "brass-key"
                    }
                  ]
                """));

        List<InteractionData> interactions = document.interactions();

        assertEquals(3, interactions.size());

        InteractionData desk = interactions.get(0);
        assertEquals("office-desk", desk.key());
        assertEquals("office", desk.node());
        assertEquals("office.central-desk", desk.anchor());
        assertEquals(InteractionTargetType.PUZZLE, desk.targetType());
        assertEquals("curator-name", desk.targetKey());

        assertEquals(InteractionTargetType.EVIDENCE, interactions.get(1).targetType());
        assertEquals("signed-note", interactions.get(1).targetKey());

        assertEquals(InteractionTargetType.ITEM, interactions.get(2).targetType());
        assertEquals("brass-key", interactions.get(2).targetKey());
    }

    @Test
    void keepsTheOptionalInteractionDescription() {
        MissionDefinitionDocument document = read(missionJson("""
                ,
                  "interactions": [
                    {
                      "key": "office-desk",
                      "node": "office",
                      "anchor": "office.central-desk",
                      "targetType": "PUZZLE",
                      "targetKey": "curator-name",
                      "description": "Papers are scattered across the desk."
                    },
                    {
                      "key": "office-cabinet",
                      "node": "office",
                      "anchor": "office.right-cabinet",
                      "targetType": "ITEM",
                      "targetKey": "brass-key"
                    }
                  ]
                """));

        assertEquals(
                "Papers are scattered across the desk.",
                document.interactions().get(0).description()
        );
        assertNull(document.interactions().get(1).description());
    }

    @Test
    void keepsPuzzlesEvidenceAndItemsInTheirOwnSections() {
        MissionDefinitionDocument document = read(missionJson("""
                ,
                  "interactions": [
                    {
                      "key": "office-desk",
                      "node": "office",
                      "anchor": "office.central-desk",
                      "targetType": "PUZZLE",
                      "targetKey": "curator-name"
                    }
                  ]
                """));

        assertEquals(1, document.puzzles().size());
        assertEquals("curator-name", document.puzzles().getFirst().key());
        assertEquals(1, document.evidence().size());
        assertEquals(1, document.inventoryItems().size());
    }

    @Test
    void treatsAMissionWithoutInteractionsAsHavingNone() {
        MissionDefinitionDocument document = read(missionJson(""));

        assertTrue(document.interactions().isEmpty());
        assertEquals(1, document.puzzles().size());
    }

    @Test
    void treatsAnEmptyInteractionsSectionAsHavingNone() {
        MissionDefinitionDocument document = read(missionJson("""
                ,
                  "interactions": []
                """));

        assertTrue(document.interactions().isEmpty());
    }

    @Test
    void rejectsUnsupportedTargetTypes() {
        String json = missionJson("""
                ,
                  "interactions": [
                    {
                      "key": "office-door",
                      "node": "office",
                      "anchor": "office.central-desk",
                      "targetType": "DOOR",
                      "targetKey": "curator-name"
                    }
                  ]
                """);

        assertThrows(RuntimeException.class, () -> read(json));
    }

    @Test
    void olderConstructorsCreateDocumentsWithoutInteractions() {
        MissionDefinitionDocument withoutAlternatives = new MissionDefinitionDocument(
                1, null, List.of(), List.of(), List.of(), List.of(), List.of(), List.of()
        );
        MissionDefinitionDocument withAlternatives = new MissionDefinitionDocument(
                1, null, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()
        );

        assertTrue(withoutAlternatives.interactions().isEmpty());
        assertTrue(withAlternatives.interactions().isEmpty());
    }

    @Test
    void interactionWithoutDescriptionCanBeCreatedDirectly() {
        InteractionData interaction = new InteractionData(
                "office-desk",
                "office",
                "office.central-desk",
                InteractionTargetType.PUZZLE,
                "curator-name"
        );

        assertNull(interaction.description());
    }

    @Test
    void existingMissionFilesStillDeserializeWithoutInteractions() throws IOException {
        List<Path> files;

        try (Stream<Path> entries = Files.walk(Path.of("src", "main", "resources", "missions"))) {
            files = entries
                    .filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".json"))
                    .toList();
        }

        assertFalse(files.isEmpty());

        for (Path file : files) {
            MissionDefinitionDocument document = read(Files.readString(file));

            assertFalse(document.nodes().isEmpty(), file.toString());
            assertTrue(document.interactions() != null, file.toString());
        }
    }
}
