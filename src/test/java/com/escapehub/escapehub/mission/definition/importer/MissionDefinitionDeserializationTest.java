package com.escapehub.escapehub.mission.definition.importer;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class MissionDefinitionDeserializationTest {

    private final ObjectMapper objectMapper = JsonMapper.builder().build();

    @Test
    void deserializesExplicitEnvironmentInSchemaVersion2IndependentlyOfNodeKeyAndTitle() {
        String json = """
                {
                  "schemaVersion": 2,
                  "mission": {
                    "key": "env-test",
                    "title": "Environment Test Mission",
                    "description": "Tests explicit room environment deserialization.",
                    "versionNumber": 1
                  },
                  "nodes": [
                    {
                      "key": "room-alpha",
                      "title": "Mysterious Chamber",
                      "description": "A room whose key and title do not mention its environment.",
                      "environment": "OFFICE",
                      "position": {
                        "x": 80,
                        "y": 52
                      },
                      "startNode": true
                    }
                  ],
                  "connections": [],
                  "puzzles": [],
                  "evidence": [],
                  "inventoryItems": [],
                  "unlockRules": []
                }
                """;

        MissionDefinitionDocument document = objectMapper.readValue(
                json,
                MissionDefinitionDocument.class
        );

        assertEquals(2, document.schemaVersion());
        assertEquals(1, document.nodes().size());

        MissionDefinitionDocument.NodeData node = document.nodes().getFirst();
        assertEquals("room-alpha", node.key());
        assertEquals("Mysterious Chamber", node.title());
        assertEquals("OFFICE", node.environment());
        assertEquals(80, node.position().x());
        assertEquals(52, node.position().y());
        assertEquals(Boolean.TRUE, node.startNode());
    }

    @Test
    void deserializesRoomsWithDifferentEnvironments() {
        String json = """
                {
                  "schemaVersion": 2,
                  "mission": {
                    "key": "multi-env-mission",
                    "title": "Multi Environment Mission",
                    "description": "Rooms with distinct environments.",
                    "versionNumber": 1
                  },
                  "nodes": [
                    {
                      "key": "room-1",
                      "title": "First Room",
                      "description": "Entry room.",
                      "environment": "ARCHIVE",
                      "position": { "x": 10, "y": 20 },
                      "startNode": true
                    },
                    {
                      "key": "room-2",
                      "title": "Second Room",
                      "description": "Books room.",
                      "environment": "LIBRARY",
                      "position": { "x": 40, "y": 50 },
                      "startNode": false
                    },
                    {
                      "key": "room-3",
                      "title": "Third Room",
                      "description": "Desk room.",
                      "environment": "OFFICE",
                      "position": { "x": 70, "y": 50 },
                      "startNode": false
                    },
                    {
                      "key": "room-4",
                      "title": "Fourth Room",
                      "description": "Secure room.",
                      "environment": "VAULT",
                      "position": { "x": 85, "y": 85 },
                      "startNode": false
                    },
                    {
                      "key": "room-5",
                      "title": "Fifth Room",
                      "description": "Hallway.",
                      "environment": "NEUTRAL",
                      "position": { "x": 50, "y": 85 },
                      "startNode": false
                    }
                  ],
                  "connections": [],
                  "puzzles": [],
                  "evidence": [],
                  "inventoryItems": [],
                  "unlockRules": []
                }
                """;

        MissionDefinitionDocument document = objectMapper.readValue(
                json,
                MissionDefinitionDocument.class
        );

        assertEquals(5, document.nodes().size());
        assertEquals("ARCHIVE", document.nodes().get(0).environment());
        assertEquals("LIBRARY", document.nodes().get(1).environment());
        assertEquals("OFFICE", document.nodes().get(2).environment());
        assertEquals("VAULT", document.nodes().get(3).environment());
        assertEquals("NEUTRAL", document.nodes().get(4).environment());
    }

    @Test
    void deserializesLegacySchemaVersion1MissionWithoutEnvironmentProperty() {
        String json = """
                {
                  "schemaVersion": 1,
                  "mission": {
                    "key": "legacy-mission",
                    "title": "Legacy Mission",
                    "description": "Schema version 1 without environment.",
                    "versionNumber": 1
                  },
                  "nodes": [
                    {
                      "key": "entry",
                      "title": "Central Archive",
                      "description": "An old room.",
                      "position": { "x": 50, "y": 12 },
                      "startNode": true
                    }
                  ],
                  "connections": [],
                  "puzzles": [],
                  "evidence": [],
                  "inventoryItems": [],
                  "unlockRules": []
                }
                """;

        MissionDefinitionDocument document = objectMapper.readValue(
                json,
                MissionDefinitionDocument.class
        );

        assertEquals(1, document.schemaVersion());
        assertEquals(1, document.nodes().size());
        assertEquals("entry", document.nodes().getFirst().key());
        assertNull(document.nodes().getFirst().environment());
    }

    @Test
    void deserializesExistingSchemaVersion1MissionJsonFilesWithoutBreaking() throws IOException {
        Path missionFile = Path.of(
                "src", "main", "resources", "missions", "blackwood", "blackwood-case-v6.json"
        );

        MissionDefinitionDocument document = objectMapper.readValue(
                Files.readString(missionFile),
                MissionDefinitionDocument.class
        );

        assertEquals(1, document.schemaVersion());
        assertEquals("blackwood-case", document.mission().key());
        assertFalse(document.nodes().isEmpty());
        assertTrue(document.nodes().stream().allMatch(node -> node.environment() == null));
    }

    @Test
    void deserializesSchemaVersion2MissionWhenSomeRoomsOmitEnvironment() {
        String json = """
                {
                  "schemaVersion": 2,
                  "mission": {
                    "key": "mixed-env-mission",
                    "title": "Mixed Mission",
                    "description": "Some rooms have explicit environments.",
                    "versionNumber": 1
                  },
                  "nodes": [
                    {
                      "key": "room-with-env",
                      "title": "Office Wing",
                      "description": "Has an explicit environment.",
                      "environment": "office",
                      "position": { "x": 20, "y": 30 },
                      "startNode": true
                    },
                    {
                      "key": "room-without-env",
                      "title": "Corridor",
                      "description": "No explicit environment.",
                      "position": { "x": 60, "y": 30 },
                      "startNode": false
                    }
                  ],
                  "connections": [],
                  "puzzles": [],
                  "evidence": [],
                  "inventoryItems": [],
                  "unlockRules": []
                }
                """;

        MissionDefinitionDocument document = objectMapper.readValue(
                json,
                MissionDefinitionDocument.class
        );

        assertEquals("office", document.nodes().get(0).environment());
        assertNull(document.nodes().get(1).environment());
    }
}