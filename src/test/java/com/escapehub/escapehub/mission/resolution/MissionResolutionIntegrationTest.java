package com.escapehub.escapehub.mission.resolution;

import com.escapehub.escapehub.auth.security.CurrentUserRequestAttributes;
import com.escapehub.escapehub.mission.definition.entity.MissionVersion;
import com.escapehub.escapehub.mission.definition.importer.MissionDefinitionDocument;
import com.escapehub.escapehub.mission.definition.importer.MissionImportService;
import com.escapehub.escapehub.mission.definition.repository.MissionVersionRepository;
import com.escapehub.escapehub.mission.map.entity.MissionNode;
import com.escapehub.escapehub.mission.map.repository.MissionNodeRepository;
import com.escapehub.escapehub.mission.session.entity.MissionSession;
import com.escapehub.escapehub.mission.session.entity.MissionSessionStatus;
import com.escapehub.escapehub.mission.session.repository.SessionMemberRepository;
import com.escapehub.escapehub.mission.session.service.MissionSessionService;
import com.escapehub.escapehub.puzzle.entity.Puzzle;
import com.escapehub.escapehub.puzzle.entity.PuzzleType;
import com.escapehub.escapehub.puzzle.repository.PuzzleRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
class MissionResolutionIntegrationTest {

    private static final String CURRENT_USER = CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MissionImportService missionImportService;

    @Autowired
    private MissionVersionRepository missionVersionRepository;

    @Autowired
    private MissionNodeRepository nodeRepository;

    @Autowired
    private PuzzleRepository puzzleRepository;

    @Autowired
    private MissionSessionService missionSessionService;

