package com.escapehub.escapehub.mission.session.service;

import com.escapehub.escapehub.evidence.session.SessionEvidenceDiscovery;
import com.escapehub.escapehub.evidence.repository.EvidenceRepository;
import com.escapehub.escapehub.evidence.session.SessionEvidenceDiscoveryRepository;
import com.escapehub.escapehub.mission.progression.entity.SessionNodeProgress;
import com.escapehub.escapehub.mission.progression.repository.SessionNodeProgressRepository;
import com.escapehub.escapehub.mission.session.dto.*;
import com.escapehub.escapehub.mission.session.entity.MissionSession;
import com.escapehub.escapehub.mission.session.repository.MissionSessionRepository;
import com.escapehub.escapehub.mission.session.repository.SessionMemberRepository;
import com.escapehub.escapehub.puzzle.entity.SessionPuzzleProgress;
import com.escapehub.escapehub.puzzle.repository.SessionPuzzleProgressRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.UUID;
import com.escapehub.escapehub.evidence.entity.Evidence;
import java.util.Map;
import java.util.stream.Collectors;



@Service
public class SessionStateService {
    private final MissionSessionRepository sessionRepository;
    private final SessionMemberRepository memberRepository;
    private final SessionNodeProgressRepository nodeProgressRepository;
    private final SessionPuzzleProgressRepository puzzleProgressRepository;
    private final SessionEvidenceDiscoveryRepository evidenceDiscoveryRepository;
    private final EvidenceRepository evidenceRepository;

    public SessionStateService(
            MissionSessionRepository sessionRepository,
            SessionMemberRepository memberRepository,
            SessionNodeProgressRepository nodeProgressRepository,
            SessionPuzzleProgressRepository puzzleProgressRepository,
            SessionEvidenceDiscoveryRepository evidenceDiscoveryRepository,
            EvidenceRepository evidenceRepository
    ) {
        this.sessionRepository = sessionRepository;
        this.memberRepository = memberRepository;
        this.nodeProgressRepository = nodeProgressRepository;
        this.puzzleProgressRepository = puzzleProgressRepository;
        this.evidenceDiscoveryRepository = evidenceDiscoveryRepository;
        this.evidenceRepository = evidenceRepository;
    }

    private MissionSession getAuthorizedSession(UUID sessionId, UUID userId) {

        if (userId == null) {
            throw new SessionException(
                    SessionException.Reason.MISSING_CURRENT_USER,
                    "User is not authenticated"
            );
        }

        MissionSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new SessionException(
                        SessionException.Reason.SESSION_NOT_FOUND,
                        "Session not found"
                ));

        boolean isMember = memberRepository.existsBySessionIdAndUserId(sessionId, userId);

        if (!isMember) {
            throw new SessionException(
                    SessionException.Reason.NOT_A_SESSION_MEMBER,
                    "You are not a member of this session"
            );
        }

        return session;
    }

    @Transactional(readOnly = true)
    public SessionStateResponse getSessionState(UUID sessionId, UUID userId, Long sinceVersion) {


        MissionSession session = getAuthorizedSession(sessionId, userId);

        long currentVersion = session.getStateVersion();

        if (sinceVersion != null && sinceVersion > currentVersion) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST,
                    "sinceVersion cannot be greater than current version"
            );
        }

        boolean hasChanges = sinceVersion == null || sinceVersion < currentVersion;

        if (!hasChanges) {
            return new SessionStateResponse(
                    session.getId(),
                    currentVersion,
                    session.getStatus(),
                    List.of(),
                    List.of(),
                    List.of(),
                    List.of(),
                    false

            );
        }

        List<PlayerPositionResponse> playerPositions =
                memberRepository.findBySessionId(sessionId)
                        .stream()
                        .map(member -> new PlayerPositionResponse(
                                member.getUserId(),
                                member.getCurrentNodeId()
                        ))
                        .toList();

        List<RoomProgressResponse> roomProgress =
                nodeProgressRepository.findBySessionId(sessionId)
                        .stream()
                        .map(progress -> new RoomProgressResponse(
                                progress.getNodeId(),
                                progress.getStatus(),
                                progress.getStartedAt(),
                                progress.getCompletedAt()
                        ))
                        .toList();

        List<CompletedPuzzleResponse> completedPuzzles =
                puzzleProgressRepository.findBySessionIdAndSolvedTrueOrderBySolvedAtAsc(sessionId)
                        .stream()
                        .map(progress -> new CompletedPuzzleResponse(
                                progress.getPuzzleId(),
                                progress.isSolved(),
                                progress.getSolvedAt()
                        ))
                        .toList();



        List<SessionEvidenceDiscovery> discoveries =
                evidenceDiscoveryRepository.findAllBySessionIdOrderByDiscoveredAtAsc(sessionId);

        Map<UUID, UUID> nodeIdByEvidenceId = discoveries.isEmpty()
                ? Map.of()
                : evidenceRepository.findByIdIn(
                        discoveries.stream()
                                .map(SessionEvidenceDiscovery::getEvidenceId)
                                .toList()
                ).stream()
                .collect(Collectors.toMap(
                        Evidence::getId,
                        Evidence::getNodeId
                ));

        List<EvidenceDiscoveryResponse> discoveredEvidence =
                discoveries.stream()
                        .map(discovery -> new EvidenceDiscoveryResponse(
                                discovery.getEvidenceId(),
                                nodeIdByEvidenceId.get(discovery.getEvidenceId()),
                                discovery.getDiscoveredAt()
                        ))
                        .toList();

        return new SessionStateResponse(
                session.getId(),
                session.getStateVersion(),
                session.getStatus(),
                playerPositions,
                roomProgress,
                completedPuzzles,
                discoveredEvidence,
                true
        );
    }
}
