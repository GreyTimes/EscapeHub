package com.escapehub.escapehub.mission.session.service;

import com.escapehub.escapehub.evidence.entity.Evidence;
import com.escapehub.escapehub.evidence.repository.EvidenceRepository;
import com.escapehub.escapehub.evidence.session.SessionEvidenceDiscovery;
import com.escapehub.escapehub.evidence.session.SessionEvidenceDiscoveryRepository;
import com.escapehub.escapehub.mission.map.entity.MissionNode;
import com.escapehub.escapehub.mission.map.repository.MissionNodeRepository;
import com.escapehub.escapehub.mission.progression.service.RoomProgressService;
import com.escapehub.escapehub.mission.resolution.entity.SessionResolvedPuzzle;
import com.escapehub.escapehub.mission.resolution.model.ResolvedMissionPlan;
import com.escapehub.escapehub.mission.resolution.service.MissionResolutionService;
import com.escapehub.escapehub.mission.session.dto.MissionResultResponse;
import com.escapehub.escapehub.mission.session.entity.MissionSession;
import com.escapehub.escapehub.mission.session.entity.MissionSessionStatus;
import com.escapehub.escapehub.mission.session.entity.ParticipationStatus;
import com.escapehub.escapehub.mission.session.entity.SessionMember;
import com.escapehub.escapehub.mission.session.entity.SessionMode;
import com.escapehub.escapehub.mission.session.repository.MissionSessionRepository;
import com.escapehub.escapehub.mission.session.repository.SessionMemberRepository;
import com.escapehub.escapehub.puzzle.entity.Puzzle;
import com.escapehub.escapehub.puzzle.entity.SessionPuzzleProgress;
import com.escapehub.escapehub.puzzle.repository.PuzzleRepository;
import com.escapehub.escapehub.puzzle.repository.SessionPuzzleProgressRepository;
import com.escapehub.escapehub.user.entity.User;
import com.escapehub.escapehub.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class MissionSessionService {
    private final MissionSessionRepository sessionRepository;
    private final SessionMemberRepository memberRepository;
    private final MissionNodeRepository missionNodeRepository;
    private final RoomProgressService roomProgressService;
    private final SessionPuzzleProgressRepository puzzleProgressRepository;
    private final PuzzleRepository puzzleRepository;
    private final SessionEvidenceDiscoveryRepository evidenceDiscoveryRepository;
    private final EvidenceRepository evidenceRepository;
    private final UserRepository userRepository;
    private final MissionResolutionService missionResolutionService;

    public MissionSessionService(
            MissionSessionRepository sessionRepository,
            SessionMemberRepository memberRepository,
            MissionNodeRepository missionNodeRepository,
            RoomProgressService roomProgressService,
            SessionPuzzleProgressRepository puzzleProgressRepository,
            PuzzleRepository puzzleRepository,
            SessionEvidenceDiscoveryRepository evidenceDiscoveryRepository,
            EvidenceRepository evidenceRepository,
            UserRepository userRepository,
            MissionResolutionService missionResolutionService
    ) {
        this.sessionRepository = sessionRepository;
        this.memberRepository = memberRepository;
        this.missionNodeRepository = missionNodeRepository;
        this.roomProgressService = roomProgressService;
        this.puzzleProgressRepository = puzzleProgressRepository;
        this.puzzleRepository = puzzleRepository;
        this.evidenceDiscoveryRepository = evidenceDiscoveryRepository;
        this.evidenceRepository = evidenceRepository;
        this.userRepository = userRepository;
        this.missionResolutionService = missionResolutionService;
    }

    @Transactional
    public MissionSession startSession(SessionMode mode, UUID missionVersionId, UUID userId) {
        requireUser(userId);

        if (mode == SessionMode.TEAM) {
            throw new SessionException(
                    SessionException.Reason.TEAM_MODE_REQUIRES_LOBBY,
                    "Team missions are started by the team leader from a team lobby."
            );
        }

        return startSoloSession(missionVersionId, userId);
    }

    private MissionSession startSoloSession(UUID missionVersionId, UUID userId) {
        if (memberRepository.existsByUserIdAndSessionStatus(userId, MissionSessionStatus.ACTIVE)) {
            throw new SessionException(
                    SessionException.Reason.ACTIVE_SESSION_EXISTS,
                    "You already have an active mission. Finish or abandon it before starting a new one."
            );
        }

        ResolvedMissionPlan resolvedPlan =
                missionResolutionService.resolveForSessionStart(missionVersionId, SessionMode.SOLO);

        MissionSession session = sessionRepository.save(
                new MissionSession(missionVersionId, SessionMode.SOLO, null, userId)
        );

        missionResolutionService.saveResolution(session.getId(), resolvedPlan);

        UUID startingNodeId = findStartingNodeId(missionVersionId);
        SessionMember member = new SessionMember(session.getId(), userId);
        member.setCurrentNodeId(startingNodeId);
        memberRepository.save(member);
        if (startingNodeId != null) {
            roomProgressService.recordNodeVisit(session.getId(), startingNodeId);
        }

        return session;
    }

    @Transactional(readOnly = true)
    public MissionSession getSessionForUser(UUID sessionId, UUID userId) {
        requireUser(userId);

        MissionSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new SessionException(
                        SessionException.Reason.SESSION_NOT_FOUND,
                        "Session not found."
                ));

        if (!memberRepository.existsBySessionIdAndUserId(sessionId, userId)) {
            throw new SessionException(
                    SessionException.Reason.NOT_A_SESSION_MEMBER,
                    "You are not a member of this session."
            );
        }

        return session;
    }

    @Transactional(readOnly = true)
    public Optional<MissionSession> getActiveSessionForUser(UUID userId) {
        requireUser(userId);

        return memberRepository.findActiveSessionsForUser(
                userId,
                ParticipationStatus.ACTIVE,
                MissionSessionStatus.ACTIVE
        ).stream().findFirst();
    }

    @Transactional
    public MissionSession startTeamSession(
            UUID missionVersionId,
            UUID teamId,
            UUID lobbyId,
            UUID leaderUserId,
            List<UUID> participantUserIds
    ) {
        requireUser(leaderUserId);

        if (sessionRepository.existsByTeamIdAndStatus(teamId, MissionSessionStatus.ACTIVE)) {
            throw new SessionException(
                    SessionException.Reason.ACTIVE_SESSION_EXISTS,
                    "This team already has an active mission."
            );
        }

        for (UUID participantId : participantUserIds) {
            if (memberRepository.existsByUserIdAndSessionStatus(participantId, MissionSessionStatus.ACTIVE)) {
                throw new SessionException(
                        SessionException.Reason.ACTIVE_SESSION_EXISTS,
                        "One of the lobby members already participates in an active mission."
                );
            }
        }

        ResolvedMissionPlan resolvedPlan =
                missionResolutionService.resolveForSessionStart(missionVersionId, SessionMode.TEAM);

        MissionSession session = new MissionSession(missionVersionId, SessionMode.TEAM, teamId, leaderUserId);
        session.setLobbyId(lobbyId);
        session = sessionRepository.save(session);

        missionResolutionService.saveResolution(session.getId(), resolvedPlan);

        UUID startingNodeId = findStartingNodeId(missionVersionId);
        for (UUID participantId : participantUserIds) {
            SessionMember member = new SessionMember(session.getId(), participantId);
            member.setCurrentNodeId(startingNodeId);
            memberRepository.save(member);
        }
        if (startingNodeId != null) {
            roomProgressService.recordNodeVisit(session.getId(), startingNodeId);
        }

        return session;
    }

    @Transactional
    public MissionSession abandonSession(UUID sessionId, UUID userId) {
        requireUser(userId);

        MissionSession session = sessionRepository.findByIdForUpdate(sessionId)
                .orElseThrow(() -> new SessionException(
                        SessionException.Reason.SESSION_NOT_FOUND,
                        "Session not found."
                ));

        if (!session.isActive()) {
            throw new SessionException(
                    SessionException.Reason.SESSION_NOT_ACTIVE,
                    "Only an active session can be abandoned."
            );
        }

        if (!session.getStartedByUserId().equals(userId)) {
            throw new SessionException(
                    SessionException.Reason.FORBIDDEN_ACTION,
                    "Only the session owner or team leader can abandon this session."
            );
        }

        session.setStatus(MissionSessionStatus.ABANDONED);
        session.setAbandonedAt(Instant.now());
        session.incrementStateVersion();
        sessionRepository.save(session);

        List<SessionMember> members = memberRepository.findBySessionId(sessionId);
        for (SessionMember member : members) {
            member.setParticipationStatus(ParticipationStatus.FINISHED);
        }
        memberRepository.saveAll(members);

        return session;
    }

    @Transactional
    public MissionSession completeSession(MissionSession session) {
        if (!session.isActive()) {
            throw new SessionException(
                    SessionException.Reason.SESSION_NOT_ACTIVE,
                    "Only an active session can be completed."
            );
        }

        session.setStatus(MissionSessionStatus.COMPLETED);
        session.setCompletedAt(Instant.now());
        sessionRepository.save(session);

        List<SessionMember> members = memberRepository.findBySessionId(session.getId());
        for (SessionMember member : members) {
            member.setParticipationStatus(ParticipationStatus.FINISHED);
        }
        memberRepository.saveAll(members);

        return session;
    }

    @Transactional(readOnly = true)
    public MissionResultResponse getResults(UUID sessionId, UUID userId) {
        MissionSession session = getSessionForUser(sessionId, userId);

        if (session.getStatus() != MissionSessionStatus.COMPLETED) {
            throw new SessionException(
                    SessionException.Reason.SESSION_NOT_COMPLETED,
                    "Results are available only after the mission is completed."
            );
        }

        List<SessionPuzzleProgress> solvedProgress =
                puzzleProgressRepository.findBySessionIdAndSolvedTrueOrderBySolvedAtAsc(sessionId);
        List<SessionEvidenceDiscovery> discoveries =
                evidenceDiscoveryRepository.findAllBySessionIdOrderByDiscoveredAtAsc(sessionId);
        List<SessionMember> members = memberRepository.findBySessionId(sessionId);

        Set<UUID> effectiveFinalPuzzleIds = missionResolutionService.hasResolution(sessionId)
                ? missionResolutionService.getResolvedPuzzlesForSession(session).stream()
                .filter(SessionResolvedPuzzle::isEffectiveFinalPuzzle)
                .map(SessionResolvedPuzzle::getPuzzleId)
                .collect(Collectors.toSet())
                : Set.of();

        Map<UUID, Puzzle> puzzlesById = puzzleRepository
                .findAllById(solvedProgress.stream().map(SessionPuzzleProgress::getPuzzleId).toList())
                .stream()
                .collect(Collectors.toMap(Puzzle::getId, Function.identity()));

        Map<UUID, Evidence> evidenceById = evidenceRepository
                .findAllById(discoveries.stream().map(SessionEvidenceDiscovery::getEvidenceId).toList())
                .stream()
                .collect(Collectors.toMap(Evidence::getId, Function.identity()));

        Set<UUID> userIds = new HashSet<>();
        members.forEach(member -> userIds.add(member.getUserId()));
        solvedProgress.stream().map(SessionPuzzleProgress::getSolvedByUserId)
                .filter(Objects::nonNull).forEach(userIds::add);
        discoveries.forEach(discovery -> userIds.add(discovery.getDiscoveredByUserId()));

        Map<UUID, String> namesById = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getDisplayName));

        List<MissionResultResponse.SolvedPuzzle> solvedPuzzles = solvedProgress.stream()
                .map(progress -> {
                    Puzzle puzzle = puzzlesById.get(progress.getPuzzleId());
                    boolean isFinal = effectiveFinalPuzzleIds.contains(progress.getPuzzleId())
                            || (puzzle != null && puzzle.isFinalPuzzle());
                    return new MissionResultResponse.SolvedPuzzle(
                            progress.getPuzzleId(),
                            puzzle != null ? puzzle.getQuestion() : null,
                            isFinal,
                            progress.getAttemptsUsed(),
                            progress.getSolvedByUserId(),
                            nameOf(progress.getSolvedByUserId(), namesById),
                            progress.getSolvedAt()
                    );
                })
                .toList();

        List<MissionResultResponse.DiscoveredEvidence> discoveredEvidence = discoveries.stream()
                .map(discovery -> {
                    Evidence evidence = evidenceById.get(discovery.getEvidenceId());
                    return new MissionResultResponse.DiscoveredEvidence(
                            discovery.getEvidenceId(),
                            evidence != null ? evidence.getTitle() : null,
                            discovery.getDiscoveredByUserId(),
                            nameOf(discovery.getDiscoveredByUserId(), namesById),
                            discovery.getDiscoveredAt()
                    );
                })
                .toList();

        Map<UUID, int[]> counts = new LinkedHashMap<>();
        members.forEach(member -> counts.put(member.getUserId(), new int[2]));
        solvedProgress.stream().map(SessionPuzzleProgress::getSolvedByUserId).filter(Objects::nonNull)
                .forEach(id -> counts.computeIfAbsent(id, key -> new int[2])[0]++);
        discoveries.forEach(discovery ->
                counts.computeIfAbsent(discovery.getDiscoveredByUserId(), key -> new int[2])[1]++);

        List<MissionResultResponse.PlayerContribution> contributions = counts.entrySet().stream()
                .map(entry -> new MissionResultResponse.PlayerContribution(
                        entry.getKey(),
                        nameOf(entry.getKey(), namesById),
                        entry.getValue()[0],
                        entry.getValue()[1]
                ))
                .toList();

        long totalSeconds = session.getStartedAt() != null && session.getCompletedAt() != null
                ? Duration.between(session.getStartedAt(), session.getCompletedAt()).getSeconds()
                : 0;

        return new MissionResultResponse(
                session.getId(),
                session.getMissionVersionId(),
                session.getMode(),
                session.getStatus(),
                session.getStartedAt(),
                session.getCompletedAt(),
                totalSeconds,
                solvedPuzzles,
                discoveredEvidence,
                contributions
        );
    }

    private static String nameOf(UUID userId, Map<UUID, String> namesById) {
        if (userId == null) {
            return null;
        }
        return namesById.getOrDefault(userId, "Unknown player");
    }

    private UUID findStartingNodeId(UUID missionVersionId) {
        return missionNodeRepository.findByMissionVersionId(missionVersionId).stream()
                .filter(MissionNode::isStartingNode)
                .findFirst()
                .map(MissionNode::getId)
                .orElse(null);
    }

    private void requireUser(UUID userId) {
        if (userId == null) {
            throw new SessionException(
                    SessionException.Reason.MISSING_CURRENT_USER,
                    "A current user is required."
            );
        }
    }
}