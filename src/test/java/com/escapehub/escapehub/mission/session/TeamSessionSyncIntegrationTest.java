package com.escapehub.escapehub.mission.session;

import com.escapehub.escapehub.auth.security.CurrentUserRequestAttributes;
import com.escapehub.escapehub.evidence.entity.Evidence;
import com.escapehub.escapehub.evidence.repository.EvidenceRepository;
import com.escapehub.escapehub.mission.definition.entity.MissionVersion;
import com.escapehub.escapehub.mission.definition.importer.MissionDefinitionDocument;
import com.escapehub.escapehub.mission.definition.importer.MissionImportService;
import com.escapehub.escapehub.mission.map.entity.MissionNode;
import com.escapehub.escapehub.mission.map.repository.MissionNodeRepository;
import com.escapehub.escapehub.puzzle.entity.Puzzle;
import com.escapehub.escapehub.puzzle.repository.PuzzleRepository;
import com.escapehub.escapehub.user.entity.User;
import com.escapehub.escapehub.user.entity.UserRole;
import com.escapehub.escapehub.user.repository.UserRepository;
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
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
class TeamSessionSyncIntegrationTest {

    private static final String CURRENT_USER =
            CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MissionImportService missionImportService;

    @Autowired
    private MissionNodeRepository nodeRepository;

    @Autowired
    private PuzzleRepository puzzleRepository;

