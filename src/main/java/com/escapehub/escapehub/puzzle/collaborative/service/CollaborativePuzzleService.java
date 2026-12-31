package com.escapehub.escapehub.puzzle.collaborative.service;

import com.escapehub.escapehub.mission.map.entity.MissionNode;
import com.escapehub.escapehub.mission.map.repository.MissionNodeRepository;
import com.escapehub.escapehub.mission.resolution.entity.SessionResolvedPuzzle;
import com.escapehub.escapehub.mission.session.entity.MissionSession;
import com.escapehub.escapehub.mission.session.entity.ParticipationStatus;
import com.escapehub.escapehub.mission.session.entity.SessionMember;
import com.escapehub.escapehub.mission.session.entity.SessionMode;
import com.escapehub.escapehub.mission.session.repository.MissionSessionRepository;
import com.escapehub.escapehub.mission.session.repository.SessionMemberRepository;
import com.escapehub.escapehub.mission.session.service.SessionException;
import com.escapehub.escapehub.puzzle.collaborative.entity.PuzzleContribution;
import com.escapehub.escapehub.puzzle.collaborative.entity.SessionPuzzleAssignment;
import com.escapehub.escapehub.puzzle.collaborative.repository.PuzzleContributionRepository;
import com.escapehub.escapehub.puzzle.collaborative.repository.SessionPuzzleAssignmentRepository;
import com.escapehub.escapehub.puzzle.entity.Puzzle;
import com.escapehub.escapehub.puzzle.entity.PuzzleType;
import com.escapehub.escapehub.puzzle.repository.PuzzleRepository;
import com.escapehub.escapehub.evidence.entity.Evidence;
import com.escapehub.escapehub.evidence.repository.EvidenceRepository;
import com.escapehub.escapehub.evidence.session.SessionEvidenceDiscovery;
import com.escapehub.escapehub.evidence.session.SessionEvidenceDiscoveryRepository;
import com.escapehub.escapehub.mission.progression.service.RoomProgressService;
import com.escapehub.escapehub.mission.session.service.MissionSessionService;
import com.escapehub.escapehub.puzzle.dto.CollaborativeContributionResponse;
import com.escapehub.escapehub.puzzle.dto.CollaborativeContributionAnswerResponse;
import com.escapehub.escapehub.puzzle.entity.SessionPuzzleProgress;
import com.escapehub.escapehub.puzzle.repository.SessionPuzzleProgressRepository;
import com.escapehub.escapehub.mission.resolution.service.MissionResolutionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.Map;
import java.util.function.Function;

@Service
public class CollaborativePuzzleService {

    private final MissionSessionRepository sessionRepository;
    private final SessionMemberRepository memberRepository;
    private final MissionNodeRepository nodeRepository;
    private final PuzzleRepository puzzleRepository;
    private final PuzzleContributionRepository contributionRepository;
    private final SessionPuzzleAssignmentRepository assignmentRepository;
    private final SessionPuzzleProgressRepository progressRepository;
    private final EvidenceRepository evidenceRepository;
    private final SessionEvidenceDiscoveryRepository discoveryRepository;
    private final RoomProgressService roomProgressService;
    private final MissionSessionService missionSessionService;
    private final MissionResolutionService missionResolutionService;

    public CollaborativePuzzleService(
            MissionSessionRepository sessionRepository,
            SessionMemberRepository memberRepository,
            MissionNodeRepository nodeRepository,
            PuzzleRepository puzzleRepository,
            PuzzleContributionRepository contributionRepository,
            SessionPuzzleAssignmentRepository assignmentRepository,
            SessionPuzzleProgressRepository progressRepository,
            EvidenceRepository evidenceRepository,
            SessionEvidenceDiscoveryRepository discoveryRepository,
            RoomProgressService roomProgressService,
            MissionSessionService missionSessionService,
            MissionResolutionService missionResolutionService
    ) {
        this.sessionRepository = sessionRepository;
        this.memberRepository = memberRepository;
        this.nodeRepository = nodeRepository;
        this.puzzleRepository = puzzleRepository;
        this.contributionRepository = contributionRepository;
        this.assignmentRepository = assignmentRepository;
        this.progressRepository = progressRepository;
        this.evidenceRepository = evidenceRepository;
        this.discoveryRepository = discoveryRepository;
        this.roomProgressService = roomProgressService;
        this.missionSessionService = missionSessionService;
        this.missionResolutionService = missionResolutionService;
    }

