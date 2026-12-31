package com.escapehub.escapehub.mission.acceptance;

import com.escapehub.escapehub.auth.security.CurrentUserRequestAttributes;
import com.escapehub.escapehub.evidence.entity.Evidence;
import com.escapehub.escapehub.evidence.repository.EvidenceRepository;
import com.escapehub.escapehub.evidence.session.SessionEvidenceDiscoveryRepository;
import com.escapehub.escapehub.integration.openlibrary.client.OpenLibraryClient;
import com.escapehub.escapehub.integration.openlibrary.dto.OpenLibraryApiSearchResponse;
import com.escapehub.escapehub.integration.openlibrary.exception.OpenLibraryIntegrationException;
import com.escapehub.escapehub.integration.snapshot.ExternalDataSnapshotRepository;
import com.escapehub.escapehub.integration.wikidata.client.WikidataClient;
import com.escapehub.escapehub.integration.wikidata.dto.WikidataApiSearchResponse;
import com.escapehub.escapehub.integration.wikidata.exception.WikidataIntegrationException;
import com.escapehub.escapehub.mission.definition.entity.MissionVersion;
import com.escapehub.escapehub.mission.definition.importer.MissionDefinitionDocument;
import com.escapehub.escapehub.mission.definition.importer.MissionImportService;
import com.escapehub.escapehub.mission.map.entity.MissionNode;
import com.escapehub.escapehub.mission.map.repository.MissionNodeRepository;
import com.escapehub.escapehub.mission.progression.entity.SessionNodeProgress;
import com.escapehub.escapehub.mission.progression.repository.SessionNodeProgressRepository;
import com.escapehub.escapehub.mission.session.service.MissionSessionService;
import com.escapehub.escapehub.puzzle.entity.Puzzle;
import com.escapehub.escapehub.puzzle.repository.PuzzleRepository;
import com.escapehub.escapehub.puzzle.repository.SessionPuzzleProgressRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@Tag("acceptance")
abstract class AcceptanceTestSupport {

    static final String CURRENT_USER = CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE;

    static final String MISSION_RESOURCE = "missions/non-linear-acceptance-mission.json";
    static final String DEPENDENCY_MISSION_RESOURCE =
            "missions/puzzle-dependencies-mission.json";
    static final String MISSION_KEY_IN_RESOURCE = "\"key\": \"non-linear-acceptance\"";

    static final String WIKIDATA_FIXTURE = "fixtures/acceptance/wikidata-search-arthur-conan-doyle.json";
    static final String WIKIDATA_UNRELATED_FIXTURE = "fixtures/acceptance/wikidata-search-unrelated.json";
    static final String OPEN_LIBRARY_FIXTURE = "fixtures/acceptance/openlibrary-search-hound-of-the-baskervilles.json";
    static final String OPEN_LIBRARY_EMPTY_FIXTURE = "fixtures/acceptance/openlibrary-search-empty.json";

    static final String FOYER = "foyer";
    static final String ARCHIVE = "archive";
    static final String STUDY = "study";
    static final String VAULT = "vault";

    static final String FOYER_PUZZLE = "foyer-plaque";
    static final String ARCHIVE_PUZZLE = "archive-author";
    static final String STUDY_PUZZLE = "study-book";
    static final String FINAL_PUZZLE = "vault-final";

    static final String LEDGER = "archive-ledger";
    static final String LETTER = "study-letter";

    static final String FOYER_ANSWER = "1887";
    static final String ARCHIVE_ANSWER = "q35610";
    static final String STUDY_ANSWER = "Arthur Conan Doyle";
    static final String FINAL_ANSWER = "baskerville-1887";

    @MockitoBean
    protected WikidataClient wikidataClient;

    @MockitoBean
    protected OpenLibraryClient openLibraryClient;

    @Autowired
    protected WebApplicationContext webApplicationContext;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected MissionImportService missionImportService;

    @Autowired
    protected MissionSessionService missionSessionService;

    @Autowired
    protected MissionNodeRepository nodeRepository;

    @Autowired
    protected PuzzleRepository puzzleRepository;

    @Autowired
    protected EvidenceRepository evidenceRepository;

    @Autowired
    protected SessionNodeProgressRepository nodeProgressRepository;

    @Autowired
    protected SessionPuzzleProgressRepository puzzleProgressRepository;

    @Autowired
    protected SessionEvidenceDiscoveryRepository discoveryRepository;

    @Autowired
    protected ExternalDataSnapshotRepository snapshotRepository;

    protected MockMvc mockMvc;

