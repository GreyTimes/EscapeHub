package com.escapehub.escapehub.puzzle;

import com.escapehub.escapehub.integration.wikidata.client.WikidataClient;
import com.escapehub.escapehub.integration.wikidata.dto.WikidataApiSearchResponse;
import com.escapehub.escapehub.integration.wikidata.exception.WikidataIntegrationException;
import com.escapehub.escapehub.mission.map.entity.MissionNode;
import com.escapehub.escapehub.mission.map.repository.MissionNodeRepository;
import com.escapehub.escapehub.mission.session.entity.MissionSession;
import com.escapehub.escapehub.mission.session.entity.SessionMember;
import com.escapehub.escapehub.mission.session.entity.SessionMode;
import com.escapehub.escapehub.mission.session.repository.MissionSessionRepository;
import com.escapehub.escapehub.mission.session.repository.SessionMemberRepository;
import com.escapehub.escapehub.puzzle.entity.Puzzle;
import com.escapehub.escapehub.puzzle.entity.PuzzleType;
import com.escapehub.escapehub.puzzle.repository.PuzzleRepository;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class ExternalSearchAuthenticationIntegrationTest {

    private static final String SESSION_COOKIE = "ESCAPEHUB_SESSION";
    private static final String CSRF_COOKIE = "XSRF-TOKEN";
    private static final String CSRF_HEADER = "X-XSRF-TOKEN";

    @MockitoBean
    private WikidataClient wikidataClient;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MissionNodeRepository nodeRepository;

    @Autowired
    private PuzzleRepository puzzleRepository;

    @Autowired
    private MissionSessionRepository sessionRepository;

    @Autowired
    private SessionMemberRepository memberRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();

        when(wikidataClient.searchEntities(anyString(), anyString(), anyInt()))
                .thenReturn(new WikidataApiSearchResponse(List.of(
                        new WikidataApiSearchResponse.SearchItem(
                                "Q47152",
                                "Mary Shelley",
                                "English novelist",
                                "https://www.wikidata.org/wiki/Q47152",
                                "//www.wikidata.org/wiki/Q47152"
                        )
                )));
    }

    @Test
    void authenticatedUserCanSearchExternalPuzzleWithSessionCookie() throws Exception {
        RegisteredPlayer player = registerPlayer("solo");
        SearchFixture fixture = createSoloFixture(player.id());

        mockMvc.perform(withSessionAndCsrf(
                        post("/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/search",
                                fixture.sessionId(), fixture.puzzleId())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"query\":\"Mary Shelley\"}"),
                        player
                ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("WIKIDATA"))
                .andExpect(jsonPath("$.results[0].id").value("Q47152"));

        assertAuthenticatedAs(player);
    }

    @Test
    void playerOneAndPlayerTwoInSameTeamMissionKeepIndependentAuthSessionsDuringSearch()
            throws Exception {

        RegisteredPlayer playerOne = registerPlayer("p1");
        RegisteredPlayer playerTwo = registerPlayer("p2");

        SearchFixture teamFixture = createTeamFixture(playerOne.id(), playerTwo.id());

        mockMvc.perform(withSessionAndCsrf(
                        post("/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/search",
                                teamFixture.sessionId(), teamFixture.puzzleId())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"query\":\"Mary Shelley\"}"),
                        playerOne
                ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].id").value("Q47152"));

        mockMvc.perform(withSessionAndCsrf(
                        post("/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/search",
                                teamFixture.sessionId(), teamFixture.puzzleId())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"query\":\"Mary Shelley\"}"),
                        playerTwo
                ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].id").value("Q47152"));

        assertAuthenticatedAs(playerOne);
        assertAuthenticatedAs(playerTwo);
    }

    @Test
    void twoParallelMissionSessionsMaintainIndependentAuthenticationDuringSearch()
            throws Exception {

        RegisteredPlayer playerA = registerPlayer("session_a");
        RegisteredPlayer playerB = registerPlayer("session_b");

        SearchFixture fixtureA = createSoloFixture(playerA.id());
        SearchFixture fixtureB = createSoloFixture(playerB.id());

        mockMvc.perform(withSessionAndCsrf(
                        post("/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/search",
                                fixtureA.sessionId(), fixtureA.puzzleId())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"query\":\"Mary Shelley\"}"),
                        playerA
                ))
                .andExpect(status().isOk());

        mockMvc.perform(withSessionAndCsrf(
                        post("/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/search",
                                fixtureB.sessionId(), fixtureB.puzzleId())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"query\":\"Mary Shelley\"}"),
                        playerB
                ))
                .andExpect(status().isOk());

        // Cross-session access is rejected with 403 without breaking authentication.
        mockMvc.perform(withSessionAndCsrf(
                        post("/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/search",
                                fixtureA.sessionId(), fixtureA.puzzleId())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"query\":\"Mary Shelley\"}"),
                        playerB
                ))
                .andExpect(status().isForbidden());

        assertAuthenticatedAs(playerA);
        assertAuthenticatedAs(playerB);
    }

    @Test
    void failedSearchReturnsCleanErrorAndDoesNotInvalidatePlayerTwoSession()
            throws Exception {

        RegisteredPlayer playerOne = registerPlayer("fail_p1");
        RegisteredPlayer playerTwo = registerPlayer("fail_p2");
        SearchFixture teamFixture = createTeamFixture(playerOne.id(), playerTwo.id());

        when(wikidataClient.searchEntities(anyString(), anyString(), anyInt()))
                .thenThrow(new WikidataIntegrationException("Wikidata timeout"));

        // External provider outage returns 503 (never 401).
        mockMvc.perform(withSessionAndCsrf(
                        post("/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/search",
                                teamFixture.sessionId(), teamFixture.puzzleId())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"query\":\"Mary Shelley\"}"),
                        playerTwo
                ))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").exists());

        // Validation failure returns 400 (never 401).
        mockMvc.perform(withSessionAndCsrf(
                        post("/api/v1/sessions/{sessionId}/puzzles/{puzzleId}/search",
                                teamFixture.sessionId(), teamFixture.puzzleId())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"query\":\"   \"}"),
                        playerTwo
                ))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").exists());

        // Both players remain authenticated after failed searches.
        assertAuthenticatedAs(playerOne);
        assertAuthenticatedAs(playerTwo);
    }

    private void assertAuthenticatedAs(RegisteredPlayer player) throws Exception {
        mockMvc.perform(get("/api/v1/auth/me")
                        .cookie(new Cookie(SESSION_COOKIE, player.token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(player.id().toString()));
    }

    private SearchFixture createSoloFixture(UUID playerId) {
        UUID missionVersionId = UUID.randomUUID();
        MissionNode node = createNode(missionVersionId);
        Puzzle puzzle = createWikidataPuzzle(node.getId());

        MissionSession session = sessionRepository.saveAndFlush(
                new MissionSession(missionVersionId, SessionMode.SOLO, null, playerId)
        );
        SessionMember member = new SessionMember(session.getId(), playerId);
        member.setCurrentNodeId(node.getId());
        memberRepository.saveAndFlush(member);

        return new SearchFixture(session.getId(), puzzle.getId());
    }

    private SearchFixture createTeamFixture(UUID playerOneId, UUID playerTwoId) {
        UUID missionVersionId = UUID.randomUUID();
        MissionNode node = createNode(missionVersionId);
        Puzzle puzzle = createWikidataPuzzle(node.getId());

        MissionSession session = sessionRepository.saveAndFlush(
                new MissionSession(missionVersionId, SessionMode.TEAM, UUID.randomUUID(), playerOneId)
        );

        SessionMember memberOne = new SessionMember(session.getId(), playerOneId);
        memberOne.setCurrentNodeId(node.getId());
        SessionMember memberTwo = new SessionMember(session.getId(), playerTwoId);
        memberTwo.setCurrentNodeId(node.getId());

        memberRepository.saveAllAndFlush(List.of(memberOne, memberTwo));

        return new SearchFixture(session.getId(), puzzle.getId());
    }

    private MissionNode createNode(UUID missionVersionId) {
        MissionNode node = new MissionNode();
        node.setMissionVersionId(missionVersionId);
        node.setNodeKey("office-" + uniqueSuffix());
        node.setTitle("Curator Office");
        node.setDescription("Room with Wikidata puzzle.");
        node.setMapX(50);
        node.setMapY(50);
        node.setStartingNode(true);
        return nodeRepository.saveAndFlush(node);
    }

    private Puzzle createWikidataPuzzle(UUID nodeId) {
        Puzzle puzzle = new Puzzle(
                nodeId,
                "wikidata-" + uniqueSuffix(),
                "Find Mary Shelley on Wikidata.",
                "Q47152",
                false
        );
        puzzle.setType(PuzzleType.EXTERNAL_DATA);
        puzzle.setExternalSource("WIKIDATA");
        puzzle.setExternalQuery("Mary Shelley");
        puzzle.setExternalExpectedAnswer("Q47152");
        return puzzleRepository.saveAndFlush(puzzle);
    }

    private RegisteredPlayer registerPlayer(String prefix) throws Exception {
        String suffix = uniqueSuffix();
        MvcResult result = mockMvc.perform(withCsrf(
                        post("/api/v1/auth/register")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(Map.of(
                                        "username", prefix + "_" + suffix,
                                        "email", prefix + "_" + suffix + "@example.com",
                                        "password", "StrongPass123!",
                                        "displayName", "Player " + prefix
                                )))
                ))
                .andExpect(status().isCreated())
                .andReturn();

        UUID id = UUID.fromString(
                JsonPath.read(result.getResponse().getContentAsString(), "$.user.id")
        );
        String token = readCookieValue(result.getResponse(), SESSION_COOKIE);
        return new RegisteredPlayer(id, token);
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request)
            throws Exception {
        String csrfToken = fetchCsrfToken();
        return request
                .cookie(new Cookie(CSRF_COOKIE, csrfToken))
                .header(CSRF_HEADER, csrfToken);
    }

    private MockHttpServletRequestBuilder withSessionAndCsrf(
            MockHttpServletRequestBuilder request,
            RegisteredPlayer player
    ) throws Exception {
        String csrfToken = fetchCsrfToken();
        return request
                .cookie(
                        new Cookie(CSRF_COOKIE, csrfToken),
                        new Cookie(SESSION_COOKIE, player.token())
                )
                .header(CSRF_HEADER, csrfToken);
    }

    private String fetchCsrfToken() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        return readCookieValue(result.getResponse(), CSRF_COOKIE);
    }

    private String readCookieValue(MockHttpServletResponse response, String cookieName) {
        return response.getHeaders(HttpHeaders.SET_COOKIE).stream()
                .map(header -> header.split(";", 2)[0])
                .filter(pair -> pair.startsWith(cookieName + "="))
                .map(pair -> pair.substring(cookieName.length() + 1))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing cookie: " + cookieName));
    }

    private String uniqueSuffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private record RegisteredPlayer(UUID id, String token) {
    }

    private record SearchFixture(UUID sessionId, UUID puzzleId) {
    }
}