    /**
     * Returns the player's existing contribution assignment.
     *
     * If assignments do not exist yet, creates them transactionally.
     * The assignment is permanent for this session and puzzle.
     */
    @Transactional
    public SessionPuzzleAssignment getOrCreateAssignmentForPlayer(
            UUID sessionId,
            UUID puzzleId,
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

        if (session.getMode() != SessionMode.TEAM) {
            throw new SessionException(
                    SessionException.Reason.FORBIDDEN_ACTION,
                    "Collaborative puzzles are only available in Team Mode."
            );
        }

        SessionMember requestingMember = memberRepository
                .findBySessionIdAndUserId(sessionId, userId)
                .orElseThrow(() -> new SessionException(
                        SessionException.Reason.NOT_A_SESSION_MEMBER,
                        "You are not a member of this session."
                ));

        Puzzle puzzle = puzzleRepository.findById(puzzleId)
                .orElseThrow(() -> new SessionException(
                        SessionException.Reason.PUZZLE_NOT_FOUND,
                        "Puzzle not found."
                ));

        MissionNode node = nodeRepository.findById(puzzle.getNodeId())
                .filter(found ->
                        found.getMissionVersionId().equals(
                                session.getMissionVersionId()
                        )
                )
                .orElseThrow(() -> new SessionException(
                        SessionException.Reason.PUZZLE_NOT_FOUND,
                        "Puzzle not found in this mission."
                ));

        if (puzzle.getType() != PuzzleType.COLLABORATIVE) {
            throw new SessionException(
                    SessionException.Reason.PUZZLE_NOT_FOUND,
                    "Collaborative puzzle not found."
            );
        }

        if (missionResolutionService.hasResolution(sessionId)
                && missionResolutionService.findResolvedPuzzle(session, puzzleId).isEmpty()) {
            throw new SessionException(
                    SessionException.Reason.PUZZLE_NOT_AVAILABLE_IN_SESSION,
                    "This puzzle is not available in the current session."
            );
        }
        if (!isPuzzleUnlocked(session, puzzle)) {
            throw new SessionException(
                    SessionException.Reason.PUZZLE_NOT_AVAILABLE_IN_SESSION,
                    "This puzzle is locked. Complete its required puzzles first."
            );
        }

        requirePlayerInRoom(requestingMember, node.getId());

        Integer requiredPlayers = puzzle.getRequiredPlayers();

        if (requiredPlayers == null || requiredPlayers < 2) {
            throw new IllegalStateException(
                    "Invalid required player count for puzzle: "
                            + puzzle.getPuzzleKey()
            );
        }

        List<PuzzleContribution> contributions =
                contributionRepository.findByPuzzleIdOrderByDisplayOrderAsc(
                        puzzleId
                );

        if (contributions.size() != requiredPlayers) {
            throw new IllegalStateException(
                    "Collaborative puzzle must have exactly "
                            + requiredPlayers + " contributions: "
                            + puzzle.getPuzzleKey()
            );
        }

        // Reconnecting players recover their existing assignment.
        var existingPlayerAssignment =
                assignmentRepository.findBySessionIdAndPuzzleIdAndUserId(
                        sessionId,
                        puzzleId,
                        userId
                );

        if (existingPlayerAssignment.isPresent()) {
            return existingPlayerAssignment.get();
        }

        if (requestingMember.getParticipationStatus()
                != ParticipationStatus.ACTIVE) {
            throw new SessionException(
                    SessionException.Reason.FORBIDDEN_ACTION,
                    "You cannot receive a new contribution while inactive."
            );
        }

        List<SessionPuzzleAssignment> existingAssignments =
                assignmentRepository.findBySessionIdAndPuzzleId(
                        sessionId,
                        puzzleId
                );

        Set<UUID> validContributionIds = contributions.stream()
                .map(PuzzleContribution::getId)
                .collect(Collectors.toSet());

        Set<UUID> assignedContributionIds = new HashSet<>();
        Set<UUID> assignedUserIds = new HashSet<>();

        for (SessionPuzzleAssignment assignment : existingAssignments) {
            if (!validContributionIds.contains(
                    assignment.getContributionId()
            )) {
                throw new IllegalStateException(
                        "An assignment references an unknown contribution."
                );
            }

            if (!assignedContributionIds.add(
                    assignment.getContributionId()
            ) || !assignedUserIds.add(assignment.getUserId())) {
                throw new IllegalStateException(
                        "Collaborative puzzle contains duplicate assignments."
                );
            }
        }

        if (existingAssignments.size() >= requiredPlayers) {
            throw new SessionException(
                    SessionException.Reason.FORBIDDEN_ACTION,
                    "No contribution has been assigned to you."
            );
        }

        List<SessionMember> eligibleMembers =
                memberRepository.findBySessionId(sessionId).stream()
                        .filter(member ->
                                member.getParticipationStatus()
                                        == ParticipationStatus.ACTIVE
                        )
                        .sorted(Comparator.comparing(
                                SessionMember::getJoinedAt,
                                Comparator.nullsLast(
                                        Comparator.naturalOrder()
                                )
                        ).thenComparing(SessionMember::getUserId))
                        .collect(Collectors.toCollection(ArrayList::new));

        if (eligibleMembers.size() < requiredPlayers) {
            throw new SessionException(
                    SessionException.Reason.NOT_ENOUGH_PARTICIPANTS,
                    "Not enough active players to activate this collaborative puzzle."
            );
        }

        // Give the requesting player a contribution during initial assignment.
        eligibleMembers.sort(Comparator.comparing(
                (SessionMember candidate) ->
                        !candidate.getUserId().equals(userId)
        ));

        List<SessionMember> availableMembers = eligibleMembers.stream()
                .filter(member ->
                        !assignedUserIds.contains(member.getUserId())
                )
                .toList();

        List<PuzzleContribution> unassignedContributions =
                contributions.stream()
                        .filter(contribution ->
                                !assignedContributionIds.contains(
                                        contribution.getId()
                                )
                        )
                        .toList();

        if (availableMembers.size() < unassignedContributions.size()) {
            throw new SessionException(
                    SessionException.Reason.NOT_ENOUGH_PARTICIPANTS,
                    "Not enough active players to complete collaborative assignments."
            );
        }

        List<SessionPuzzleAssignment> newAssignments =
                new ArrayList<>();

        for (int i = 0; i < unassignedContributions.size(); i++) {
            PuzzleContribution contribution =
                    unassignedContributions.get(i);

            SessionMember player = availableMembers.get(i);

            newAssignments.add(
                    new SessionPuzzleAssignment(
                            sessionId,
                            puzzleId,
                            contribution.getId(),
                            player.getUserId()
                    )
            );
        }

        assignmentRepository.saveAll(newAssignments);

        // Make the newly created assignments visible to state synchronization.
        session.incrementStateVersion();
        sessionRepository.save(session);

        return newAssignments.stream()
                .filter(assignment ->
                        assignment.getUserId().equals(userId)
                )
                .findFirst()
                .orElseThrow(() -> new SessionException(
                        SessionException.Reason.FORBIDDEN_ACTION,
                        "No contribution has been assigned to you."
                ));
    }


