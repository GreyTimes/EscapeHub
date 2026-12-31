
package com.escapehub.escapehub.evidence;

import com.escapehub.escapehub.auth.security.CurrentUserRequestAttributes;
import com.escapehub.escapehub.evidence.controller.EvidenceController;
import com.escapehub.escapehub.evidence.entity.Evidence;
import com.escapehub.escapehub.evidence.repository.EvidenceRepository;
import com.escapehub.escapehub.evidence.service.EvidenceService;
import com.escapehub.escapehub.evidence.session.SessionEvidenceDiscovery;
import com.escapehub.escapehub.evidence.session.SessionEvidenceDiscoveryRepository;
import com.escapehub.escapehub.mission.map.entity.MissionNode;
import com.escapehub.escapehub.mission.map.repository.MissionNodeRepository;
import com.escapehub.escapehub.mission.session.entity.MissionSession;
import com.escapehub.escapehub.mission.session.entity.SessionMember;
import com.escapehub.escapehub.mission.session.entity.SessionMode;
import com.escapehub.escapehub.mission.session.repository.MissionSessionRepository;
import com.escapehub.escapehub.mission.session.repository.SessionMemberRepository;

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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

@SpringBootTest
@ActiveProfiles("test")
class EvidenceDiscoveryConcurrencyTest {

    private static final String CURRENT_USER_ATTRIBUTE =
            CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE;

    @Autowired
    private EvidenceService evidenceService;

    @Autowired
    private EvidenceRepository evidenceRepository;

    @Autowired
    private SessionEvidenceDiscoveryRepository discoveryRepository;

    @Autowired
    private MissionNodeRepository nodeRepository;

    @Autowired
    private MissionSessionRepository sessionRepository;

    @Autowired
    private SessionMemberRepository memberRepository;

    private MockMvc mockMvc;

    private UUID sessionId;
    private UUID evidenceId;

    private UUID firstPlayerId;
    private UUID secondPlayerId;

    @BeforeEach
    void setUp() {
        mockMvc = standaloneSetup(new EvidenceController(evidenceService))
                .build();

        firstPlayerId = UUID.randomUUID();
        secondPlayerId = UUID.randomUUID();

        UUID missionVersionId = UUID.randomUUID();

        // Create the room containing the evidence.
        MissionNode node = new MissionNode();
        node.setMissionVersionId(missionVersionId);
        node.setNodeKey("concurrency-test-" + UUID.randomUUID());
        node.setTitle("Concurrency Test Room");
        node.setDescription("Room used by the evidence concurrency test.");
        node.setMapX(0);
        node.setMapY(0);
        node.setStartingNode(true);

        node = nodeRepository.saveAndFlush(node);

        // Create an active mission session.
        MissionSession session = new MissionSession(
                missionVersionId,
                SessionMode.SOLO,
                null,
                firstPlayerId
        );

        session = sessionRepository.saveAndFlush(session);
        sessionId = session.getId();

        // Add both players to the same session and room.
        SessionMember firstMember =
                new SessionMember(sessionId, firstPlayerId);
        firstMember.setCurrentNodeId(node.getId());

        SessionMember secondMember =
                new SessionMember(sessionId, secondPlayerId);
        secondMember.setCurrentNodeId(node.getId());

        memberRepository.saveAndFlush(firstMember);
        memberRepository.saveAndFlush(secondMember);

        // Create one piece of evidence in that room.
        Evidence evidence = new Evidence(
                node.getId(),
                "concurrency-evidence-" + UUID.randomUUID(),
                "Test Evidence",
                "Evidence used to verify concurrent discovery."
        );

        evidence = evidenceRepository.saveAndFlush(evidence);
        evidenceId = evidence.getId();
    }

    @Test
    void simultaneousDiscoveryByDifferentPlayersPersistsOnlyOneDiscovery()
            throws Exception {

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Integer> firstRequest = executor.submit(
                    () -> performDiscovery(firstPlayerId, ready, start)
            );

            Future<Integer> secondRequest = executor.submit(
                    () -> performDiscovery(secondPlayerId, ready, start)
            );

            // Wait until both requests are ready.
            assertTrue(
                    ready.await(10, TimeUnit.SECONDS),
                    "Both requests should be ready before starting."
            );

            // Release both requests together.
            start.countDown();

            int firstStatus = firstRequest.get(30, TimeUnit.SECONDS);
            int secondStatus = secondRequest.get(30, TimeUnit.SECONDS);

            List<Integer> statuses = List.of(firstStatus, secondStatus);

            // No unexpected HTTP 500 or other response.
            assertTrue(
                    statuses.stream().allMatch(
                            status -> status == 201 || status == 409
                    ),
                    "Unexpected HTTP response statuses: " + statuses
            );

            assertEquals(
                    1L,
                    statuses.stream().filter(status -> status == 201).count(),
                    "Exactly one request should successfully discover the evidence."
            );

            assertEquals(
                    1L,
                    statuses.stream().filter(status -> status == 409).count(),
                    "The other request should receive HTTP 409 Conflict."
            );

            // Verify that PostgreSQL contains exactly one discovery record.
            List<SessionEvidenceDiscovery> discoveries =
                    discoveryRepository
                            .findAllBySessionIdOrderByDiscoveredAtAsc(sessionId);

            assertEquals(
                    1,
                    discoveries.size(),
                    "Only one discovery record should exist for this session."
            );

            SessionEvidenceDiscovery discovery = discoveries.getFirst();

            assertEquals(evidenceId, discovery.getEvidenceId());

            assertTrue(
                    List.of(firstPlayerId, secondPlayerId).contains(
                            discovery.getDiscoveredByUserId()
                    ),
                    "The discovery should belong to one of the two players."
            );

        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    private int performDiscovery(
            UUID playerId,
            CountDownLatch ready,
            CountDownLatch start
    ) throws Exception {

        ready.countDown();

        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException(
                    "Timed out waiting for concurrent requests to start."
            );
        }

        return mockMvc.perform(
                        post(
                                "/api/v1/sessions/{sessionId}/evidence/{evidenceId}/discover",
                                sessionId,
                                evidenceId
                        )
                                .requestAttr(CURRENT_USER_ATTRIBUTE, playerId)
                )
                .andReturn()
                .getResponse()
                .getStatus();
    }
}