    @BeforeEach
    void setUpMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    }

    protected record ImportedMission(
            UUID missionId,
            UUID versionId,
            String sourceJson,
            Map<String, UUID> nodeIds,
            Map<String, UUID> puzzleIds,
            Map<String, UUID> evidenceIds
    ) {
        UUID node(String key) {
            return require(nodeIds, key);
        }

        UUID puzzle(String key) {
            return require(puzzleIds, key);
        }

        UUID evidence(String key) {
            return require(evidenceIds, key);
        }

        private static UUID require(Map<String, UUID> ids, String key) {
            UUID id = ids.get(key);
            if (id == null) {
                throw new IllegalArgumentException("Unknown key in acceptance mission: " + key);
            }
            return id;
        }
    }

    protected record NodeState(String progressStatus, boolean unlocked) {
    }

    protected void externalApisReturnFixtures() {
        wikidataReturns(WIKIDATA_FIXTURE);
        openLibraryReturns(OPEN_LIBRARY_FIXTURE);
    }

    protected void wikidataReturns(String fixture) {
        doReturn(readJson(fixture, WikidataApiSearchResponse.class))
                .when(wikidataClient).searchEntities(anyString(), anyString(), anyInt());
    }

    protected void openLibraryReturns(String fixture) {
        doReturn(readJson(fixture, OpenLibraryApiSearchResponse.class))
                .when(openLibraryClient).searchBooks(anyString(), anyInt());
    }

    protected void wikidataIsUnavailable() {
        doThrow(new WikidataIntegrationException(
                "Wikidata search API request timed out or failed to connect."
        )).when(wikidataClient).searchEntities(anyString(), anyString(), anyInt());
    }

    protected void openLibraryIsUnavailable() {
        doThrow(new OpenLibraryIntegrationException(
                "Open Library API returned HTTP 503 during book search."
        )).when(openLibraryClient).searchBooks(anyString(), anyInt());
    }

    protected String newMissionJson() {
        String json = readResource(MISSION_RESOURCE);
        String uniqueKey = "\"key\": \"non-linear-acceptance-" + UUID.randomUUID() + "\"";
        String renamed = json.replace(MISSION_KEY_IN_RESOURCE, uniqueKey);

        if (renamed.equals(json)) {
            throw new IllegalStateException("Mission key placeholder not found in " + MISSION_RESOURCE);
        }

        return renamed;
    }










    protected String newDependencyMissionJson() {
        String json = readResource(DEPENDENCY_MISSION_RESOURCE);
        String uniqueKey = "\"key\": \"puzzle-dependencies-" + UUID.randomUUID() + "\"";
        String renamed = json.replace(
                "\"key\": \"non-linear-acceptance\"",
                uniqueKey
        );

        if (renamed.equals(json)) {
            throw new IllegalStateException(
                    "Mission key placeholder not found in " + DEPENDENCY_MISSION_RESOURCE
            );
        }

        return renamed;
    }

    protected ImportedMission importNewMission() {
        return importMission(newMissionJson());
    }


    protected ImportedMission importNewDependencyMission() {
        return importMission(newDependencyMissionJson());
    }

    protected ImportedMission importMission(String sourceJson) {
        MissionDefinitionDocument document = objectMapper.readValue(sourceJson, MissionDefinitionDocument.class);
        MissionVersion version = missionImportService.importMission(document, sourceJson);
        return describe(version.getMission().getId(), version.getId(), sourceJson);
    }

    private ImportedMission describe(UUID missionId, UUID versionId, String sourceJson) {
        List<MissionNode> nodes = nodeRepository.findByMissionVersionId(versionId);
        Map<String, UUID> nodeIds = new HashMap<>();
        for (MissionNode node : nodes) {
            nodeIds.put(node.getNodeKey(), node.getId());
        }

        List<UUID> nodeIdList = new ArrayList<>(nodeIds.values());

        Map<String, UUID> puzzleIds = new HashMap<>();
        for (Puzzle puzzle : puzzleRepository.findByNodeIdIn(nodeIdList)) {
            puzzleIds.put(puzzle.getPuzzleKey(), puzzle.getId());
        }

        Map<String, UUID> evidenceIds = new HashMap<>();
        for (Evidence evidence : evidenceRepository.findByNodeIdIn(nodeIdList)) {
            evidenceIds.put(evidence.getEvidenceKey(), evidence.getId());
        }

        assertEquals(4, nodeIds.size(), "acceptance mission rooms");
        assertEquals(4, puzzleIds.size(), "acceptance mission puzzles");
        assertEquals(2, evidenceIds.size(), "acceptance mission evidence");

        return new ImportedMission(missionId, versionId, sourceJson, nodeIds, puzzleIds, evidenceIds);
    }

    protected UUID startSoloSession(ImportedMission mission, UUID userId) throws Exception {
        String body = mockMvc.perform(post("/api/v1/missions/{missionId}/sessions", mission.missionId())
                        .requestAttr(CURRENT_USER, userId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "mode", "SOLO",
                                "missionVersionId", mission.versionId().toString()
                        ))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        String sessionId = JsonPath.read(body, "$.id");
        return UUID.fromString(sessionId);
    }

    protected UUID startTeamSession(ImportedMission mission, UUID leaderId, UUID... otherMembers) {
        List<UUID> participants = new ArrayList<>();
        participants.add(leaderId);
        participants.addAll(List.of(otherMembers));

        return missionSessionService.startTeamSession(
                mission.versionId(),
                UUID.randomUUID(),
                null,
                leaderId,
                participants
        ).getId();
    }

    protected ResultActions move(UUID sessionId, UUID userId, UUID targetNodeId) throws Exception {
        return mockMvc.perform(patch("/api/v1/sessions/{sessionId}/location", sessionId)
                .requestAttr(CURRENT_USER, userId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("targetNodeId", targetNodeId.toString()))));
    }

    protected void moveTo(UUID sessionId, UUID userId, UUID targetNodeId) throws Exception {
        move(sessionId, userId, targetNodeId).andExpect(status().isOk());
    }

    protected ResultActions answer(UUID sessionId, UUID userId, UUID puzzleId, String answer) throws Exception {
        return mockMvc.perform(post("/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/answer", sessionId, puzzleId)
                .requestAttr(CURRENT_USER, userId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("answer", answer))));
    }

    protected String answerAndRead(UUID sessionId, UUID userId, UUID puzzleId, String answer) throws Exception {
        return answer(sessionId, userId, puzzleId, answer)
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    protected ResultActions discover(UUID sessionId, UUID userId, UUID evidenceId) throws Exception {
        return mockMvc.perform(post("/api/v1/sessions/{sessionId}/evidence/{evidenceId}/discover", sessionId, evidenceId)
                .requestAttr(CURRENT_USER, userId));
    }

    protected void discoverEvidence(UUID sessionId, UUID userId, UUID evidenceId) throws Exception {
        discover(sessionId, userId, evidenceId).andExpect(status().isCreated());
    }

    protected ResultActions getPuzzles(UUID sessionId, UUID userId, UUID nodeId) throws Exception {
        return mockMvc.perform(get("/api/v1/sessions/{sessionId}/nodes/{nodeId}/puzzles", sessionId, nodeId)
                .requestAttr(CURRENT_USER, userId));
    }

    protected String getMap(UUID sessionId, UUID userId) throws Exception {
        return getOk("/api/v1/sessions/{sessionId}/map", sessionId, userId);
    }

    protected String getJournal(UUID sessionId, UUID userId) throws Exception {
        return getOk("/api/v1/sessions/{sessionId}/evidence", sessionId, userId);
    }

    protected String getSession(UUID sessionId, UUID userId) throws Exception {
        return getOk("/api/v1/sessions/{sessionId}", sessionId, userId);
    }

    protected String getResults(UUID sessionId, UUID userId) throws Exception {
        return getOk("/api/v1/sessions/{sessionId}/results", sessionId, userId);
    }

    private String getOk(String path, UUID sessionId, UUID userId) throws Exception {
        return mockMvc.perform(get(path, sessionId).requestAttr(CURRENT_USER, userId))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    protected Map<String, NodeState> nodeStates(String mapJson) {
        List<Map<String, Object>> nodes = JsonPath.read(mapJson, "$.nodes");
        Map<String, NodeState> states = new TreeMap<>();

        for (Map<String, Object> node : nodes) {
            states.put(
                    (String) node.get("nodeKey"),
                    new NodeState(
                            String.valueOf(node.get("progressStatus")),
                            Boolean.TRUE.equals(node.get("unlocked"))
                    )
            );
        }

        return states;
    }

    protected NodeState nodeState(UUID sessionId, UUID userId, String nodeKey) throws Exception {
        return nodeStates(getMap(sessionId, userId)).get(nodeKey);
    }

    protected boolean isUnlocked(UUID sessionId, UUID userId, String nodeKey) throws Exception {
        return nodeState(sessionId, userId, nodeKey).unlocked();
    }

    protected UUID currentNode(UUID sessionId, UUID userId) throws Exception {
        String currentNodeId = JsonPath.read(getMap(sessionId, userId), "$.currentNodeId");
        return UUID.fromString(currentNodeId);
    }

    protected List<String> journalTitles(UUID sessionId, UUID userId) throws Exception {
        return JsonPath.read(getJournal(sessionId, userId), "$[*].title");
    }

    protected String sessionStatus(UUID sessionId, UUID userId) throws Exception {
        return JsonPath.read(getSession(sessionId, userId), "$.status");
    }

    protected Map<UUID, String> storedNodeStatuses(UUID sessionId) {
        return nodeProgressRepository.findBySessionId(sessionId).stream()
                .collect(Collectors.toMap(
                        SessionNodeProgress::getNodeId,
                        progress -> progress.getStatus().name()
                ));
    }

    protected Set<UUID> storedDiscoveredEvidence(UUID sessionId) {
        return discoveryRepository.findAllBySessionIdOrderByDiscoveredAtAsc(sessionId).stream()
                .map(discovery -> discovery.getEvidenceId())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    protected String json(Object value) {
        return objectMapper.writeValueAsString(value);
    }

    protected <T> T readJson(String resource, Class<T> type) {
        return objectMapper.readValue(readResource(resource), type);
    }

    protected String readResource(String resource) {
        try {
            return new ClassPathResource(resource).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException("Cannot read test resource " + resource, exception);
        }
    }
}