    @Autowired
    private SessionMemberRepository sessionMemberRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    }

    @Test
    void soloAlternativeReplacesCollaborativePuzzleDrivesUnlockProgressionAndPreservesOriginalJson()
            throws Exception {

        String missionJson = missionWithSoloAlternativeAndOptionalCollaborative();
        ImportedFixture fixture = importMission(missionJson);

        UUID soloPlayer = UUID.randomUUID();
        UUID soloSessionId = startSoloSession(fixture, soloPlayer);

        UUID entryId = fixture.node("entry");
        UUID vaultId = fixture.node("vault");
        UUID collabGateId = fixture.puzzle("collab-gate");
        UUID optionalCollabId = fixture.puzzle("optional-collab");
        UUID soloAltId = fixture.puzzle("solo-gate-alt");
        UUID finalPuzzleId = fixture.puzzle("vault-final");

        // Solo mode exposes only the explicit solo alternative in entry (omits both collaborative puzzles).
        mockMvc.perform(get("/api/v1/sessions/{sessionId}/nodes/{nodeId}/puzzles", soloSessionId, entryId)
                        .requestAttr(CURRENT_USER, soloPlayer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(soloAltId.toString()))
                .andExpect(jsonPath("$[0].type").value("QUESTION"));

        // Direct requests to unavailable collaborative puzzles are rejected with 403 Forbidden.
        mockMvc.perform(post("/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/answer", soloSessionId, collabGateId)
                        .requestAttr(CURRENT_USER, soloPlayer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"1894\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/answer", soloSessionId, optionalCollabId)
                        .requestAttr(CURRENT_USER, soloPlayer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"1894\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/contribution", soloSessionId, collabGateId)
                        .requestAttr(CURRENT_USER, soloPlayer))
                .andExpect(status().isForbidden());

        // Vault starts locked because collab-gate has not been satisfied yet.
        mockMvc.perform(patch("/api/v1/sessions/{sessionId}/location", soloSessionId)
                        .requestAttr(CURRENT_USER, soloPlayer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetNodeId\":\"" + vaultId + "\"}"))
                .andExpect(status().isForbidden());

        // Solving the solo alternative satisfies the PUZZLE_SOLVED rule for collab-gate and completes entry.
        mockMvc.perform(post("/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/answer", soloSessionId, soloAltId)
                        .requestAttr(CURRENT_USER, soloPlayer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"SOLO-KEY\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.solved").value(true));

        // Now vault is unlocked and completable in Solo Mode.
        mockMvc.perform(patch("/api/v1/sessions/{sessionId}/location", soloSessionId)
                        .requestAttr(CURRENT_USER, soloPlayer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetNodeId\":\"" + vaultId + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentNodeId").value(vaultId.toString()));

        mockMvc.perform(post("/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/answer", soloSessionId, finalPuzzleId)
                        .requestAttr(CURRENT_USER, soloPlayer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"OPEN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.missionCompleted").value(true));

        // Team mode on the exact same mission version preserves the original collaborative puzzles
        // and blocks direct access to the solo alternative.
        UUID leader = UUID.randomUUID();
        UUID teammate = UUID.randomUUID();
        MissionSession teamSession = missionSessionService.startTeamSession(
                fixture.versionId(),
                UUID.randomUUID(),
                null,
                leader,
                List.of(leader, teammate)
        );

        mockMvc.perform(get("/api/v1/sessions/{sessionId}/nodes/{nodeId}/puzzles", teamSession.getId(), entryId)
                        .requestAttr(CURRENT_USER, leader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[?(@.id == '" + collabGateId + "')]").exists())
                .andExpect(jsonPath("$[?(@.id == '" + optionalCollabId + "')]").exists())
                .andExpect(jsonPath("$[?(@.id == '" + soloAltId + "')]").doesNotExist());

        mockMvc.perform(post("/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/answer", teamSession.getId(), soloAltId)
                        .requestAttr(CURRENT_USER, leader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"SOLO-KEY\"}"))
                .andExpect(status().isForbidden());

        // Original Mission JSON and puzzle types must remain completely unmodified.
        MissionVersion storedVersion = missionVersionRepository.findById(fixture.versionId()).orElseThrow();
        assertEquals(missionJson, storedVersion.getContentJson());

        Puzzle storedCollab = puzzleRepository.findById(collabGateId).orElseThrow();
        assertEquals(PuzzleType.COLLABORATIVE, storedCollab.getType());
        assertFalse(storedCollab.isAlternativeOnly());

        Puzzle storedAlt = puzzleRepository.findById(soloAltId).orElseThrow();
        assertEquals(PuzzleType.QUESTION, storedAlt.getType());
        assertTrue(storedAlt.isAlternativeOnly());
    }

    @Test
    void soloStartIsRejectedWhenMandatoryCollaborativePuzzleBlocksProgressionWithoutAlternative()
            throws Exception {

        ImportedFixture fixture = importMission(missionWithBlockingCollaborativePuzzle());
        UUID soloPlayer = UUID.randomUUID();

        mockMvc.perform(post("/api/v1/missions/{missionId}/sessions", fixture.missionId())
                        .requestAttr(CURRENT_USER, soloPlayer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "mode", "SOLO",
                                "missionVersionId", fixture.versionId().toString()
                        ))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").exists());

        assertFalse(sessionMemberRepository.existsByUserIdAndSessionStatus(
                soloPlayer,
                MissionSessionStatus.ACTIVE
        ));

        // Team mode can still start the same mission normally.
        UUID leader = UUID.randomUUID();
        UUID partner = UUID.randomUUID();
        MissionSession teamSession = missionSessionService.startTeamSession(
                fixture.versionId(),
                UUID.randomUUID(),
                null,
                leader,
                List.of(leader, partner)
        );
        assertEquals(MissionSessionStatus.ACTIVE, teamSession.getStatus());
    }

    @Test
    void soloStartSucceedsWhenAlternativeProgressionRouteBypassesMandatoryCollaborativeBranch()
            throws Exception {

        ImportedFixture fixture = importMission(missionWithAlternativeProgressionBranch());
        UUID soloPlayer = UUID.randomUUID();
        UUID soloSessionId = startSoloSession(fixture, soloPlayer);

        UUID teamWingId = fixture.node("team-wing");
        UUID soloWingId = fixture.node("solo-wing");
        UUID vaultId = fixture.node("vault");
        UUID entryId = fixture.node("entry");
        UUID teamPuzzleId = fixture.puzzle("team-branch-collab");
        UUID soloPuzzleId = fixture.puzzle("solo-branch-puzzle");
        UUID finalPuzzleId = fixture.puzzle("vault-final");

        // Visiting team-wing must not mark it COMPLETED (it contains an unresolved mandatory collaborative puzzle).
        String moveBody = mockMvc.perform(patch("/api/v1/sessions/{sessionId}/location", soloSessionId)
                        .requestAttr(CURRENT_USER, soloPlayer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetNodeId\":\"" + teamWingId + "\"}"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        List<String> teamWingStatuses = JsonPath.read(
                moveBody,
                "$.nodes[?(@.nodeKey == 'team-wing')].progressStatus"
        );
        assertEquals(List.of("IN_PROGRESS"), teamWingStatuses, "Unexpected map response: " + moveBody);

        // Direct access to the excluded collaborative puzzle is forbidden.
        mockMvc.perform(post("/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/answer", soloSessionId, teamPuzzleId)
                        .requestAttr(CURRENT_USER, soloPlayer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"anything\"}"))
                .andExpect(status().isForbidden());

        // Take the solo branch instead: entry -> solo-wing -> solve -> vault -> solve final.
        mockMvc.perform(patch("/api/v1/sessions/{sessionId}/location", soloSessionId)
                        .requestAttr(CURRENT_USER, soloPlayer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetNodeId\":\"" + entryId + "\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/sessions/{sessionId}/location", soloSessionId)
                        .requestAttr(CURRENT_USER, soloPlayer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetNodeId\":\"" + soloWingId + "\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/answer", soloSessionId, soloPuzzleId)
                        .requestAttr(CURRENT_USER, soloPlayer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"SOLO-OK\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.solved").value(true));

        mockMvc.perform(patch("/api/v1/sessions/{sessionId}/location", soloSessionId)
                        .requestAttr(CURRENT_USER, soloPlayer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetNodeId\":\"" + vaultId + "\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/answer", soloSessionId, finalPuzzleId)
                        .requestAttr(CURRENT_USER, soloPlayer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"DONE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.missionCompleted").value(true));
    }

    @Test
    void legacyMissionWithoutCollaborativeOrAlternativeFieldsWorksInSoloMode() throws Exception {
        ImportedFixture fixture = importMission(legacyMissionJson());
        UUID player = UUID.randomUUID();
        UUID sessionId = startSoloSession(fixture, player);

        mockMvc.perform(post("/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/answer",
                        sessionId, fixture.puzzle("legacy-final"))
                        .requestAttr(CURRENT_USER, player)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"LEGACY\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.missionCompleted").value(true));
    }

    private UUID startSoloSession(ImportedFixture fixture, UUID player) throws Exception {
        String body = mockMvc.perform(post("/api/v1/missions/{missionId}/sessions", fixture.missionId())
                        .requestAttr(CURRENT_USER, player)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "mode", "SOLO",
                                "missionVersionId", fixture.versionId().toString()
                        ))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        return UUID.fromString(JsonPath.read(body, "$.id"));
    }

    private ImportedFixture importMission(String json) {
        MissionDefinitionDocument doc = objectMapper.readValue(json, MissionDefinitionDocument.class);
        MissionVersion version = missionImportService.importMission(doc, json);

        List<MissionNode> nodes = nodeRepository.findByMissionVersionId(version.getId());
        Map<String, UUID> nodeIds = nodes.stream()
                .collect(Collectors.toMap(MissionNode::getNodeKey, MissionNode::getId));

        List<Puzzle> puzzles = puzzleRepository.findByNodeIdIn(nodeIds.values());
        Map<String, UUID> puzzleIds = puzzles.stream()
                .collect(Collectors.toMap(Puzzle::getPuzzleKey, Puzzle::getId));

        return new ImportedFixture(
                version.getMission().getId(),
                version.getId(),
                nodeIds,
                puzzleIds
        );
    }

    private String missionWithSoloAlternativeAndOptionalCollaborative() {
        String key = "res-alt-" + UUID.randomUUID();
        return """
                {
                  "schemaVersion": 1,
                  "mission": {
                    "key": "%s",
                    "title": "Solo Alternative Mission",
                    "description": "Tests solo alternative and optional collaborative omission.",
                    "versionNumber": 1
                  },
                  "nodes": [
                    { "key": "entry", "title": "Entry", "description": "Start", "position": { "x": 20, "y": 50 }, "startNode": true },
                    { "key": "vault", "title": "Vault", "description": "Finish", "position": { "x": 80, "y": 50 }, "startNode": false }
                  ],
                  "connections": [
                    { "from": "entry", "to": "vault" }
                  ],
                  "puzzles": [
                    {
                      "key": "collab-gate",
                      "node": "entry",
                      "type": "COLLABORATIVE",
                      "question": "Team gate puzzle",
                      "finalPuzzle": false,
                      "soloAlternative": "solo-gate-alt",
                      "collaborativeConfig": {
                        "requiredPlayers": 2,
                        "contributions": [
                          { "key": "part-a", "question": "Part A?", "correctAnswer": "A" },
                          { "key": "part-b", "question": "Part B?", "correctAnswer": "B" }
                        ]
                      }
                    },
                    {
                      "key": "optional-collab",
                      "node": "entry",
                      "type": "COLLABORATIVE",
                      "question": "Optional team bonus puzzle",
                      "finalPuzzle": false,
                      "optional": true,
                      "collaborativeConfig": {
                        "requiredPlayers": 2,
                        "contributions": [
                          { "key": "bonus-a", "question": "Bonus A?", "correctAnswer": "1" },
                          { "key": "bonus-b", "question": "Bonus B?", "correctAnswer": "2" }
                        ]
                      }
                    },
                    {
                      "key": "vault-final",
                      "node": "vault",
                      "question": "Open the vault",
                      "correctAnswer": "OPEN",
                      "finalPuzzle": true
                    }
                  ],
                  "alternativePuzzles": [
                    {
                      "key": "solo-gate-alt",
                      "node": "entry",
                      "type": "QUESTION",
                      "question": "Solo gate key?",
                      "correctAnswer": "SOLO-KEY",
                      "finalPuzzle": false
                    }
                  ],
                  "evidence": [],
                  "inventoryItems": [],
                  "unlockRules": [
                    {
                      "targetNode": "vault",
                      "operator": "AND",
                      "conditions": [
                        { "type": "PUZZLE_SOLVED", "reference": "collab-gate" },
                        { "type": "NODE_COMPLETED", "reference": "entry" }
                      ]
                    }
                  ]
                }
                """.formatted(key);
    }

    private String missionWithBlockingCollaborativePuzzle() {
        String key = "res-blocked-" + UUID.randomUUID();
        return """
                {
                  "schemaVersion": 1,
                  "mission": {
                    "key": "%s",
                    "title": "Team Only Mission",
                    "description": "Mandatory collaborative gate with no solo alternative.",
                    "versionNumber": 1
                  },
                  "nodes": [
                    { "key": "entry", "title": "Entry", "description": "Start", "position": { "x": 20, "y": 50 }, "startNode": true },
                    { "key": "vault", "title": "Vault", "description": "Finish", "position": { "x": 80, "y": 50 }, "startNode": false }
                  ],
                  "connections": [
                    { "from": "entry", "to": "vault" }
                  ],
                  "puzzles": [
                    {
                      "key": "mandatory-team-lock",
                      "node": "entry",
                      "type": "COLLABORATIVE",
                      "question": "Requires two players",
                      "finalPuzzle": false,
                      "collaborativeConfig": {
                        "requiredPlayers": 2,
                        "contributions": [
                          { "key": "p1", "question": "Q1", "correctAnswer": "A1" },
                          { "key": "p2", "question": "Q2", "correctAnswer": "A2" }
                        ]
                      }
                    },
                    {
                      "key": "vault-final",
                      "node": "vault",
                      "question": "Final?",
                      "correctAnswer": "DONE",
                      "finalPuzzle": true
                    }
                  ],
                  "evidence": [],
                  "inventoryItems": [],
                  "unlockRules": [
                    {
                      "targetNode": "vault",
                      "operator": "AND",
                      "conditions": [
                        { "type": "PUZZLE_SOLVED", "reference": "mandatory-team-lock" }
                      ]
                    }
                  ]
                }
                """.formatted(key);
    }

    private String missionWithAlternativeProgressionBranch() {
        String key = "res-branch-" + UUID.randomUUID();
        return """
                {
                  "schemaVersion": 1,
                  "mission": {
                    "key": "%s",
                    "title": "Branching Mission",
                    "description": "Vault unlocks via team-wing OR solo-wing.",
                    "versionNumber": 1
                  },
                  "nodes": [
                    { "key": "entry", "title": "Entry", "description": "Start", "position": { "x": 50, "y": 10 }, "startNode": true },
                    { "key": "team-wing", "title": "Team Wing", "description": "Co-op branch", "position": { "x": 20, "y": 50 }, "startNode": false },
                    { "key": "solo-wing", "title": "Solo Wing", "description": "Solo branch", "position": { "x": 80, "y": 50 }, "startNode": false },
                    { "key": "vault", "title": "Vault", "description": "Finish", "position": { "x": 50, "y": 90 }, "startNode": false }
                  ],
                  "connections": [
                    { "from": "entry", "to": "team-wing" },
                    { "from": "entry", "to": "solo-wing" },
                    { "from": "team-wing", "to": "vault" },
                    { "from": "solo-wing", "to": "vault" }
                  ],
                  "puzzles": [
                    {
                      "key": "team-branch-collab",
                      "node": "team-wing",
                      "type": "COLLABORATIVE",
                      "question": "Co-op wing lock",
                      "finalPuzzle": false,
                      "collaborativeConfig": {
                        "requiredPlayers": 2,
                        "contributions": [
                          { "key": "c1", "question": "C1?", "correctAnswer": "1" },
                          { "key": "c2", "question": "C2?", "correctAnswer": "2" }
                        ]
                      }
                    },
                    {
                      "key": "solo-branch-puzzle",
                      "node": "solo-wing",
                      "question": "Solo wing lock",
                      "correctAnswer": "SOLO-OK",
                      "finalPuzzle": false
                    },
                    {
                      "key": "vault-final",
                      "node": "vault",
                      "question": "Final?",
                      "correctAnswer": "DONE",
                      "finalPuzzle": true
                    }
                  ],
                  "evidence": [],
                  "inventoryItems": [],
                  "unlockRules": [
                    {
                      "targetNode": "vault",
                      "operator": "OR",
                      "conditions": [
                        { "type": "NODE_COMPLETED", "reference": "team-wing" },
                        { "type": "NODE_COMPLETED", "reference": "solo-wing" }
                      ]
                    }
                  ]
                }
                """.formatted(key);
    }

    private String legacyMissionJson() {
        String key = "res-legacy-" + UUID.randomUUID();
        return """
                {
                  "schemaVersion": 1,
                  "mission": {
                    "key": "%s",
                    "title": "Legacy Mission",
                    "description": "No collaborative or alternative puzzles.",
                    "versionNumber": 1
                  },
                  "nodes": [
                    { "key": "entry", "title": "Entry", "description": "Start", "position": { "x": 50, "y": 50 }, "startNode": true }
                  ],
                  "connections": [],
                  "puzzles": [
                    {
                      "key": "legacy-final",
                      "node": "entry",
                      "question": "Legacy?",
                      "correctAnswer": "LEGACY",
                      "finalPuzzle": true
                    }
                  ],
                  "evidence": [],
                  "inventoryItems": [],
                  "unlockRules": []
                }
                """.formatted(key);
    }

    private record ImportedFixture(
            UUID missionId,
            UUID versionId,
            Map<String, UUID> nodeIds,
            Map<String, UUID> puzzleIds
    ) {
        UUID node(String key) {
            return nodeIds.get(key);
        }

        UUID puzzle(String key) {
            return puzzleIds.get(key);
        }
    }
}