    @Autowired
    private EvidenceRepository evidenceRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    }

    @Test
    void lobbyUpdatesAndMissionStartAreSynchronizedBetweenLeaderAndTeammate()
            throws Exception {

        MissionFixture mission = importSimpleMission();
        User leader = createUser("Leader Alice");
        User partner = createUser("Partner Bob");

        // Leader creates team and lobby.
        String teamJson = mockMvc.perform(post("/api/v1/teams")
                        .requestAttr(CURRENT_USER, leader.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Sync Squad\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        UUID teamId = UUID.fromString(JsonPath.read(teamJson, "$.teamId"));
        String joinCode = JsonPath.read(teamJson, "$.joinCode");

        String lobbyJson = mockMvc.perform(post("/api/v1/teams/{teamId}/lobbies", teamId)
                        .requestAttr(CURRENT_USER, leader.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "missionVersionId", mission.versionId().toString()
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.members.length()").value(1))
                .andExpect(jsonPath("$.members[0].displayName").value("Leader Alice"))
                .andExpect(jsonPath("$.sessionId").doesNotExist())
                .andReturn().getResponse().getContentAsString();

        UUID lobbyId = UUID.fromString(JsonPath.read(lobbyJson, "$.id"));

        // Partner joins team and lobby.
        mockMvc.perform(post("/api/v1/teams/join")
                        .requestAttr(CURRENT_USER, partner.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("joinCode", joinCode))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/lobbies/{lobbyId}/join", lobbyId)
                        .requestAttr(CURRENT_USER, partner.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members.length()").value(2));

        // Leader polls lobby and immediately sees Partner Bob's displayName.
        mockMvc.perform(get("/api/v1/lobbies/{lobbyId}", lobbyId)
                        .requestAttr(CURRENT_USER, leader.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members.length()").value(2))
                .andExpect(jsonPath("$.members[0].displayName").value("Leader Alice"))
                .andExpect(jsonPath("$.members[1].displayName").value("Partner Bob"));

        // Leader starts mission.
        String startedSessionJson = mockMvc.perform(post("/api/v1/lobbies/{lobbyId}/start", lobbyId)
                        .requestAttr(CURRENT_USER, leader.getId()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        UUID sessionId = UUID.fromString(JsonPath.read(startedSessionJson, "$.id"));

        // Partner polls lobby and receives status=STARTED + sessionId to auto-enter session.
        mockMvc.perform(get("/api/v1/lobbies/{lobbyId}", lobbyId)
                        .requestAttr(CURRENT_USER, partner.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("STARTED"))
                .andExpect(jsonPath("$.sessionId").value(sessionId.toString()));

        mockMvc.perform(get("/api/v1/sessions/{sessionId}", sessionId)
                        .requestAttr(CURRENT_USER, partner.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(sessionId.toString()))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void sharedStateSynchronizesAcrossAttemptsUnlocksEvidenceReconnectionAndAbandonment()
            throws Exception {

        MissionFixture mission = importSimpleMission();
        User leader = createUser("Leader");
        User partner = createUser("Partner");

        UUID sessionId = startTeamMissionViaLobby(mission, leader, partner);

        // Baseline state version for partner.
        String initialState = mockMvc.perform(get("/api/v1/sessions/{sessionId}/state", sessionId)
                        .requestAttr(CURRENT_USER, partner.getId()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        long version0 = ((Number) JsonPath.read(initialState, "$.stateVersion")).longValue();

        // 1. Leader submits a WRONG answer -> stateVersion must advance so partner sees updated attemptsUsed.
        mockMvc.perform(post("/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/answer",
                        sessionId, mission.puzzle("entry-q"))
                        .requestAttr(CURRENT_USER, leader.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"WRONG\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correct").value(false));

        String afterWrong = mockMvc.perform(get("/api/v1/sessions/{sessionId}/state?sinceVersion=" + version0, sessionId)
                        .requestAttr(CURRENT_USER, partner.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasChanges").value(true))
                .andReturn().getResponse().getContentAsString();

        long version1 = ((Number) JsonPath.read(afterWrong, "$.stateVersion")).longValue();
        assertTrue(version1 > version0);

        mockMvc.perform(get("/api/v1/sessions/{sessionId}/nodes/{nodeId}/puzzles",
                        sessionId, mission.node("entry"))
                        .requestAttr(CURRENT_USER, partner.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].attemptsUsed").value(1));

        // 2. Leader solves entry puzzle -> unlocks vault for both players.
        mockMvc.perform(post("/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/answer",
                        sessionId, mission.puzzle("entry-q"))
                        .requestAttr(CURRENT_USER, leader.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"KEY\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.solved").value(true));

        String afterSolve = mockMvc.perform(get("/api/v1/sessions/{sessionId}/state?sinceVersion=" + version1, sessionId)
                        .requestAttr(CURRENT_USER, partner.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasChanges").value(true))
                .andReturn().getResponse().getContentAsString();

        long version2 = ((Number) JsonPath.read(afterSolve, "$.stateVersion")).longValue();

        // 3. Both move to vault; leader discovers evidence -> partner sees empty available evidence and updated journal.
        mockMvc.perform(patch("/api/v1/sessions/{sessionId}/location", sessionId)
                        .requestAttr(CURRENT_USER, leader.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetNodeId\":\"" + mission.node("vault") + "\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/sessions/{sessionId}/location", sessionId)
                        .requestAttr(CURRENT_USER, partner.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetNodeId\":\"" + mission.node("vault") + "\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/sessions/{sessionId}/evidence/{evidenceId}/discover",
                        sessionId, mission.evidence("vault-clue"))
                        .requestAttr(CURRENT_USER, leader.getId()))
                .andExpect(status().isCreated());

        String afterEvidence = mockMvc.perform(get("/api/v1/sessions/{sessionId}/state?sinceVersion=" + version2, sessionId)
                        .requestAttr(CURRENT_USER, partner.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasChanges").value(true))
                .andReturn().getResponse().getContentAsString();

        long version3 = ((Number) JsonPath.read(afterEvidence, "$.stateVersion")).longValue();

        mockMvc.perform(get("/api/v1/sessions/{sessionId}/nodes/{nodeId}/evidence",
                        sessionId, mission.node("vault"))
                        .requestAttr(CURRENT_USER, partner.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // 4. Reconnection check: partner fetches /sessions/active and sees consistent state.
        mockMvc.perform(get("/api/v1/sessions/active")
                        .requestAttr(CURRENT_USER, partner.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(sessionId.toString()));

        // 5. Leader abandons mission -> partner's state poll receives status=ABANDONED.
        mockMvc.perform(post("/api/v1/sessions/{sessionId}/abandon", sessionId)
                        .requestAttr(CURRENT_USER, leader.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ABANDONED"));

        mockMvc.perform(get("/api/v1/sessions/{sessionId}/state?sinceVersion=" + version3, sessionId)
                        .requestAttr(CURRENT_USER, partner.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasChanges").value(true))
                .andExpect(jsonPath("$.status").value("ABANDONED"));
    }

    @Test
    void soloModeRemainsUnaffectedByTeamSyncChanges() throws Exception {
        MissionFixture mission = importSimpleMission();
        User soloPlayer = createUser("Solo Detective");

        String sessionJson = mockMvc.perform(post("/api/v1/missions/{missionId}/sessions", mission.missionId())
                        .requestAttr(CURRENT_USER, soloPlayer.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "mode", "SOLO",
                                "missionVersionId", mission.versionId().toString()
                        ))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        UUID sessionId = UUID.fromString(JsonPath.read(sessionJson, "$.id"));

        mockMvc.perform(post("/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/answer",
                        sessionId, mission.puzzle("entry-q"))
                        .requestAttr(CURRENT_USER, soloPlayer.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"KEY\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.solved").value(true));

        mockMvc.perform(patch("/api/v1/sessions/{sessionId}/location", sessionId)
                        .requestAttr(CURRENT_USER, soloPlayer.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetNodeId\":\"" + mission.node("vault") + "\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/sessions/{sessionId}/evidence/{evidenceId}/discover",
                        sessionId, mission.evidence("vault-clue"))
                        .requestAttr(CURRENT_USER, soloPlayer.getId()))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/answer",
                        sessionId, mission.puzzle("vault-final"))
                        .requestAttr(CURRENT_USER, soloPlayer.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"FINAL\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.missionCompleted").value(true));
    }

    private UUID startTeamMissionViaLobby(MissionFixture mission, User leader, User partner)
            throws Exception {
        String teamJson = mockMvc.perform(post("/api/v1/teams")
                        .requestAttr(CURRENT_USER, leader.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Team " + UUID.randomUUID().toString().substring(0, 6) + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        UUID teamId = UUID.fromString(JsonPath.read(teamJson, "$.teamId"));
        String joinCode = JsonPath.read(teamJson, "$.joinCode");

        String lobbyJson = mockMvc.perform(post("/api/v1/teams/{teamId}/lobbies", teamId)
                        .requestAttr(CURRENT_USER, leader.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "missionVersionId", mission.versionId().toString()
                        ))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        UUID lobbyId = UUID.fromString(JsonPath.read(lobbyJson, "$.id"));

        mockMvc.perform(post("/api/v1/teams/join")
                        .requestAttr(CURRENT_USER, partner.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("joinCode", joinCode))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/lobbies/{lobbyId}/join", lobbyId)
                        .requestAttr(CURRENT_USER, partner.getId()))
                .andExpect(status().isOk());

        String sessionJson = mockMvc.perform(post("/api/v1/lobbies/{lobbyId}/start", lobbyId)
                        .requestAttr(CURRENT_USER, leader.getId()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        return UUID.fromString(JsonPath.read(sessionJson, "$.id"));
    }

    private User createUser(String displayName) {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        User user = new User(
                "sync_" + suffix,
                "sync_" + suffix + "@example.com",
                "hashed-password",
                displayName,
                UserRole.PLAYER
        );
        return userRepository.saveAndFlush(user);
    }

    private MissionFixture importSimpleMission() {
        String key = "sync-mission-" + UUID.randomUUID();
        String json = """
                {
                  "schemaVersion": 1,
                  "mission": {
                    "key": "%s",
                    "title": "Sync Test Mission",
                    "description": "Mission for team synchronization tests.",
                    "versionNumber": 1
                  },
                  "nodes": [
                    { "key": "entry", "title": "Entry", "description": "Start", "position": { "x": 25, "y": 50 }, "startNode": true },
                    { "key": "vault", "title": "Vault", "description": "End", "position": { "x": 75, "y": 50 }, "startNode": false }
                  ],
                  "connections": [
                    { "from": "entry", "to": "vault" }
                  ],
                  "puzzles": [
                    { "key": "entry-q", "node": "entry", "question": "Entry code?", "correctAnswer": "KEY", "finalPuzzle": false },
                    { "key": "vault-final", "node": "vault", "question": "Final code?", "correctAnswer": "FINAL", "finalPuzzle": true, "requiredEvidence": ["vault-clue"] }
                  ],
                  "evidence": [
                    { "key": "vault-clue", "node": "vault", "title": "Vault Clue", "description": "A key clue." }
                  ],
                  "inventoryItems": [],
                  "unlockRules": [
                    {
                      "targetNode": "vault",
                      "operator": "AND",
                      "conditions": [
                        { "type": "PUZZLE_SOLVED", "reference": "entry-q" }
                      ]
                    }
                  ]
                }
                """.formatted(key);

        MissionDefinitionDocument doc = objectMapper.readValue(json, MissionDefinitionDocument.class);
        MissionVersion version = missionImportService.importMission(doc, json);

        List<MissionNode> nodes = nodeRepository.findByMissionVersionId(version.getId());
        Map<String, UUID> nodeIds = nodes.stream()
                .collect(Collectors.toMap(MissionNode::getNodeKey, MissionNode::getId));
        Map<String, UUID> puzzleIds = puzzleRepository.findByNodeIdIn(nodeIds.values()).stream()
                .collect(Collectors.toMap(Puzzle::getPuzzleKey, Puzzle::getId));
        Map<String, UUID> evidenceIds = evidenceRepository.findByNodeIdIn(nodeIds.values()).stream()
                .collect(Collectors.toMap(Evidence::getEvidenceKey, Evidence::getId));

        return new MissionFixture(
                version.getMission().getId(),
                version.getId(),
                nodeIds,
                puzzleIds,
                evidenceIds
        );
    }

    private record MissionFixture(
            UUID missionId,
            UUID versionId,
            Map<String, UUID> nodeIds,
            Map<String, UUID> puzzleIds,
            Map<String, UUID> evidenceIds
    ) {
        UUID node(String key) { return nodeIds.get(key); }
        UUID puzzle(String key) { return puzzleIds.get(key); }
        UUID evidence(String key) { return evidenceIds.get(key); }
    }
}