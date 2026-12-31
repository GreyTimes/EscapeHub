package com.escapehub.escapehub.inventory;

import com.escapehub.escapehub.auth.security.CurrentUserRequestAttributes;
import com.escapehub.escapehub.evidence.controller.EvidenceController;
import com.escapehub.escapehub.evidence.entity.Evidence;
import com.escapehub.escapehub.evidence.repository.EvidenceRepository;
import com.escapehub.escapehub.evidence.service.EvidenceService;
import com.escapehub.escapehub.evidence.session.SessionEvidenceDiscoveryRepository;
import com.escapehub.escapehub.inventory.controller.InventoryController;
import com.escapehub.escapehub.inventory.entity.InventoryItem;
import com.escapehub.escapehub.inventory.entity.PlayerInventoryItem;
import com.escapehub.escapehub.inventory.repository.InventoryItemRepository;
import com.escapehub.escapehub.inventory.repository.PlayerInventoryItemRepository;
import com.escapehub.escapehub.inventory.service.InventoryService;
import com.escapehub.escapehub.mission.map.entity.MissionNode;
import com.escapehub.escapehub.mission.map.repository.MissionNodeRepository;
import com.escapehub.escapehub.mission.session.entity.MissionSession;
import com.escapehub.escapehub.mission.session.entity.ParticipationStatus;
import com.escapehub.escapehub.mission.session.entity.SessionMember;
import com.escapehub.escapehub.mission.session.entity.SessionMode;
import com.escapehub.escapehub.mission.session.repository.MissionSessionRepository;
import com.escapehub.escapehub.mission.session.repository.SessionMemberRepository;
import com.escapehub.escapehub.user.entity.User;
import com.escapehub.escapehub.user.entity.UserRole;
import com.escapehub.escapehub.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

@SpringBootTest
@ActiveProfiles("test")
class InventoryTeamCollectionIntegrationTest {

    private static final String CURRENT_USER =
            CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE;

    @Autowired
    private InventoryService inventoryService;

    @Autowired
    private EvidenceService evidenceService;

    @Autowired
    private InventoryItemRepository inventoryItemRepository;

    @Autowired
    private PlayerInventoryItemRepository playerInventoryItemRepository;

    @Autowired
    private EvidenceRepository evidenceRepository;

    @Autowired
    private SessionEvidenceDiscoveryRepository evidenceDiscoveryRepository;

    @Autowired
    private MissionNodeRepository nodeRepository;

    @Autowired
    private MissionSessionRepository sessionRepository;

    @Autowired
    private SessionMemberRepository memberRepository;

