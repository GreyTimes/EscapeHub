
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

@SpringBootTest
@ActiveProfiles("test")
class EvidenceSessionIsolationTest {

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

    private UUID missionVersionId;
    private UUID nodeId;
    private UUID evidenceId;

    private UUID firstPlayerId;
    private UUID secondPlayerId;
    private UUID outsiderId;

    private UUID firstSessionId;
    private UUID secondSessionId;

    @BeforeEach
    void setUp() {
        mockMvc = standaloneSetup(new EvidenceController(evidenceService))
                .build();

        missionVersionId = UUID.randomUUID();

        firstPlayerId = UUID.randomUUID();
        secondPlayerId = UUID.randomUUID();
        outsiderId = UUID.randomUUID();

        // Both sessions will use this same mission room.
        MissionNode node = new MissionNode();
        node.setMissionVersionId(missionVersionId);
        node.setNodeKey("isolation-test-" + UUID.randomUUID());
        node.setTitle("Isolation Test Room");
        node.setDescription("Room used by the evidence isolation test.");
        node.setMapX(0);
        node.setMapY(0);
        node.setStartingNode(true);

        node = nodeRepository.saveAndFlush(node);
        nodeId = node.getId();

        // Create two separate sessions for the same mission version.
        firstSessionId = createSession(firstPlayerId);
        secondSessionId = createSession(secondPlayerId);

        // Create one shared Evidence record.
        Evidence evidence = new Evidence(
                nodeId,
                "isolation-evidence-" + UUID.randomUUID(),
                "Shared Test Evidence",
                "The same evidence is available independently in both sessions."
        );

        evidence = evidenceRepository.saveAndFlush(evidence);
        evidenceId = evidence.getId();
    }

    @Test
    void evidenceDiscoveryAndJournalAreIsolatedBetweenSessions()
            throws Exception {

        // 1. Player One discovers the evidence in Session One.
        mockMvc.perform(
                        post(
                                "/api/v1/sessions/{sessionId}/evidence/{evidenceId}/discover",
                                firstSessionId,
                                evidenceId
                        )
                                .requestAttr(
                                        CURRENT_USER_ATTRIBUTE,
                                        firstPlayerId
                                )
                )
                .andExpect(status().isCreated());

        // 2. The same evidence must still be available in Session Two.
        mockMvc.perform(
                        get(
                                "/api/v1/sessions/{sessionId}/nodes/{nodeId}/evidence",
                                secondSessionId,
                                nodeId
                        )
                                .requestAttr(
                                        CURRENT_USER_ATTRIBUTE,
                                        secondPlayerId
                                )
                )
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$[0].id").value(evidenceId.toString())
                )
                .andExpect(jsonPath("$[1]").doesNotExist());

        // 3. Session One should have exactly one journal entry.
        mockMvc.perform(
                        get(
                                "/api/v1/sessions/{sessionId}/evidence",
                                firstSessionId
                        )
                                .requestAttr(
                                        CURRENT_USER_ATTRIBUTE,
                                        firstPlayerId
                                )
                )
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$[0].evidenceId").value(evidenceId.toString())
                )
                .andExpect(
                        jsonPath("$[0].discoveredByUserId")
                                .value(firstPlayerId.toString())
                )
                .andExpect(jsonPath("$[1]").doesNotExist());

        // 4. Session Two must have an empty journal.
        mockMvc.perform(
                        get(
                                "/api/v1/sessions/{sessionId}/evidence",
                                secondSessionId
                        )
                                .requestAttr(
                                        CURRENT_USER_ATTRIBUTE,
                                        secondPlayerId
                                )
                )
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));

        // 5. Player Two can independently discover the same evidence.
        mockMvc.perform(
                        post(
                                "/api/v1/sessions/{sessionId}/evidence/{evidenceId}/discover",
                                secondSessionId,
                                evidenceId
                        )
                                .requestAttr(
                                        CURRENT_USER_ATTRIBUTE,
                                        secondPlayerId
                                )
                )
                .andExpect(status().isCreated());

        // 6. Both sessions must now have their own journal entry.
        mockMvc.perform(
                        get(
                                "/api/v1/sessions/{sessionId}/evidence",
                                firstSessionId
                        )
                                .requestAttr(
                                        CURRENT_USER_ATTRIBUTE,
                                        firstPlayerId
                                )
                )
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$[0].discoveredByUserId")
                                .value(firstPlayerId.toString())
                )
                .andExpect(jsonPath("$[1]").doesNotExist());

        mockMvc.perform(
                        get(
                                "/api/v1/sessions/{sessionId}/evidence",
                                secondSessionId
                        )
                                .requestAttr(
                                        CURRENT_USER_ATTRIBUTE,
                                        secondPlayerId
                                )
                )
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$[0].discoveredByUserId")
                                .value(secondPlayerId.toString())
                )
                .andExpect(jsonPath("$[1]").doesNotExist());

        // 7. A non-member must not access either session's journal.
        mockMvc.perform(
                        get(
                                "/api/v1/sessions/{sessionId}/evidence",
                                firstSessionId
                        )
                                .requestAttr(
                                        CURRENT_USER_ATTRIBUTE,
                                        outsiderId
                                )
                )
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        get(
                                "/api/v1/sessions/{sessionId}/evidence",
                                secondSessionId
                        )
                                .requestAttr(
                                        CURRENT_USER_ATTRIBUTE,
                                        outsiderId
                                )
                )
                .andExpect(status().isForbidden());

        // 8. Verify actual database records for both sessions.
        List<SessionEvidenceDiscovery> firstSessionDiscoveries =
                discoveryRepository
                        .findAllBySessionIdOrderByDiscoveredAtAsc(firstSessionId);

        List<SessionEvidenceDiscovery> secondSessionDiscoveries =
                discoveryRepository
                        .findAllBySessionIdOrderByDiscoveredAtAsc(secondSessionId);

        assertEquals(1, firstSessionDiscoveries.size());
        assertEquals(1, secondSessionDiscoveries.size());

        assertEquals(
                evidenceId,
                firstSessionDiscoveries.getFirst().getEvidenceId()
        );

        assertEquals(
                evidenceId,
                secondSessionDiscoveries.getFirst().getEvidenceId()
        );

        assertEquals(
                firstPlayerId,
                firstSessionDiscoveries.getFirst().getDiscoveredByUserId()
        );

        assertEquals(
                secondPlayerId,
                secondSessionDiscoveries.getFirst().getDiscoveredByUserId()
        );
    }

    private UUID createSession(UUID playerId) {
        MissionSession session = new MissionSession(
                missionVersionId,
                SessionMode.SOLO,
                null,
                playerId
        );

        session = sessionRepository.saveAndFlush(session);

        SessionMember member = new SessionMember(
                session.getId(),
                playerId
        );

        member.setCurrentNodeId(nodeId);

        memberRepository.saveAndFlush(member);

        return session.getId();
    }
}
