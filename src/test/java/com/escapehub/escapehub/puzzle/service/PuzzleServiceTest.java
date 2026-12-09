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
import com.escapehub.escapehub.mission.session.entity.SessionMode;
import com.escapehub.escapehub.mission.session.repository.MissionSessionRepository;
import com.escapehub.escapehub.mission.session.repository.SessionMemberRepository;
import com.escapehub.escapehub.mission.session.service.MissionSessionService;
import com.escapehub.escapehub.mission.session.service.SessionException;
import com.escapehub.escapehub.puzzle.dto.PuzzleAnswerResponse;
import com.escapehub.escapehub.puzzle.dto.PuzzleResponse;
import com.escapehub.escapehub.puzzle.dto.PuzzleSearchResponse;
import com.escapehub.escapehub.puzzle.dto.PuzzleSearchResult;
import com.escapehub.escapehub.puzzle.entity.Puzzle;
import com.escapehub.escapehub.puzzle.entity.PuzzleType;
import com.escapehub.escapehub.puzzle.entity.SessionPuzzleProgress;
import com.escapehub.escapehub.puzzle.handler.ExternalDataPuzzleConfiguration;
import com.escapehub.escapehub.puzzle.handler.ExternalDataPuzzleConfiguration.ExternalSource;
import com.escapehub.escapehub.puzzle.repository.PuzzleRepository;
import com.escapehub.escapehub.puzzle.repository.SessionPuzzleProgressRepository;
import com.escapehub.escapehub.mission.resolution.service.MissionResolutionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PuzzleServiceTest {

    @Mock
    private PuzzleRepository puzzleRepository;

    @Mock
    private SessionPuzzleProgressRepository progressRepository;

    @Mock
    private ExternalPuzzleEvaluationDelegate externalPuzzleEvaluationDelegate;

    @Mock
    private ExternalPuzzleSearchDelegate externalPuzzleSearchDelegate;

    @Mock
    private MissionSessionRepository sessionRepository;

    @Mock
    private SessionMemberRepository memberRepository;

    @Mock
    private MissionNodeRepository missionNodeRepository;

    @Mock
    private MissionSessionService missionSessionService;

    @Mock
    private RoomProgressService roomProgressService;

    @Mock
    private EvidenceRepository evidenceRepository;

    @Mock
    private SessionEvidenceDiscoveryRepository discoveryRepository;

    @Mock
    private MissionResolutionService missionResolutionService;

    private PuzzleService service;

    private final UUID userId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();
    private final UUID missionVersionId = UUID.randomUUID();
    private final UUID nodeId = UUID.randomUUID();
    private final UUID puzzleId = UUID.randomUUID();

    private MissionSession session;
    private SessionMember member;
    private MissionNode node;

    @BeforeEach
    void setUp() {
        service = new PuzzleService(
                puzzleRepository,
                progressRepository,
                sessionRepository,
                memberRepository,
                missionNodeRepository,
                missionSessionService,
                roomProgressService,
                evidenceRepository,
                discoveryRepository,
                externalPuzzleEvaluationDelegate,
                externalPuzzleSearchDelegate,
                missionResolutionService
        );

        session = new MissionSession(missionVersionId, SessionMode.SOLO, null, userId);
        session.setId(sessionId);

        member = new SessionMember(sessionId, userId);
        member.setCurrentNodeId(nodeId);

        node = new MissionNode();
        node.setId(nodeId);
        node.setMissionVersionId(missionVersionId);
    }

    private Puzzle puzzle(boolean finalPuzzle) {
        Puzzle puzzle = new Puzzle(
                nodeId,
                "capital",
                "What is the capital of Greece?",
                "Athens",
                finalPuzzle
        );
        puzzle.setId(puzzleId);
        return puzzle;
    }

    private Puzzle externalPuzzle() {
        Puzzle puzzle = puzzle(false);

        puzzle.setType(PuzzleType.EXTERNAL_DATA);
        puzzle.setExternalSource("WIKIDATA");
        puzzle.setExternalQuery("Napoleon Bonaparte");
        puzzle.setExternalExpectedAnswer("Napoleon Bonaparte");
        puzzle.setExternalAcceptedAnswers(Set.of("Napoleon", "Napoleon I"));
        puzzle.setExternalCaseInsensitive(true);

        return puzzle;
    }

    /**
     * Configures the normal session lookup used by puzzle search operations.
     *
     * searchExternalPuzzle() still uses findById(), not findByIdForUpdate().
     */
    private void givenPlayerInPuzzleRoom(Puzzle puzzle) {
        when(sessionRepository.findById(sessionId))
                .thenReturn(Optional.of(session));

        when(memberRepository.findBySessionIdAndUserId(sessionId, userId))
                .thenReturn(Optional.of(member));

        when(puzzleRepository.findById(puzzleId))
                .thenReturn(Optional.of(puzzle));

        when(missionNodeRepository.findById(nodeId))
                .thenReturn(Optional.of(node));
    }

    /**
     * Configures the pessimistically locked session lookup used by submitAnswer().
     *
     * Final puzzles additionally call lockActiveSession(), which checks the
     * session status after acquiring the lock.
     */
    private void givenPlayerInPuzzleRoomForAnswer(Puzzle puzzle) {
        when(sessionRepository.findByIdForUpdate(sessionId))
                .thenReturn(Optional.of(session));

        when(memberRepository.findBySessionIdAndUserId(sessionId, userId))
                .thenReturn(Optional.of(member));

        when(puzzleRepository.findById(puzzleId))
                .thenReturn(Optional.of(puzzle));

        when(missionNodeRepository.findById(nodeId))
                .thenReturn(Optional.of(node));

        if (puzzle.isFinalPuzzle()) {
            when(sessionRepository.findStatusById(sessionId))
                    .thenReturn(Optional.of(MissionSessionStatus.ACTIVE));
        }
    }

    private Puzzle finalPuzzleRequiring(String... evidenceKeys) {
        Puzzle puzzle = new Puzzle(
                nodeId,
                "vault-final",
                "Enter the collection year and surname together (YEAR-SURNAME).",
                "1894-BLACKWOOD",
                true,
                Set.of(evidenceKeys)
        );
        puzzle.setId(puzzleId);
        return puzzle;
    }

    private Evidence evidence(String key, String title) {
        Evidence evidence = new Evidence(nodeId, key, title, "");
        evidence.setId(UUID.randomUUID());
        return evidence;
    }

    private void givenMissionEvidence(
            List<Evidence> required,
            List<SessionEvidenceDiscovery> discoveries
    ) {
        when(missionNodeRepository.findByMissionVersionId(missionVersionId))
                .thenReturn(List.of(node));

        when(evidenceRepository.findByNodeIdInAndEvidenceKeyIn(eq(List.of(nodeId)), any()))
                .thenReturn(required);

        when(discoveryRepository.findAllBySessionIdOrderByDiscoveredAtAsc(sessionId))
                .thenReturn(discoveries);
    }

    private SessionEvidenceDiscovery discovered(Evidence evidence, UUID byUserId) {
        return new SessionEvidenceDiscovery(
                sessionId,
                evidence.getId(),
                byUserId,
                Instant.now()
        );
    }

    @Test
    void finalPuzzleWithAllRequiredEvidenceCompletesMission() {
        Puzzle puzzle = finalPuzzleRequiring("catalogue-card", "signed-note");
        Evidence card = evidence("catalogue-card", "Catalogue Card");
        Evidence note = evidence("signed-note", "Signed Note");

        givenPlayerInPuzzleRoomForAnswer(puzzle);

        when(progressRepository.findBySessionIdAndPuzzleId(sessionId, puzzleId))
                .thenReturn(Optional.empty());

        givenMissionEvidence(
                List.of(card, note),
                List.of(discovered(card, userId), discovered(note, userId))
        );

        PuzzleAnswerResponse response =
                service.submitAnswer(sessionId, puzzleId, "1894-blackwood", userId);

        assertTrue(response.correct());
        assertTrue(response.missionCompleted());

        verify(missionSessionService).completeSession(session);
    }

    @Test
    void soloModeHidesCollaborativePuzzlesButKeepsOtherTypes() {
        Puzzle questionPuzzle = puzzle(false);

        Puzzle external = externalPuzzle();
        UUID externalPuzzleId = UUID.randomUUID();
        external.setId(externalPuzzleId);

        Puzzle collaborative = new Puzzle(
                nodeId,
                "team-cooperation",
                "Combine your findings.",
                null,
                false
        );
        UUID collaborativePuzzleId = UUID.randomUUID();
        collaborative.setId(collaborativePuzzleId);
        collaborative.setType(PuzzleType.COLLABORATIVE);

        when(sessionRepository.findById(sessionId))
                .thenReturn(Optional.of(session));

        when(memberRepository.findBySessionIdAndUserId(sessionId, userId))
                .thenReturn(Optional.of(member));

        when(missionNodeRepository.findById(nodeId))
                .thenReturn(Optional.of(node));

        when(puzzleRepository.findByNodeId(nodeId))
                .thenReturn(List.of(questionPuzzle, external, collaborative));

        when(progressRepository.findBySessionIdAndPuzzleIdIn(
                sessionId,
                List.of(puzzleId, externalPuzzleId)
        )).thenReturn(List.of());

        List<PuzzleResponse> result =
                service.getPuzzlesForNode(sessionId, nodeId, userId);

        assertEquals(2, result.size());

        assertTrue(result.stream().anyMatch(p -> p.id().equals(puzzleId)));
        assertTrue(result.stream().anyMatch(p -> p.id().equals(externalPuzzleId)));
        assertFalse(result.stream().anyMatch(
                p -> p.id().equals(collaborativePuzzleId)
        ));

        verify(progressRepository).findBySessionIdAndPuzzleIdIn(
                sessionId,
                List.of(puzzleId, externalPuzzleId)
        );
    }

    @Test
    void teamModeCanSeeCollaborativePuzzles() {
        session = new MissionSession(
                missionVersionId,
                SessionMode.TEAM,
                UUID.randomUUID(),
                userId
        );
        session.setId(sessionId);

        Puzzle questionPuzzle = puzzle(false);

        Puzzle collaborative = new Puzzle(
                nodeId,
                "team-cooperation",
                "Combine your findings.",
                null,
                false
        );
        UUID collaborativePuzzleId = UUID.randomUUID();
        collaborative.setId(collaborativePuzzleId);
        collaborative.setType(PuzzleType.COLLABORATIVE);

        when(sessionRepository.findById(sessionId))
                .thenReturn(Optional.of(session));

        when(memberRepository.findBySessionIdAndUserId(sessionId, userId))
                .thenReturn(Optional.of(member));

        when(missionNodeRepository.findById(nodeId))
                .thenReturn(Optional.of(node));

        when(puzzleRepository.findByNodeId(nodeId))
                .thenReturn(List.of(questionPuzzle, collaborative));

        when(progressRepository.findBySessionIdAndPuzzleIdIn(
                sessionId,
                List.of(puzzleId, collaborativePuzzleId)
        )).thenReturn(List.of());

        List<PuzzleResponse> result =
                service.getPuzzlesForNode(sessionId, nodeId, userId);

        assertEquals(2, result.size());
        assertTrue(result.stream().anyMatch(
                p -> p.id().equals(collaborativePuzzleId)
        ));
    }

    @Test
    void correctFinalAnswerWithMissingEvidenceDoesNotCompleteMission() {
        Puzzle puzzle = finalPuzzleRequiring("catalogue-card", "signed-note");
        Evidence card = evidence("catalogue-card", "Catalogue Card");
        Evidence note = evidence("signed-note", "Signed Note");

        givenPlayerInPuzzleRoomForAnswer(puzzle);

        when(progressRepository.findBySessionIdAndPuzzleId(sessionId, puzzleId))
                .thenReturn(Optional.empty());

        givenMissionEvidence(
                List.of(card, note),
                List.of(discovered(card, userId))
        );

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.submitAnswer(sessionId, puzzleId, "1894-BLACKWOOD", userId)
        );

        assertEquals(SessionException.Reason.MISSING_REQUIRED_EVIDENCE, exception.getReason());
        assertTrue(exception.getMessage().contains("Signed Note"));

        verify(missionSessionService, never()).completeSession(any());
    }

    @Test
    void missingEvidenceDoesNotConsumeAttempt() {
        Puzzle puzzle = finalPuzzleRequiring("catalogue-card");
        Evidence card = evidence("catalogue-card", "Catalogue Card");

        SessionPuzzleProgress progress = new SessionPuzzleProgress(sessionId, puzzleId);
        progress.recordAttempt();

        givenPlayerInPuzzleRoomForAnswer(puzzle);

        when(progressRepository.findBySessionIdAndPuzzleId(sessionId, puzzleId))
                .thenReturn(Optional.of(progress));

        givenMissionEvidence(List.of(card), List.of());

        assertThrows(
                SessionException.class,
                () -> service.submitAnswer(sessionId, puzzleId, "1894-BLACKWOOD", userId)
        );

        assertEquals(1, progress.getAttemptsUsed());
        assertFalse(progress.isSolved());

        verify(progressRepository, never()).save(any());
    }

    @Test
    void evidenceDiscoveredByDifferentTeamMembersIsEnough() {
        UUID teammateId = UUID.randomUUID();

        Puzzle puzzle = finalPuzzleRequiring("catalogue-card", "signed-note");
        Evidence card = evidence("catalogue-card", "Catalogue Card");
        Evidence note = evidence("signed-note", "Signed Note");

        givenPlayerInPuzzleRoomForAnswer(puzzle);

        when(progressRepository.findBySessionIdAndPuzzleId(sessionId, puzzleId))
                .thenReturn(Optional.empty());

        givenMissionEvidence(
                List.of(card, note),
                List.of(discovered(card, userId), discovered(note, teammateId))
        );

        PuzzleAnswerResponse response =
                service.submitAnswer(sessionId, puzzleId, "1894-BLACKWOOD", userId);

        assertTrue(response.missionCompleted());

        verify(missionSessionService).completeSession(session);
    }

    @Test
    void correctExternalAnswerSolvesPuzzleAndSavesProgress() {
        Puzzle puzzle = externalPuzzle();

        givenPlayerInPuzzleRoomForAnswer(puzzle);

        when(progressRepository.findBySessionIdAndPuzzleId(sessionId, puzzleId))
                .thenReturn(Optional.empty());

        when(externalPuzzleEvaluationDelegate.evaluateExternalPuzzle(
                eq(PuzzleType.EXTERNAL_DATA),
                eq(missionVersionId),
                eq(puzzleId),
                any(ExternalDataPuzzleConfiguration.class),
                eq("Napoleon")
        )).thenReturn(true);

        PuzzleAnswerResponse response =
                service.submitAnswer(sessionId, puzzleId, "Napoleon", userId);

        assertTrue(response.correct());
        assertTrue(response.solved());
        assertEquals(1, response.attemptsUsed());

        ArgumentCaptor<SessionPuzzleProgress> captor =
                ArgumentCaptor.forClass(SessionPuzzleProgress.class);

        verify(progressRepository).save(captor.capture());

        assertTrue(captor.getValue().isSolved());
        assertEquals(userId, captor.getValue().getSolvedByUserId());

        verify(externalPuzzleEvaluationDelegate).evaluateExternalPuzzle(
                eq(PuzzleType.EXTERNAL_DATA),
                eq(missionVersionId),
                eq(puzzleId),
                any(ExternalDataPuzzleConfiguration.class),
                eq("Napoleon")
        );

        verify(roomProgressService).onPuzzleSolved(sessionId, nodeId);
        verifyNoInteractions(missionSessionService);
    }

    @Test
    void wrongExternalAnswerCountsAsAttemptButDoesNotSolvePuzzle() {
        Puzzle puzzle = externalPuzzle();

        givenPlayerInPuzzleRoomForAnswer(puzzle);

        when(progressRepository.findBySessionIdAndPuzzleId(sessionId, puzzleId))
                .thenReturn(Optional.empty());

        when(externalPuzzleEvaluationDelegate.evaluateExternalPuzzle(
                eq(PuzzleType.EXTERNAL_DATA),
                eq(missionVersionId),
                eq(puzzleId),
                any(ExternalDataPuzzleConfiguration.class),
                eq("Julius Caesar")
        )).thenReturn(false);

        PuzzleAnswerResponse response =
                service.submitAnswer(sessionId, puzzleId, "Julius Caesar", userId);

        assertFalse(response.correct());
        assertFalse(response.solved());
        assertEquals(1, response.attemptsUsed());

        ArgumentCaptor<SessionPuzzleProgress> captor =
                ArgumentCaptor.forClass(SessionPuzzleProgress.class);

        verify(progressRepository).save(captor.capture());

        assertFalse(captor.getValue().isSolved());
        assertNull(captor.getValue().getSolvedByUserId());

        verifyNoInteractions(roomProgressService, missionSessionService);
    }

    @Test
    void unavailableExternalDataDoesNotConsumeAttemptOrSaveProgress() {
        Puzzle puzzle = externalPuzzle();

        givenPlayerInPuzzleRoomForAnswer(puzzle);

        SessionPuzzleProgress progress =
                new SessionPuzzleProgress(sessionId, puzzleId);

        when(progressRepository.findBySessionIdAndPuzzleId(sessionId, puzzleId))
                .thenReturn(Optional.of(progress));

        when(externalPuzzleEvaluationDelegate.evaluateExternalPuzzle(
                eq(PuzzleType.EXTERNAL_DATA),
                eq(missionVersionId),
                eq(puzzleId),
                any(ExternalDataPuzzleConfiguration.class),
                eq("Napoleon")
        )).thenThrow(new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "External data is temporarily unavailable"
        ));

        assertThrows(
                ResponseStatusException.class,
                () -> service.submitAnswer(
                        sessionId,
                        puzzleId,
                        "Napoleon",
                        userId
                )
        );

        assertEquals(0, progress.getAttemptsUsed());
        assertFalse(progress.isSolved());

        verify(progressRepository, never()).save(any());
        verifyNoInteractions(roomProgressService, missionSessionService);
    }

    @Test
    void wrongFinalAnswerWithAllEvidenceDoesNotCompleteMission() {
        Puzzle puzzle = finalPuzzleRequiring("catalogue-card");
        Evidence card = evidence("catalogue-card", "Catalogue Card");

        givenPlayerInPuzzleRoomForAnswer(puzzle);

        when(progressRepository.findBySessionIdAndPuzzleId(sessionId, puzzleId))
                .thenReturn(Optional.empty());

        givenMissionEvidence(
                List.of(card),
                List.of(discovered(card, userId))
        );

        PuzzleAnswerResponse response =
                service.submitAnswer(sessionId, puzzleId, "1900-SMITH", userId);

        assertFalse(response.correct());
        assertFalse(response.missionCompleted());
        assertEquals(1, response.attemptsUsed());

        verify(missionSessionService, never()).completeSession(any());
    }

    @Test
    void finalPuzzleIsRejectedWhenTeammateAlreadyCompletedMission() {
        Puzzle puzzle = finalPuzzleRequiring();

        when(sessionRepository.findByIdForUpdate(sessionId))
                .thenReturn(Optional.of(session));

        when(memberRepository.findBySessionIdAndUserId(sessionId, userId))
                .thenReturn(Optional.of(member));

        when(puzzleRepository.findById(puzzleId))
                .thenReturn(Optional.of(puzzle));

        when(missionNodeRepository.findById(nodeId))
                .thenReturn(Optional.of(node));

        when(sessionRepository.findStatusById(sessionId))
                .thenReturn(Optional.of(MissionSessionStatus.COMPLETED));

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.submitAnswer(sessionId, puzzleId, "1894-BLACKWOOD", userId)
        );

        assertEquals(SessionException.Reason.SESSION_NOT_ACTIVE, exception.getReason());

        verify(progressRepository, never()).save(any());
        verify(missionSessionService, never()).completeSession(any());
    }

    @Test
    void correctAnswerSolvesPuzzleAndSavesProgressForSession() {
        givenPlayerInPuzzleRoomForAnswer(puzzle(false));

        when(progressRepository.findBySessionIdAndPuzzleId(sessionId, puzzleId))
                .thenReturn(Optional.empty());

        PuzzleAnswerResponse response =
                service.submitAnswer(sessionId, puzzleId, "Athens", userId);

        assertTrue(response.correct());
        assertTrue(response.solved());
        assertFalse(response.missionCompleted());
        assertEquals(1, response.attemptsUsed());

        ArgumentCaptor<SessionPuzzleProgress> captor =
                ArgumentCaptor.forClass(SessionPuzzleProgress.class);

        verify(progressRepository).save(captor.capture());

        SessionPuzzleProgress saved = captor.getValue();

        assertEquals(sessionId, saved.getSessionId());
        assertEquals(puzzleId, saved.getPuzzleId());
        assertTrue(saved.isSolved());
        assertEquals(userId, saved.getSolvedByUserId());
        assertNotNull(saved.getSolvedAt());

        verify(missionSessionService, never()).completeSession(any());
        verify(roomProgressService).onPuzzleSolved(sessionId, nodeId);
    }

    @Test
    void wrongAnswerIsNotSolvedButCountsAsAttempt() {
        givenPlayerInPuzzleRoomForAnswer(puzzle(false));

        when(progressRepository.findBySessionIdAndPuzzleId(sessionId, puzzleId))
                .thenReturn(Optional.empty());

        PuzzleAnswerResponse response =
                service.submitAnswer(sessionId, puzzleId, "Thessaloniki", userId);

        assertFalse(response.correct());
        assertFalse(response.solved());
        assertEquals(1, response.attemptsUsed());

        ArgumentCaptor<SessionPuzzleProgress> captor =
                ArgumentCaptor.forClass(SessionPuzzleProgress.class);

        verify(progressRepository).save(captor.capture());

        assertFalse(captor.getValue().isSolved());
        assertNull(captor.getValue().getSolvedByUserId());

        verify(missionSessionService, never()).completeSession(any());
        verifyNoInteractions(roomProgressService);
    }

    @Test
    void answerIgnoresCaseAndExtraSpaces() {
        assertTrue(PuzzleService.isCorrect("  athens ", "Athens"));
        assertTrue(PuzzleService.isCorrect("New   York", "new york"));
        assertFalse(PuzzleService.isCorrect("Athen", "Athens"));
        assertFalse(PuzzleService.isCorrect(null, "Athens"));
    }

    @Test
    void solvingFinalPuzzleCompletesMission() {
        givenPlayerInPuzzleRoomForAnswer(puzzle(true));

        when(progressRepository.findBySessionIdAndPuzzleId(sessionId, puzzleId))
                .thenReturn(Optional.empty());

        PuzzleAnswerResponse response =
                service.submitAnswer(sessionId, puzzleId, "athens", userId);

        assertTrue(response.correct());
        assertTrue(response.missionCompleted());

        verify(missionSessionService).completeSession(session);
    }

    @Test
    void wrongAnswerOnFinalPuzzleDoesNotCompleteMission() {
        givenPlayerInPuzzleRoomForAnswer(puzzle(true));

        when(progressRepository.findBySessionIdAndPuzzleId(sessionId, puzzleId))
                .thenReturn(Optional.empty());

        PuzzleAnswerResponse response =
                service.submitAnswer(sessionId, puzzleId, "Sparta", userId);

        assertFalse(response.missionCompleted());

        verify(missionSessionService, never()).completeSession(any());
    }

    @Test
    void alreadySolvedPuzzleIsNotCountedAgain() {
        givenPlayerInPuzzleRoomForAnswer(puzzle(true));

        SessionPuzzleProgress solved =
                new SessionPuzzleProgress(sessionId, puzzleId);

        solved.recordAttempt();
        solved.markSolved(userId);

        when(progressRepository.findBySessionIdAndPuzzleId(sessionId, puzzleId))
                .thenReturn(Optional.of(solved));

        PuzzleAnswerResponse response =
                service.submitAnswer(sessionId, puzzleId, "anything", userId);

        assertTrue(response.solved());
        assertEquals(1, response.attemptsUsed());

        verify(progressRepository, never()).save(any());
        verify(missionSessionService, never()).completeSession(any());
    }

    @Test
    void playerInAnotherRoomCannotAnswer() {
        member.setCurrentNodeId(UUID.randomUUID());

        givenPlayerInPuzzleRoomForAnswer(puzzle(false));

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.submitAnswer(sessionId, puzzleId, "Athens", userId)
        );

        assertEquals(SessionException.Reason.NOT_IN_PUZZLE_ROOM, exception.getReason());

        verify(progressRepository, never()).save(any());
    }

    @Test
    void cannotAnswerInInactiveSession() {
        session.setStatus(MissionSessionStatus.COMPLETED);

        when(sessionRepository.findByIdForUpdate(sessionId))
                .thenReturn(Optional.of(session));

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.submitAnswer(sessionId, puzzleId, "Athens", userId)
        );

        assertEquals(SessionException.Reason.SESSION_NOT_ACTIVE, exception.getReason());

        verifyNoInteractions(progressRepository, missionSessionService);
    }

    @Test
    void puzzleOfAnotherMissionIsNotFound() {
        MissionNode otherMissionNode = new MissionNode();
        otherMissionNode.setId(nodeId);
        otherMissionNode.setMissionVersionId(UUID.randomUUID());

        when(sessionRepository.findByIdForUpdate(sessionId))
                .thenReturn(Optional.of(session));

        when(memberRepository.findBySessionIdAndUserId(sessionId, userId))
                .thenReturn(Optional.of(member));

        when(puzzleRepository.findById(puzzleId))
                .thenReturn(Optional.of(puzzle(false)));

        when(missionNodeRepository.findById(nodeId))
                .thenReturn(Optional.of(otherMissionNode));

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.submitAnswer(sessionId, puzzleId, "Athens", userId)
        );

        assertEquals(SessionException.Reason.PUZZLE_NOT_FOUND, exception.getReason());
    }

    @Test
    void nonMemberCannotAnswer() {
        when(sessionRepository.findByIdForUpdate(sessionId))
                .thenReturn(Optional.of(session));

        when(memberRepository.findBySessionIdAndUserId(sessionId, userId))
                .thenReturn(Optional.empty());

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.submitAnswer(sessionId, puzzleId, "Athens", userId)
        );

        assertEquals(SessionException.Reason.NOT_A_SESSION_MEMBER, exception.getReason());
    }

    @Test
    void playerSeesPuzzlesOfCurrentRoomWithSessionProgress() {
        Puzzle puzzle = puzzle(false);

        SessionPuzzleProgress progress =
                new SessionPuzzleProgress(sessionId, puzzleId);

        progress.recordAttempt();
        progress.recordAttempt();

        when(sessionRepository.findById(sessionId))
                .thenReturn(Optional.of(session));

        when(memberRepository.findBySessionIdAndUserId(sessionId, userId))
                .thenReturn(Optional.of(member));

        when(missionNodeRepository.findById(nodeId))
                .thenReturn(Optional.of(node));

        when(puzzleRepository.findByNodeId(nodeId))
                .thenReturn(List.of(puzzle));

        when(progressRepository.findBySessionIdAndPuzzleIdIn(sessionId, List.of(puzzleId)))
                .thenReturn(List.of(progress));

        List<PuzzleResponse> puzzles =
                service.getPuzzlesForNode(sessionId, nodeId, userId);

        assertEquals(1, puzzles.size());

        PuzzleResponse response = puzzles.get(0);

        assertEquals(puzzleId, response.id());
        assertEquals("What is the capital of Greece?", response.question());
        assertFalse(response.solved());
        assertEquals(2, response.attemptsUsed());
    }

    @Test
    void playerCannotSeePuzzlesOfAnotherRoom() {
        member.setCurrentNodeId(UUID.randomUUID());

        when(sessionRepository.findById(sessionId))
                .thenReturn(Optional.of(session));

        when(memberRepository.findBySessionIdAndUserId(sessionId, userId))
                .thenReturn(Optional.of(member));

        when(missionNodeRepository.findById(nodeId))
                .thenReturn(Optional.of(node));

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.getPuzzlesForNode(sessionId, nodeId, userId)
        );

        assertEquals(SessionException.Reason.NOT_IN_PUZZLE_ROOM, exception.getReason());

        verifyNoInteractions(puzzleRepository);
    }

    @Test
    void missingUserIsRejected() {
        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.submitAnswer(sessionId, puzzleId, "Athens", null)
        );

        assertEquals(SessionException.Reason.MISSING_CURRENT_USER, exception.getReason());
    }

    @Test
    void searchExternalPuzzleUsesConfiguredWikidataSource() {
        Puzzle puzzle = externalPuzzle();

        givenPlayerInPuzzleRoom(puzzle);

        List<PuzzleSearchResult> results = List.of(
                new PuzzleSearchResult(
                        "Q42",
                        "Douglas Adams",
                        "English writer and humorist",
                        "https://www.wikidata.org/wiki/Q42",
                        List.of(),
                        null,
                        null
                )
        );

        when(externalPuzzleSearchDelegate.search(
                ExternalSource.WIKIDATA,
                "Douglas Adams"
        )).thenReturn(results);

        PuzzleSearchResponse response = service.searchExternalPuzzle(
                sessionId,
                puzzleId,
                "  Douglas Adams  ",
                userId
        );

        assertEquals(puzzleId, response.puzzleId());
        assertEquals(ExternalSource.WIKIDATA, response.source());
        assertEquals("Douglas Adams", response.query());
        assertEquals(1, response.results().size());
        assertEquals("Q42", response.results().get(0).id());

        verify(externalPuzzleSearchDelegate).search(
                ExternalSource.WIKIDATA,
                "Douglas Adams"
        );

        verifyNoInteractions(progressRepository);
    }

    @Test
    void searchExternalPuzzleUsesConfiguredOpenLibrarySource() {
        Puzzle puzzle = externalPuzzle();
        puzzle.setExternalSource("OPEN_LIBRARY");

        givenPlayerInPuzzleRoom(puzzle);

        List<PuzzleSearchResult> results = List.of(
                new PuzzleSearchResult(
                        "/works/OL123W",
                        "The Hobbit",
                        null,
                        "https://openlibrary.org/works/OL123W",
                        List.of("J. R. R. Tolkien"),
                        1937,
                        150
                )
        );

        when(externalPuzzleSearchDelegate.search(
                ExternalSource.OPEN_LIBRARY,
                "The Hobbit"
        )).thenReturn(results);

        PuzzleSearchResponse response = service.searchExternalPuzzle(
                sessionId,
                puzzleId,
                "The Hobbit",
                userId
        );

        assertEquals(ExternalSource.OPEN_LIBRARY, response.source());
        assertEquals("The Hobbit", response.query());
        assertEquals(1, response.results().size());
        assertEquals("The Hobbit", response.results().get(0).title());

        assertEquals(
                "J. R. R. Tolkien",
                response.results().get(0).authors().get(0)
        );

        verify(externalPuzzleSearchDelegate).search(
                ExternalSource.OPEN_LIBRARY,
                "The Hobbit"
        );

        verifyNoInteractions(progressRepository);
    }

    @Test
    void searchExternalPuzzleReturnsEmptyResults() {
        Puzzle puzzle = externalPuzzle();

        givenPlayerInPuzzleRoom(puzzle);

        when(externalPuzzleSearchDelegate.search(
                ExternalSource.WIKIDATA,
                "Unknown entity"
        )).thenReturn(List.of());

        PuzzleSearchResponse response = service.searchExternalPuzzle(
                sessionId,
                puzzleId,
                "Unknown entity",
                userId
        );

        assertTrue(response.results().isEmpty());
        assertEquals(ExternalSource.WIKIDATA, response.source());

        verifyNoInteractions(progressRepository);
    }

    @Test
    void cannotSearchQuestionPuzzle() {
        Puzzle puzzle = puzzle(false);

        givenPlayerInPuzzleRoom(puzzle);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.searchExternalPuzzle(
                        sessionId,
                        puzzleId,
                        "Athens",
                        userId
                )
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());

        verifyNoInteractions(externalPuzzleSearchDelegate);
    }

    @Test
    void blankSearchQueryIsRejected() {
        Puzzle puzzle = externalPuzzle();

        givenPlayerInPuzzleRoom(puzzle);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.searchExternalPuzzle(
                        sessionId,
                        puzzleId,
                        "   ",
                        userId
                )
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());

        verifyNoInteractions(externalPuzzleSearchDelegate);
    }

    @Test
    void searchQueryLongerThan255CharactersIsRejected() {
        Puzzle puzzle = externalPuzzle();

        givenPlayerInPuzzleRoom(puzzle);

        String query = "a".repeat(256);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.searchExternalPuzzle(
                        sessionId,
                        puzzleId,
                        query,
                        userId
                )
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());

        verifyNoInteractions(externalPuzzleSearchDelegate);
    }

    @Test
    void playerInAnotherRoomCannotSearchExternalPuzzle() {
        Puzzle puzzle = externalPuzzle();

        givenPlayerInPuzzleRoom(puzzle);

        member.setCurrentNodeId(UUID.randomUUID());

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.searchExternalPuzzle(
                        sessionId,
                        puzzleId,
                        "Douglas Adams",
                        userId
                )
        );

        assertEquals(
                SessionException.Reason.NOT_IN_PUZZLE_ROOM,
                exception.getReason()
        );

        verifyNoInteractions(externalPuzzleSearchDelegate);
    }

    @Test
    void puzzleOfAnotherMissionCannotBeSearched() {
        Puzzle puzzle = externalPuzzle();

        givenPlayerInPuzzleRoom(puzzle);

        node.setMissionVersionId(UUID.randomUUID());

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.searchExternalPuzzle(
                        sessionId,
                        puzzleId,
                        "Douglas Adams",
                        userId
                )
        );

        assertEquals(
                SessionException.Reason.PUZZLE_NOT_FOUND,
                exception.getReason()
        );

        verifyNoInteractions(externalPuzzleSearchDelegate);
    }

    @Test
    void nonMemberCannotSearchExternalPuzzle() {
        when(sessionRepository.findById(sessionId))
                .thenReturn(Optional.of(session));

        when(memberRepository.findBySessionIdAndUserId(sessionId, userId))
                .thenReturn(Optional.empty());

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.searchExternalPuzzle(
                        sessionId,
                        puzzleId,
                        "Douglas Adams",
                        userId
                )
        );

        assertEquals(
                SessionException.Reason.NOT_A_SESSION_MEMBER,
                exception.getReason()
        );

        verifyNoInteractions(externalPuzzleSearchDelegate);
    }

    @Test
    void cannotSearchInInactiveSession() {
        session.setStatus(MissionSessionStatus.COMPLETED);

        when(sessionRepository.findById(sessionId))
                .thenReturn(Optional.of(session));

        SessionException exception = assertThrows(
                SessionException.class,
                () -> service.searchExternalPuzzle(
                        sessionId,
                        puzzleId,
                        "Douglas Adams",
                        userId
                )
        );

        assertEquals(
                SessionException.Reason.SESSION_NOT_ACTIVE,
                exception.getReason()
        );

        verifyNoInteractions(externalPuzzleSearchDelegate);
    }

    @Test
    void temporarySearchFailureDoesNotConsumePuzzleAttempt() {
        Puzzle puzzle = externalPuzzle();

        givenPlayerInPuzzleRoom(puzzle);

        when(externalPuzzleSearchDelegate.search(
                ExternalSource.WIKIDATA,
                "Douglas Adams"
        )).thenThrow(new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "External data search is currently unavailable."
        ));

        assertThrows(
                ResponseStatusException.class,
                () -> service.searchExternalPuzzle(
                        sessionId,
                        puzzleId,
                        "Douglas Adams",
                        userId
                )
        );

        verifyNoInteractions(progressRepository);

        verify(externalPuzzleSearchDelegate).search(
                ExternalSource.WIKIDATA,
                "Douglas Adams"
        );
    }
}