    @Autowired
    private UserRepository userRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = standaloneSetup(
                new InventoryController(inventoryService),
                new EvidenceController(evidenceService)
        ).build();
    }

    @Test
    void teamItemCanOnlyBeCollectedOnceAndSyncsAcrossParticipants() throws Exception {
        TeamFixture fixture = createTeamFixture();
        long initialVersion = sessionRepository.findById(fixture.sessionId())
                .orElseThrow()
                .getStateVersion();

        // 1. Player One collects the item.
        mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/inventory/{itemId}/collect",
                        fixture.sessionId(),
                        fixture.itemId()
                ).requestAttr(CURRENT_USER, fixture.playerOneId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(fixture.itemId().toString()))
                .andExpect(jsonPath("$.title").value("Brass Key"));

        long afterCollectVersion = sessionRepository.findById(fixture.sessionId())
                .orElseThrow()
                .getStateVersion();
        assertEquals(initialVersion + 1, afterCollectVersion);

        // 2. Player Two sees the item marked as already collected by Player One.
        mockMvc.perform(get(
                        "/api/v1/sessions/{sessionId}/nodes/{nodeId}/inventory-items",
                        fixture.sessionId(),
                        fixture.nodeId()
                ).requestAttr(CURRENT_USER, fixture.playerTwoId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(fixture.itemId().toString()))
                .andExpect(jsonPath("$[0].collected").value(true))
                .andExpect(jsonPath("$[0].collectedByCurrentPlayer").value(false))
                .andExpect(jsonPath("$[0].collectedByDisplayName").value("Player One"));

        // 3. Direct collection request from Player Two is rejected with 409 Conflict.
        mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/inventory/{itemId}/collect",
                        fixture.sessionId(),
                        fixture.itemId()
                ).requestAttr(CURRENT_USER, fixture.playerTwoId()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").exists());

        // 4. Only Player One owns the item in personal inventory; Player Two's stays empty.
        mockMvc.perform(get("/api/v1/sessions/{sessionId}/inventory", fixture.sessionId())
                        .requestAttr(CURRENT_USER, fixture.playerOneId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(get("/api/v1/sessions/{sessionId}/inventory", fixture.sessionId())
                        .requestAttr(CURRENT_USER, fixture.playerTwoId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // 5. Outsider cannot collect or inspect the session's items.
        UUID outsiderId = UUID.randomUUID();
        mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/inventory/{itemId}/collect",
                        fixture.sessionId(),
                        fixture.itemId()
                ).requestAttr(CURRENT_USER, outsiderId))
                .andExpect(status().isForbidden());
    }

    @Test
    void simultaneousCollectionByTwoPlayersPersistsOnlyOneItem() throws Exception {
        TeamFixture fixture = createTeamFixture();

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Integer> first = executor.submit(() ->
                    performCollect(fixture.sessionId(), fixture.itemId(), fixture.playerOneId(), ready, start)
            );
            Future<Integer> second = executor.submit(() ->
                    performCollect(fixture.sessionId(), fixture.itemId(), fixture.playerTwoId(), ready, start)
            );

            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();

            List<Integer> statuses = List.of(
                    first.get(30, TimeUnit.SECONDS),
                    second.get(30, TimeUnit.SECONDS)
            );

            assertTrue(
                    statuses.stream().allMatch(code -> code == 200 || code == 409),
                    "Unexpected statuses: " + statuses
            );
            assertEquals(1L, statuses.stream().filter(code -> code == 200).count());
            assertEquals(1L, statuses.stream().filter(code -> code == 409).count());

            List<PlayerInventoryItem> records =
                    playerInventoryItemRepository.findBySessionId(fixture.sessionId());
            assertEquals(1, records.size());
            assertEquals(fixture.itemId(), records.getFirst().getInventoryItemId());
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void itemCollectionAndEvidenceDiscoveryPreventDuplicatesInTeamSession() throws Exception {
        TeamFixture fixture = createTeamFixture();

        // Player One collects item and discovers evidence.
        mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/inventory/{itemId}/collect",
                        fixture.sessionId(),
                        fixture.itemId()
                ).requestAttr(CURRENT_USER, fixture.playerOneId()))
                .andExpect(status().isOk());

        mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/evidence/{evidenceId}/discover",
                        fixture.sessionId(),
                        fixture.evidenceId()
                ).requestAttr(CURRENT_USER, fixture.playerOneId()))
                .andExpect(status().isCreated());

        // Player Two cannot duplicate either the item or the evidence.
        mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/inventory/{itemId}/collect",
                        fixture.sessionId(),
                        fixture.itemId()
                ).requestAttr(CURRENT_USER, fixture.playerTwoId()))
                .andExpect(status().isConflict());

        mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/evidence/{evidenceId}/discover",
                        fixture.sessionId(),
                        fixture.evidenceId()
                ).requestAttr(CURRENT_USER, fixture.playerTwoId()))
                .andExpect(status().isConflict());

        assertEquals(1, playerInventoryItemRepository.findBySessionId(fixture.sessionId()).size());
        assertEquals(1, evidenceDiscoveryRepository
                .findAllBySessionIdOrderByDiscoveredAtAsc(fixture.sessionId()).size());
    }

    @Test
    void separateMissionSessionsCanCollectTheSameItemIndependently() throws Exception {
        UUID missionVersionId = UUID.randomUUID();
        MissionNode node = createNode(missionVersionId);
        InventoryItem sharedItem = createItem(node.getId());

        User playerA = createUser("Player A");
        User playerB = createUser("Player B");

        UUID sessionA = createSoloSession(missionVersionId, node.getId(), playerA.getId());
        UUID sessionB = createSoloSession(missionVersionId, node.getId(), playerB.getId());

        mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/inventory/{itemId}/collect",
                        sessionA,
                        sharedItem.getId()
                ).requestAttr(CURRENT_USER, playerA.getId()))
                .andExpect(status().isOk());

        // Session B still sees the item as uncollected and can collect it.
        mockMvc.perform(get(
                        "/api/v1/sessions/{sessionId}/nodes/{nodeId}/inventory-items",
                        sessionB,
                        node.getId()
                ).requestAttr(CURRENT_USER, playerB.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].collected").value(false));

        mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/inventory/{itemId}/collect",
                        sessionB,
                        sharedItem.getId()
                ).requestAttr(CURRENT_USER, playerB.getId()))
                .andExpect(status().isOk());

        assertEquals(1, playerInventoryItemRepository.findBySessionId(sessionA).size());
        assertEquals(1, playerInventoryItemRepository.findBySessionId(sessionB).size());
    }

    @Test
    void collectedStatePersistsAfterPlayerDisconnectAndReconnect() throws Exception {
        TeamFixture fixture = createTeamFixture();

        mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/inventory/{itemId}/collect",
                        fixture.sessionId(),
                        fixture.itemId()
                ).requestAttr(CURRENT_USER, fixture.playerOneId()))
                .andExpect(status().isOk());

        // Simulate Player One disconnecting and reconnecting.
        SessionMember memberOne = memberRepository
                .findBySessionIdAndUserId(fixture.sessionId(), fixture.playerOneId())
                .orElseThrow();
        memberOne.setParticipationStatus(ParticipationStatus.LEFT);
        memberRepository.saveAndFlush(memberOne);

        // Even while Player One is disconnected, Player Two still cannot re-collect the item.
        mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/inventory/{itemId}/collect",
                        fixture.sessionId(),
                        fixture.itemId()
                ).requestAttr(CURRENT_USER, fixture.playerTwoId()))
                .andExpect(status().isConflict());

        // Player One reconnects and retains the collected item in their inventory.
        memberOne.setParticipationStatus(ParticipationStatus.ACTIVE);
        memberRepository.saveAndFlush(memberOne);

        mockMvc.perform(get("/api/v1/sessions/{sessionId}/inventory", fixture.sessionId())
                        .requestAttr(CURRENT_USER, fixture.playerOneId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(fixture.itemId().toString()));

        mockMvc.perform(get(
                        "/api/v1/sessions/{sessionId}/nodes/{nodeId}/inventory-items",
                        fixture.sessionId(),
                        fixture.nodeId()
                ).requestAttr(CURRENT_USER, fixture.playerOneId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].collected").value(true))
                .andExpect(jsonPath("$[0].collectedByCurrentPlayer").value(true));
    }

    @Test
    void soloModeItemCollectionRemainsUnaffected() throws Exception {
        UUID missionVersionId = UUID.randomUUID();
        MissionNode node = createNode(missionVersionId);
        InventoryItem item = createItem(node.getId());
        User soloUser = createUser("Solo Player");
        UUID sessionId = createSoloSession(missionVersionId, node.getId(), soloUser.getId());

        mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/inventory/{itemId}/collect",
                        sessionId,
                        item.getId()
                ).requestAttr(CURRENT_USER, soloUser.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Brass Key"));

        // Collecting the same item twice in Solo Mode is also cleanly rejected with 409.
        mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/inventory/{itemId}/collect",
                        sessionId,
                        item.getId()
                ).requestAttr(CURRENT_USER, soloUser.getId()))
                .andExpect(status().isConflict());
    }

    private int performCollect(
            UUID sessionId,
            UUID itemId,
            UUID userId,
            CountDownLatch ready,
            CountDownLatch start
    ) throws Exception {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Timed out waiting to start concurrent collect.");
        }

        return mockMvc.perform(post(
                        "/api/v1/sessions/{sessionId}/inventory/{itemId}/collect",
                        sessionId,
                        itemId
                ).requestAttr(CURRENT_USER, userId))
                .andReturn()
                .getResponse()
                .getStatus();
    }

    private TeamFixture createTeamFixture() {
        UUID missionVersionId = UUID.randomUUID();
        MissionNode node = createNode(missionVersionId);
        InventoryItem item = createItem(node.getId());
        Evidence evidence = evidenceRepository.saveAndFlush(new Evidence(
                node.getId(),
                "note-" + uniqueSuffix(),
                "Signed Note",
                "A signed note."
        ));

        User playerOne = createUser("Player One");
        User playerTwo = createUser("Player Two");

        MissionSession session = sessionRepository.saveAndFlush(
                new MissionSession(missionVersionId, SessionMode.TEAM, UUID.randomUUID(), playerOne.getId())
        );

        SessionMember memberOne = new SessionMember(session.getId(), playerOne.getId());
        memberOne.setCurrentNodeId(node.getId());
        SessionMember memberTwo = new SessionMember(session.getId(), playerTwo.getId());
        memberTwo.setCurrentNodeId(node.getId());
        memberRepository.saveAllAndFlush(List.of(memberOne, memberTwo));

        return new TeamFixture(
                session.getId(),
                node.getId(),
                item.getId(),
                evidence.getId(),
                playerOne.getId(),
                playerTwo.getId()
        );
    }

    private UUID createSoloSession(UUID missionVersionId, UUID nodeId, UUID userId) {
        MissionSession session = sessionRepository.saveAndFlush(
                new MissionSession(missionVersionId, SessionMode.SOLO, null, userId)
        );
        SessionMember member = new SessionMember(session.getId(), userId);
        member.setCurrentNodeId(nodeId);
        memberRepository.saveAndFlush(member);
        return session.getId();
    }

    private MissionNode createNode(UUID missionVersionId) {
        MissionNode node = new MissionNode();
        node.setMissionVersionId(missionVersionId);
        node.setNodeKey("office-" + uniqueSuffix());
        node.setTitle("Curator Office");
        node.setDescription("Curator's office.");
        node.setMapX(50);
        node.setMapY(50);
        node.setStartingNode(true);
        return nodeRepository.saveAndFlush(node);
    }

    private InventoryItem createItem(UUID nodeId) {
        InventoryItem item = new InventoryItem();
        item.setNodeId(nodeId);
        item.setItemKey("brass-key-" + uniqueSuffix());
        item.setTitle("Brass Key");
        item.setDescription("A small brass key.");
        return inventoryItemRepository.saveAndFlush(item);
    }

    private User createUser(String displayName) {
        String suffix = uniqueSuffix();
        return userRepository.saveAndFlush(new User(
                "inv_" + suffix,
                "inv_" + suffix + "@example.com",
                "hashed",
                displayName,
                UserRole.PLAYER
        ));
    }

    private String uniqueSuffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private record TeamFixture(
            UUID sessionId,
            UUID nodeId,
            UUID itemId,
            UUID evidenceId,
            UUID playerOneId,
            UUID playerTwoId
    ) {
    }
}