    @Transactional
    public CollaborativeContributionResponse getContributionForPlayer(
            UUID sessionId,
            UUID puzzleId,
            UUID userId
    ) {
        SessionPuzzleAssignment assignment =
                getOrCreateAssignmentForPlayer(sessionId, puzzleId, userId);

        PuzzleContribution contribution = contributionRepository
                .findById(assignment.getContributionId())
                .filter(found -> puzzleId.equals(found.getPuzzleId()))
                .orElseThrow(() -> new IllegalStateException(
                        "Assigned contribution was not found."
                ));

        List<SessionPuzzleAssignment> assignments =
                assignmentRepository.findBySessionIdAndPuzzleId(
                        sessionId,
                        puzzleId
                );

        int completed = (int) assignments.stream()
                .filter(SessionPuzzleAssignment::isSolved)
                .count();

        boolean puzzleSolved = progressRepository
                .findBySessionIdAndPuzzleId(sessionId, puzzleId)
                .map(SessionPuzzleProgress::isSolved)
                .orElse(false);

        return new CollaborativeContributionResponse(
                puzzleId,
                new CollaborativeContributionResponse.Contribution(
                        contribution.getId(),
                        contribution.getContributionKey(),
                        contribution.getQuestion()
                ),
                assignment.getAttemptsUsed(),
                assignment.isSolved(),
                contributionRepository
                        .findByPuzzleIdOrderByDisplayOrderAsc(puzzleId)
                        .size(),
                completed,
                puzzleSolved
        );
    }


