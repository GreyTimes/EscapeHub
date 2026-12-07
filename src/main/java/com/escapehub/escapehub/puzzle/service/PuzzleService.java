package com.escapehub.escapehub.puzzle.service;

import com.escapehub.escapehub.evidence.entity.Evidence;
import com.escapehub.escapehub.evidence.repository.EvidenceRepository;
import com.escapehub.escapehub.evidence.session.SessionEvidenceDiscovery;
import com.escapehub.escapehub.evidence.session.SessionEvidenceDiscoveryRepository;
import com.escapehub.escapehub.mission.map.entity.MissionNode;
import com.escapehub.escapehub.mission.map.repository.MissionNodeRepository;
import com.escapehub.escapehub.mission.progression.service.RoomProgressService;
import com.escapehub.escapehub.mission.session.entity.MissionSession;
import com.escapehub.escapehub.mission.session.entity.MissionSessionStatus;
import com.escapehub.escapehub.mission.session.entity.SessionMember;
import com.escapehub.escapehub.mission.session.repository.MissionSessionRepository;
import com.escapehub.escapehub.mission.session.repository.SessionMemberRepository;
import com.escapehub.escapehub.mission.session.service.MissionSessionService;
import com.escapehub.escapehub.mission.session.service.SessionException;
import com.escapehub.escapehub.puzzle.dto.PuzzleAnswerResponse;
import com.escapehub.escapehub.puzzle.dto.PuzzleResponse;
import com.escapehub.escapehub.puzzle.entity.Puzzle;
import com.escapehub.escapehub.puzzle.entity.PuzzleType;
import com.escapehub.escapehub.puzzle.entity.SessionPuzzleProgress;
import com.escapehub.escapehub.puzzle.handler.ExternalDataPuzzleConfiguration;
import com.escapehub.escapehub.puzzle.repository.PuzzleRepository;
import com.escapehub.escapehub.puzzle.repository.SessionPuzzleProgressRepository;
import com.escapehub.escapehub.puzzle.dto.PuzzleSearchResponse;
import com.escapehub.escapehub.puzzle.handler.ExternalDataPuzzleConfiguration.ExternalSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PuzzleService {

    private final PuzzleRepository puzzleRepository;
    private final SessionPuzzleProgressRepository progressRepository;
    private final MissionSessionRepository sessionRepository;
    private final SessionMemberRepository memberRepository;
    private final MissionNodeRepository missionNodeRepository;
    private final MissionSessionService missionSessionService;
    private final RoomProgressService roomProgressService;
    private final EvidenceRepository evidenceRepository;
    private final SessionEvidenceDiscoveryRepository discoveryRepository;
    private final ExternalPuzzleEvaluationDelegate externalPuzzleEvaluationDelegate;
    private final ExternalPuzzleSearchDelegate externalPuzzleSearchDelegate;

    public PuzzleService(
            PuzzleRepository puzzleRepository,
            SessionPuzzleProgressRepository progressRepository,
            MissionSessionRepository sessionRepository,
            SessionMemberRepository memberRepository,
            MissionNodeRepository missionNodeRepository,
            MissionSessionService missionSessionService,
            RoomProgressService roomProgressService,
            EvidenceRepository evidenceRepository,
            SessionEvidenceDiscoveryRepository discoveryRepository,
            ExternalPuzzleEvaluationDelegate externalPuzzleEvaluationDelegate,
            ExternalPuzzleSearchDelegate externalPuzzleSearchDelegate
    ) {
        this.puzzleRepository = puzzleRepository;
        this.progressRepository = progressRepository;
        this.sessionRepository = sessionRepository;
        this.memberRepository = memberRepository;
        this.missionNodeRepository = missionNodeRepository;
        this.missionSessionService = missionSessionService;
        this.roomProgressService = roomProgressService;
        this.evidenceRepository = evidenceRepository;
        this.discoveryRepository = discoveryRepository;
        this.externalPuzzleEvaluationDelegate = externalPuzzleEvaluationDelegate;
        this.externalPuzzleSearchDelegate = externalPuzzleSearchDelegate;
    }

    @Transactional(readOnly = true)
    public List<PuzzleResponse> getPuzzlesForNode(
            UUID sessionId,
            UUID nodeId,
            UUID userId
    ) {
        requireUser(userId);

        MissionSession session = findSessionOrThrow(sessionId);
        SessionMember member = findMemberOrThrow(sessionId, userId);

        findNodeOfSessionOrThrow(session, nodeId);
        requirePlayerInRoom(member, nodeId);

        List<Puzzle> puzzles = puzzleRepository.findByNodeId(nodeId);

        if (session.getMode().name().equals("SOLO")) {
            puzzles = puzzles.stream()
                    .filter(puzzle -> puzzle.getType() != PuzzleType.COLLABORATIVE)
                    .toList();
        }

        if (puzzles.isEmpty()) {
            return List.of();
        }

        List<UUID> puzzleIds = puzzles.stream()
                .map(Puzzle::getId)
                .toList();

        Map<UUID, SessionPuzzleProgress> progressByPuzzle = progressRepository
                .findBySessionIdAndPuzzleIdIn(sessionId, puzzleIds)
                .stream()
                .collect(Collectors.toMap(
                        SessionPuzzleProgress::getPuzzleId,
                        Function.identity()
                ));

        return puzzles.stream()
                .map(puzzle -> PuzzleResponse.from(
                        puzzle,
                        progressByPuzzle.get(puzzle.getId())
                ))
                .toList();
    }


    public PuzzleSearchResponse searchExternalPuzzle(
            UUID sessionId,
            UUID puzzleId,
            String query,
            UUID userId
    ) {
        requireUser(userId);

        MissionSession session = findSessionOrThrow(sessionId);

        if (!session.isActive()) {
            throw new SessionException(
                    SessionException.Reason.SESSION_NOT_ACTIVE,
                    "This mission is no longer active."
            );
        }

        SessionMember member = findMemberOrThrow(sessionId, userId);

        Puzzle puzzle = puzzleRepository.findById(puzzleId)
                .orElseThrow(() -> new SessionException(
                        SessionException.Reason.PUZZLE_NOT_FOUND,
                        "Puzzle not found."
                ));

        MissionNode node = missionNodeRepository.findById(puzzle.getNodeId())
                .filter(found ->
                        found.getMissionVersionId().equals(session.getMissionVersionId())
                )
                .orElseThrow(() -> new SessionException(
                        SessionException.Reason.PUZZLE_NOT_FOUND,
                        "Puzzle not found in this mission."
                ));

        requirePlayerInRoom(member, node.getId());

        if (puzzle.getType() != PuzzleType.EXTERNAL_DATA) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Search is only available for EXTERNAL_DATA puzzles."
            );
        }

        if (query == null || query.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "query is required."
            );
        }

        String normalizedQuery = query.trim();

        if (normalizedQuery.length() > 255) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "query must be at most 255 characters."
            );
        }

        if (puzzle.getExternalSource() == null
                || puzzle.getExternalSource().isBlank()) {
            throw new IllegalStateException(
                    "External puzzle source is missing for puzzle: "
                            + puzzle.getPuzzleKey()
            );
        }

        ExternalSource source;

        try {
            source = ExternalSource.fromString(puzzle.getExternalSource());
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(
                    "Invalid external source configured for puzzle: "
                            + puzzle.getPuzzleKey(),
                    exception
            );
        }

        var results = externalPuzzleSearchDelegate.search(
                source,
                normalizedQuery
        );

        return new PuzzleSearchResponse(
                puzzleId,
                source,
                normalizedQuery,
                results
        );
    }


    @Transactional
    public PuzzleAnswerResponse submitAnswer(
            UUID sessionId,
            UUID puzzleId,
            String answer,
            UUID userId
    ) {
        requireUser(userId);

        MissionSession session = sessionRepository.findByIdForUpdate(sessionId)
                .orElseThrow(() -> new SessionException(
                        SessionException.Reason.SESSION_NOT_FOUND,
                        "Session not found."
                ));

        if (!session.isActive()) {
            throw new SessionException(
                    SessionException.Reason.SESSION_NOT_ACTIVE,
                    "This mission is no longer active."
            );
        }

        SessionMember member = findMemberOrThrow(sessionId, userId);

        Puzzle puzzle = puzzleRepository.findById(puzzleId)
                .orElseThrow(() -> new SessionException(
                        SessionException.Reason.PUZZLE_NOT_FOUND,
                        "Puzzle not found."
                ));

        MissionNode node = missionNodeRepository.findById(puzzle.getNodeId())
                .filter(found ->
                        found.getMissionVersionId().equals(session.getMissionVersionId())
                )
                .orElseThrow(() -> new SessionException(
                        SessionException.Reason.PUZZLE_NOT_FOUND,
                        "Puzzle not found in this mission."
                ));

        requirePlayerInRoom(member, node.getId());

        if (puzzle.getType() == PuzzleType.COLLABORATIVE) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Collaborative puzzles must be answered through their contribution endpoint."
            );
        }

        MissionSession activeSession = puzzle.isFinalPuzzle()
                ? lockActiveSession(sessionId)
                : session;

        SessionPuzzleProgress progress = progressRepository
                .findBySessionIdAndPuzzleId(sessionId, puzzleId)
                .orElseGet(() -> new SessionPuzzleProgress(sessionId, puzzleId));

        if (progress.isSolved()) {
            return new PuzzleAnswerResponse(
                    puzzleId,
                    true,
                    true,
                    progress.getAttemptsUsed(),
                    false,
                    "This puzzle is already solved."
            );
        }

        if (puzzle.isFinalPuzzle()) {
            requireRequiredEvidenceDiscovered(activeSession, puzzle);
        }

        /*
         * Evaluate the answer before recording the attempt.
         *
         * If an external snapshot is unavailable, the delegate throws
         * a SERVICE_UNAVAILABLE exception. In that case, the player
         * must not lose an attempt.
         */
        boolean correct;

        if (puzzle.getType() == PuzzleType.EXTERNAL_DATA) {
            ExternalDataPuzzleConfiguration config =
                    buildExternalConfiguration(puzzle);

            correct = externalPuzzleEvaluationDelegate.evaluateExternalPuzzle(
                    puzzle.getType(),
                    session.getMissionVersionId(),
                    puzzle.getId(),
                    config,
                    answer
            );
        } else {
            correct = isCorrect(answer, puzzle.getCorrectAnswer());
        }

        // Only completed evaluations count as player attempts.
        progress.recordAttempt();

        if (!correct) {
            progressRepository.save(progress);

            return new PuzzleAnswerResponse(
                    puzzleId,
                    false,
                    false,
                    progress.getAttemptsUsed(),
                    false,
                    "Wrong answer. Try again."
            );
        }

        progress.markSolved(userId);
        progressRepository.save(progress);

        roomProgressService.onPuzzleSolved(sessionId, node.getId());
        session.incrementStateVersion();
        sessionRepository.save(session);

        boolean missionCompleted = false;

        if (puzzle.isFinalPuzzle()) {
            missionSessionService.completeSession(activeSession);
            missionCompleted = true;
        }

        return new PuzzleAnswerResponse(
                puzzleId,
                true,
                true,
                progress.getAttemptsUsed(),
                missionCompleted,
                missionCompleted
                        ? "Correct! You completed the mission."
                        : "Correct!"
        );
    }

    private ExternalDataPuzzleConfiguration buildExternalConfiguration(
            Puzzle puzzle
    ) {
        if (puzzle.getExternalSource() == null) {
            throw new IllegalStateException(
                    "External puzzle source is missing for puzzle: "
                            + puzzle.getPuzzleKey()
            );
        }

        ExternalDataPuzzleConfiguration.ExternalSource source =
                ExternalDataPuzzleConfiguration.ExternalSource.fromString(
                        puzzle.getExternalSource()
                );

        return new ExternalDataPuzzleConfiguration(
                source,
                puzzle.getExternalQuery(),
                puzzle.getExternalExpectedAnswer(),
                new ArrayList<>(puzzle.getExternalAcceptedAnswers()),
                puzzle.isExternalCaseInsensitive()
        );
    }

    private MissionSession lockActiveSession(UUID sessionId) {
        MissionSession locked = sessionRepository.findByIdForUpdate(sessionId)
                .orElseThrow(() -> new SessionException(
                        SessionException.Reason.SESSION_NOT_FOUND,
                        "Session not found."
                ));

        MissionSessionStatus currentStatus = sessionRepository.findStatusById(sessionId)
                .orElse(null);

        if (currentStatus != MissionSessionStatus.ACTIVE) {
            throw new SessionException(
                    SessionException.Reason.SESSION_NOT_ACTIVE,
                    "This mission is no longer active."
            );
        }

        return locked;
    }

    private void requireRequiredEvidenceDiscovered(
            MissionSession session,
            Puzzle puzzle
    ) {
        Set<String> requiredKeys = puzzle.getRequiredEvidenceKeys();

        if (requiredKeys == null || requiredKeys.isEmpty()) {
            return;
        }

        List<UUID> missionNodeIds = missionNodeRepository
                .findByMissionVersionId(session.getMissionVersionId())
                .stream()
                .map(MissionNode::getId)
                .toList();

        Map<String, Evidence> requiredByKey = missionNodeIds.isEmpty()
                ? Map.of()
                : evidenceRepository.findByNodeIdInAndEvidenceKeyIn(
                        missionNodeIds,
                        requiredKeys
                )
                .stream()
                .collect(Collectors.toMap(
                        Evidence::getEvidenceKey,
                        Function.identity(),
                        (first, second) -> first
                ));

        Set<UUID> discoveredEvidenceIds = discoveryRepository
                .findAllBySessionIdOrderByDiscoveredAtAsc(session.getId())
                .stream()
                .map(SessionEvidenceDiscovery::getEvidenceId)
                .collect(Collectors.toSet());

        List<String> missing = new ArrayList<>();

        for (String key : requiredKeys) {
            Evidence evidence = requiredByKey.get(key);

            if (evidence == null) {
                missing.add(key);
            } else if (!discoveredEvidenceIds.contains(evidence.getId())) {
                missing.add(evidence.getTitle());
            }
        }

        if (!missing.isEmpty()) {
            throw new SessionException(
                    SessionException.Reason.MISSING_REQUIRED_EVIDENCE,
                    "Discover all required evidence before solving the final puzzle. Missing: "
                            + String.join(", ", missing) + "."
            );
        }
    }

    static boolean isCorrect(String given, String expected) {
        if (given == null || expected == null) {
            return false;
        }

        return normalize(given).equals(normalize(expected));
    }

    private static String normalize(String value) {
        return value.trim()
                .replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT);
    }

    private MissionSession findSessionOrThrow(UUID sessionId) {
        return sessionRepository.findById(sessionId)
                .orElseThrow(() -> new SessionException(
                        SessionException.Reason.SESSION_NOT_FOUND,
                        "Session not found."
                ));
    }

    private SessionMember findMemberOrThrow(UUID sessionId, UUID userId) {
        return memberRepository.findBySessionIdAndUserId(sessionId, userId)
                .orElseThrow(() -> new SessionException(
                        SessionException.Reason.NOT_A_SESSION_MEMBER,
                        "You are not a member of this session."
                ));
    }

    private MissionNode findNodeOfSessionOrThrow(
            MissionSession session,
            UUID nodeId
    ) {
        return missionNodeRepository.findById(nodeId)
                .filter(node ->
                        node.getMissionVersionId().equals(session.getMissionVersionId())
                )
                .orElseThrow(() -> new SessionException(
                        SessionException.Reason.NODE_NOT_FOUND,
                        "Room not found in this mission."
                ));
    }

    private void requirePlayerInRoom(SessionMember member, UUID nodeId) {
        if (!nodeId.equals(member.getCurrentNodeId())) {
            throw new SessionException(
                    SessionException.Reason.NOT_IN_PUZZLE_ROOM,
                    "You must be in this room to see or answer its puzzles."
            );
        }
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
