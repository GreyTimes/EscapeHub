
package com.escapehub.escapehub.mission.session.controller;

import com.escapehub.escapehub.auth.security.CurrentUserRequestAttributes;
import com.escapehub.escapehub.mission.session.dto.MissionResultResponse;
import com.escapehub.escapehub.mission.session.dto.SessionResponse;
import com.escapehub.escapehub.mission.session.dto.StartSessionRequest;
import com.escapehub.escapehub.mission.session.entity.MissionSession;
import com.escapehub.escapehub.mission.session.service.MissionSessionService;
import com.escapehub.escapehub.mission.session.service.SessionStateService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.escapehub.escapehub.mission.session.dto.SessionStateResponse;

import java.net.URI;
import java.util.Optional;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class MissionSessionController {

    private final MissionSessionService sessionService;
    private final SessionStateService sessionStateService;

    public MissionSessionController(
            MissionSessionService sessionService,
            SessionStateService sessionStateService
    ) {
        this.sessionService = sessionService;
        this.sessionStateService = sessionStateService;
    }

    @PostMapping("/missions/{missionId}/sessions")
    public ResponseEntity<SessionResponse> startSession(
            @PathVariable UUID missionId,
            @Valid @RequestBody StartSessionRequest request,
            @RequestAttribute(
                    name = CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE,
                    required = false
            )
            UUID currentUserId
    ) {
        MissionSession session = sessionService.startSession(
                request.mode(),
                request.missionVersionId(),
                currentUserId
        );

        return ResponseEntity
                .created(URI.create("/api/v1/sessions/" + session.getId()))
                .body(SessionResponse.from(session));
    }

    @GetMapping("/sessions/{sessionId}")
    public SessionResponse getSession(
            @PathVariable UUID sessionId,
            @RequestAttribute(
                    name = CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE,
                    required = false
            )
            UUID currentUserId
    ) {
        return SessionResponse.from(
                sessionService.getSessionForUser(sessionId, currentUserId)
        );
    }

    @GetMapping("/sessions/{sessionId}/state")
    public SessionStateResponse getSessionState(
            @PathVariable UUID sessionId,
            @RequestAttribute(
                    name = CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE,
                    required = false
            )
            UUID currentUserId,
            @RequestParam(required = false) Long sinceVersion
    ) {
        return sessionStateService.getSessionState(sessionId, currentUserId, sinceVersion);
    }

    @GetMapping("/sessions/{sessionId}/results")
    public MissionResultResponse getResults(
            @PathVariable UUID sessionId,
            @RequestAttribute(
                    name = CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE,
                    required = false
            )
            UUID currentUserId
    ) {
        return sessionService.getResults(sessionId, currentUserId);
    }

    @GetMapping("/sessions/active")
    public ResponseEntity<SessionResponse> getActiveSession(
            @RequestAttribute(
                    name = CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE,
                    required = false
            )
            UUID currentUserId
    ) {
        Optional<MissionSession> activeSession =
                sessionService.getActiveSessionForUser(currentUserId);

        if (activeSession.isEmpty()) {
            return ResponseEntity.noContent().build();
        }

        return ResponseEntity.ok(
                SessionResponse.from(activeSession.get())
        );
    }

    @PostMapping("/sessions/{sessionId}/abandon")
    public SessionResponse abandonSession(
            @PathVariable UUID sessionId,
            @RequestAttribute(
                    name = CurrentUserRequestAttributes.CURRENT_USER_ID_ATTRIBUTE,
                    required = false
            )
            UUID currentUserId
    ) {
        return SessionResponse.from(
                sessionService.abandonSession(sessionId, currentUserId)
        );
    }
}