    @Transactional
    public CollaborativeContributionAnswerResponse submitContribution(
            UUID sessionId,
            UUID puzzleId,
            String answer,
            UUID userId
    ) {
        if (answer == null || answer.isBlank()) {
            throw new IllegalArgumentException("Answer is required.");
        }

        // Acquires the pessimistic session lock and verifies membership,
        // mode, puzzle ownership and the player's assignment.
        SessionPuzzleAssignment assignment =
                getOrCreateAssignmentForPlayer(sessionId, puzzleId, userId);

        MissionSession session = sessionRepository.findByIdForUpdate(sessionId)
                .orElseThrow(() -> new SessionException(
                        SessionException.Reason.SESSION_NOT_FOUND,
                        "Session not found."
                ));

        SessionMember member = memberRepository
                .findBySessionIdAndUserId(sessionId, userId)
                .orElseThrow(() -> new SessionException(
                        SessionException.Reason.NOT_A_SESSION_MEMBER,
                        "You are not a member of this session."
                ));

        if (member.getParticipationStatus() != ParticipationStatus.ACTIVE) {
            throw new SessionException(
                    SessionException.Reason.FORBIDDEN_ACTION,
                    "You cannot submit answers while inactive."
            );
        }

        Puzzle puzzle = puzzleRepository.findById(puzzleId)
                .orElseThrow(() -> new SessionException(
                        SessionException.Reason.PUZZLE_NOT_FOUND,
                        "Puzzle not found."
                ));

        MissionNode node = nodeRepository.findById(puzzle.getNodeId())
                .filter(found -> found.getMissionVersionId().equals(
                        session.getMissionVersionId()
                ))
                .orElseThrow(() -> new SessionException(
                        SessionException.Reason.PUZZLE_NOT_FOUND,
                        "Puzzle not found in this mission."
                ));

        PuzzleContribution contribution = contributionRepository
                .findById(assignment.getContributionId())
                .filter(found -> puzzleId.equals(found.getPuzzleId()))
                .orElseThrow(() -> new IllegalStateException(
                        "Assigned contribution was not found."
                ));

        List<PuzzleContribution> contributions =
                contributionRepository.findByPuzzleIdOrderByDisplayOrderAsc(
                        puzzleId
                );

        SessionPuzzleProgress progress = progressRepository
                .findBySessionIdAndPuzzleId(sessionId, puzzleId)
                .orElseGet(() -> new SessionPuzzleProgress(sessionId, puzzleId));

        List<SessionPuzzleAssignment> assignments =
                assignmentRepository.findBySessionIdAndPuzzleId(
                        sessionId,
                        puzzleId
                );

        int total = contributions.size();

        if (assignment.isSolved()) {
            int completed = (int) assignments.stream()
                    .filter(SessionPuzzleAssignment::isSolved)
                    .count();

            return new CollaborativeContributionAnswerResponse(
                    puzzleId,
                    contribution.getId(),
                    true,
                    true,
                    assignment.getAttemptsUsed(),
                    total,
                    completed,
                    progress.isSolved(),
                    false,
                    "Your contribution is already solved."
            );
        }

        if (puzzle.isFinalPuzzle()) {
            requireRequiredEvidenceDiscovered(session, puzzle);
        }

        // Expected answer is evaluated exclusively on the backend.
        boolean correct = isCorrect(
                answer,
                contribution.getCorrectAnswer()
        );

        assignment.recordAttempt();

        if (correct) {
            assignment.markSolved();
        }

        assignmentRepository.saveAndFlush(assignment);

        // Keep aggregate attempt statistics consistent with individual attempts.
        progress.recordAttempt();

        List<SessionPuzzleAssignment> updatedAssignments =
                assignmentRepository.findBySessionIdAndPuzzleId(
                        sessionId,
                        puzzleId
                );

        int completed = (int) updatedAssignments.stream()
                .filter(SessionPuzzleAssignment::isSolved)
                .count();

        boolean puzzleSolved = false;
        boolean missionCompleted = false;

        if (completed == total && total > 0) {
            if (!progress.isSolved()) {
                // A collaborative puzzle is solved by the team, not one player.
                progress.markSolved(null);

                progressRepository.save(progress);

                // Notify room progression only on the first completion.
                roomProgressService.onPuzzleSolved(sessionId, node.getId());

                puzzleSolved = true;
            } else {
                puzzleSolved = true;
                progressRepository.save(progress);
            }
        } else {
            progressRepository.save(progress);
        }

        // Synchronize all contribution attempts and completion changes.
        session.incrementStateVersion();
        sessionRepository.save(session);

        if (puzzleSolved && puzzle.isFinalPuzzle()) {
            missionSessionService.completeSession(session);
            missionCompleted = true;
        }

        String message;

        if (!correct) {
            message = "Wrong answer. Try again.";
        } else if (missionCompleted) {
            message = "Correct! Your team completed the mission.";
        } else if (puzzleSolved) {
            message = "Correct! Your team completed the collaborative puzzle.";
        } else {
            message = "Correct! Your contribution is complete.";
        }

        return new CollaborativeContributionAnswerResponse(
                puzzleId,
                contribution.getId(),
                correct,
                assignment.isSolved(),
                assignment.getAttemptsUsed(),
                total,
                completed,
                puzzleSolved,
                missionCompleted,
                message
        );
    }
    private boolean isPuzzleUnlocked(
            MissionSession session,
            Puzzle puzzle
    ) {
        SessionResolvedPuzzle resolvedPuzzle =
                missionResolutionService.findResolvedPuzzle(
                        session,
                        puzzle.getId()
                ).orElse(null);

        Set<String> requiredKeys =
                missionResolutionService.getEffectiveRequiredPuzzleKeys(
                        puzzle,
                        resolvedPuzzle
                );

        // No dependencies means the puzzle is immediately available.
        if (requiredKeys == null || requiredKeys.isEmpty()) {
            return true;
        }

        List<com.escapehub.escapehub.mission.resolution.entity.SessionResolvedPuzzle>
                resolvedPuzzles =
                missionResolutionService.getResolvedPuzzlesForSession(session);

        Set<String> activePuzzleKeys = new HashSet<>();

        for (var resolved : resolvedPuzzles) {
            if (resolved.getPuzzleKey() != null) {
                activePuzzleKeys.add(resolved.getPuzzleKey());
            }

            if (resolved.getReplacesPuzzleKey() != null) {
                activePuzzleKeys.add(resolved.getReplacesPuzzleKey());
            }
        }

        Set<String> activeRequiredKeys = requiredKeys.stream()
                .filter(activePuzzleKeys::contains)
                .collect(Collectors.toSet());

        if (activeRequiredKeys.isEmpty()) {
            return true;
        }

        List<SessionPuzzleProgress> solvedProgress =
                progressRepository.findBySessionIdAndSolvedTrueOrderBySolvedAtAsc(
                        session.getId()
                );

        Set<UUID> solvedPuzzleIds = solvedProgress.stream()
                .map(SessionPuzzleProgress::getPuzzleId)
                .collect(Collectors.toSet());

        List<UUID> nodeIds = nodeRepository
                .findByMissionVersionId(session.getMissionVersionId())
                .stream()
                .map(MissionNode::getId)
                .toList();

        List<Puzzle> allVersionPuzzles = nodeIds.isEmpty()
                ? List.of()
                : puzzleRepository.findByNodeIdIn(nodeIds);

        Set<String> satisfiedKeys =
                missionResolutionService.getSatisfiedPuzzleKeys(
                        session.getId(),
                        solvedPuzzleIds,
                        allVersionPuzzles
                );

        return satisfiedKeys.containsAll(activeRequiredKeys);
    }

    private boolean isCorrect(String given, String expected) {
        if (given == null || expected == null) {
            return false;
        }

        return normalize(given).equals(normalize(expected));
    }

    private String normalize(String value) {
        return value.trim()
                .replaceAll("\\s+", " ")
                .toLowerCase(java.util.Locale.ROOT);
    }


    private void requireRequiredEvidenceDiscovered(
            MissionSession session,
            Puzzle puzzle
    ) {
        Set<String> requiredKeys = puzzle.getRequiredEvidenceKeys();

        if (requiredKeys == null || requiredKeys.isEmpty()) {
            return;
        }

        List<UUID> missionNodeIds = nodeRepository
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


    private void requirePlayerInRoom(
            SessionMember member,
            UUID nodeId
    ) {
        if (!nodeId.equals(member.getCurrentNodeId())) {
            throw new SessionException(
                    SessionException.Reason.NOT_IN_PUZZLE_ROOM,
                    "You must be in this room to access its puzzles."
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
