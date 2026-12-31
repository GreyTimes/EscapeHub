package com.escapehub.escapehub.auth.security;

import com.escapehub.escapehub.auth.dto.AuthResponse;
import com.escapehub.escapehub.auth.dto.RegisterRequest;
import com.escapehub.escapehub.auth.service.AuthService;
import com.escapehub.escapehub.mission.session.entity.MissionSession;
import com.escapehub.escapehub.mission.session.entity.MissionSessionStatus;
import com.escapehub.escapehub.mission.session.entity.SessionMember;
import com.escapehub.escapehub.mission.session.entity.SessionMode;
import com.escapehub.escapehub.mission.session.repository.MissionSessionRepository;
import com.escapehub.escapehub.mission.session.repository.SessionMemberRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ErrorDispatchSecurityIntegrationTest {

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private AuthService authService;

    @Autowired
    private MissionSessionRepository sessionRepository;

    @Autowired
    private SessionMemberRepository memberRepository;

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private AuthResponse registerPlayer() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        return authService.register(new RegisterRequest(
                "player-" + suffix,
                "player-" + suffix + "@example.com",
                "correct-horse-battery",
                "Player " + suffix
        ));
    }

    private MissionSession completedSessionFor(UUID userId) {
        MissionSession session = new MissionSession(
                UUID.randomUUID(),
                SessionMode.SOLO,
                null,
                userId
        );
        session.setStatus(MissionSessionStatus.COMPLETED);
        session = sessionRepository.saveAndFlush(session);

        memberRepository.saveAndFlush(new SessionMember(session.getId(), userId));

        return session;
    }

    private HttpResponse<String> get(String path, String token)
            throws IOException, InterruptedException {

        HttpRequest.Builder request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(10))
                .header("Accept", "application/json")
                .GET();

        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }

        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void rejectedRequestAfterMissionCompletionKeepsItsStatusInsteadOfBecomingUnauthorized()
            throws Exception {

        AuthResponse player = registerPlayer();
        MissionSession session = completedSessionFor(player.user().id());

        HttpResponse<String> response = get(
                "/api/v1/sessions/" + session.getId() + "/nodes/" + UUID.randomUUID() + "/evidence",
                player.accessToken()
        );

        assertEquals(409, response.statusCode());
    }

    @Test
    void missingResourceForLoggedInPlayerReturnsNotFound() throws Exception {
        AuthResponse player = registerPlayer();

        HttpResponse<String> response = get(
                "/api/v1/sessions/" + UUID.randomUUID() + "/nodes/" + UUID.randomUUID() + "/evidence",
                player.accessToken()
        );

        assertEquals(404, response.statusCode());
    }

    @Test
    void loggedInPlayerCanStillReadResultsOfCompletedMission() throws Exception {
        AuthResponse player = registerPlayer();
        MissionSession session = completedSessionFor(player.user().id());

        HttpResponse<String> response = get(
                "/api/v1/sessions/" + session.getId() + "/results",
                player.accessToken()
        );

        assertEquals(200, response.statusCode());
    }

    @Test
    void requestWithoutLoginIsStillUnauthorized() throws Exception {
        HttpResponse<String> response = get(
                "/api/v1/sessions/" + UUID.randomUUID() + "/nodes/" + UUID.randomUUID() + "/evidence",
                null
        );

        assertEquals(401, response.statusCode());
    }

    @Test
    void invalidTokenIsStillUnauthorized() throws Exception {
        HttpResponse<String> response = get(
                "/api/v1/sessions/" + UUID.randomUUID() + "/results",
                "not-a-real-token"
        );

        assertEquals(401, response.statusCode());
    }
}
