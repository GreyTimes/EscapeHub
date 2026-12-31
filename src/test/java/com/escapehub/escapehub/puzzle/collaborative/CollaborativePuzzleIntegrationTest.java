package com.escapehub.escapehub.puzzle.collaborative;

import com.escapehub.escapehub.mission.map.entity.MissionNode;
import com.escapehub.escapehub.mission.map.repository.MissionNodeRepository;
import com.escapehub.escapehub.mission.progression.entity.NodeProgressStatus;
import com.escapehub.escapehub.mission.progression.entity.SessionNodeProgress;
import com.escapehub.escapehub.mission.progression.repository.SessionNodeProgressRepository;
import com.escapehub.escapehub.mission.session.entity.MissionSession;
import com.escapehub.escapehub.mission.session.entity.SessionMember;
import com.escapehub.escapehub.mission.session.entity.SessionMode;
import com.escapehub.escapehub.mission.session.repository.MissionSessionRepository;
import com.escapehub.escapehub.mission.session.repository.SessionMemberRepository;
import com.escapehub.escapehub.puzzle.collaborative.entity.PuzzleContribution;
import com.escapehub.escapehub.puzzle.collaborative.entity.SessionPuzzleAssignment;
import com.escapehub.escapehub.puzzle.collaborative.entity.SessionPuzzleAssignmentStatus;
import com.escapehub.escapehub.puzzle.collaborative.repository.PuzzleContributionRepository;
import com.escapehub.escapehub.puzzle.collaborative.repository.SessionPuzzleAssignmentRepository;
import com.escapehub.escapehub.puzzle.collaborative.service.CollaborativePuzzleService;
import com.escapehub.escapehub.puzzle.dto.CollaborativeContributionAnswerResponse;
import com.escapehub.escapehub.puzzle.dto.CollaborativeContributionResponse;
import com.escapehub.escapehub.puzzle.entity.Puzzle;
import com.escapehub.escapehub.puzzle.entity.PuzzleType;
import com.escapehub.escapehub.puzzle.entity.SessionPuzzleProgress;
import com.escapehub.escapehub.puzzle.repository.PuzzleRepository;
import com.escapehub.escapehub.puzzle.repository.SessionPuzzleProgressRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class CollaborativePuzzleIntegrationTest {

    @Autowired
    private CollaborativePuzzleService service;

    @Autowired
    private MissionSessionRepository sessionRepository;

    @Autowired
    private SessionMemberRepository memberRepository;

    @Autowired
    private MissionNodeRepository nodeRepository;

    @Autowired
    private PuzzleRepository puzzleRepository;

    @Autowired
    private PuzzleContributionRepository contributionRepository;

    @Autowired
    private SessionPuzzleAssignmentRepository assignmentRepository;

    @Autowired
    private SessionPuzzleProgressRepository progressRepository;

    @Autowired
    private SessionNodeProgressRepository nodeProgressRepository;

    /**
     * Creates a complete Team Mode fixture using the real PostgreSQL database.
     *
     * Every test gets its own mission version, session, node and puzzle.
     */
    private Fixture createFixture(int playerCount) {

        UUID userA = UUID.randomUUID();
        UUID userB = UUID.randomUUID();

        UUID missionVersionId = UUID.randomUUID();
        UUID teamId = UUID.randomUUID();

        MissionNode node = new MissionNode();
        node.setMissionVersionId(missionVersionId);
        node.setNodeKey("collaborative-room");
        node.setTitle("Collaborative Room");
        node.setDescription("Integration test room.");
        node.setMapX(50);
        node.setMapY(50);
        node.setStartingNode(true);

        node = nodeRepository.saveAndFlush(node);

        MissionSession session = new MissionSession(
                missionVersionId,
                SessionMode.TEAM,
                teamId,
                userA
        );

        session = sessionRepository.saveAndFlush(session);

        List<SessionMember> members = new ArrayList<>();

        List<UUID> userIds = List.of(userA, userB);

        for (int i = 0; i < playerCount; i++) {
            SessionMember member = new SessionMember(
                    session.getId(),
                    userIds.get(i)
            );

            member.setCurrentNodeId(node.getId());
            members.add(member);
        }

        memberRepository.saveAllAndFlush(members);

        Puzzle puzzle = new Puzzle(
                node.getId(),
                "team-investigation",
                "Work together to investigate the archive.",
                null,
                false
        );

        puzzle.setType(PuzzleType.COLLABORATIVE);
        puzzle.setRequiredPlayers(2);

        puzzle = puzzleRepository.saveAndFlush(puzzle);

        List<PuzzleContribution> contributions =
                contributionRepository.saveAllAndFlush(List.of(
                        new PuzzleContribution(
                                puzzle.getId(),
                                "ledger",
                                "What year appears in the archive ledger?",
                                "1894",
                                0
                        ),
                        new PuzzleContribution(
                                puzzle.getId(),
                                "letter",
                                "What surname appears on the curator's letter?",
                                "Blackwood",
                                1
                        )
                ));

        return new Fixture(
                session,
                node,
                puzzle,
                userA,
                userB,
                contributions
        );
    }

    private record Fixture(
            MissionSession session,
            MissionNode node,
            Puzzle puzzle,
            UUID userA,
            UUID userB,
            List<PuzzleContribution> contributions
    ) {
    }

    /**
     * Runs two operations at approximately the same time.
     *
     * Each operation calls a Spring-managed service method and therefore
     * obtains its own database transaction.
     */
    private <T> List<T> executeConcurrently(
            Callable<T> first,
            Callable<T> second
    ) throws Exception {

        ExecutorService executor = Executors.newFixedThreadPool(2);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try {
            Future<T> firstResult = executor.submit(() -> {
                ready.countDown();

                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException(
                            "Concurrent test start timed out."
                    );
                }

                return first.call();
            });

            Future<T> secondResult = executor.submit(() -> {
                ready.countDown();

                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException(
                            "Concurrent test start timed out."
                    );
                }

                return second.call();
            });

            assertTrue(
                    ready.await(10, TimeUnit.SECONDS),
                    "Both concurrent operations must be ready."
            );

            start.countDown();

            return List.of(
                    firstResult.get(30, TimeUnit.SECONDS),
                    secondResult.get(30, TimeUnit.SECONDS)
            );

        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void assignmentsArePersistedAndRecoveredFromDatabase() {

        Fixture fixture = createFixture(2);

        CollaborativeContributionResponse responseA =
                service.getContributionForPlayer(
                        fixture.session().getId(),
                        fixture.puzzle().getId(),
                        fixture.userA()
                );

        CollaborativeContributionResponse responseB =
                service.getContributionForPlayer(
                        fixture.session().getId(),
                        fixture.puzzle().getId(),
                        fixture.userB()
                );

        assertNotNull(responseA.contribution());
        assertNotNull(responseB.contribution());

        assertNotEquals(
                responseA.contribution().id(),
                responseB.contribution().id()
        );

        List<SessionPuzzleAssignment> assignments =
                assignmentRepository.findBySessionIdAndPuzzleId(
                        fixture.session().getId(),
                        fixture.puzzle().getId()
                );

        assertEquals(2, assignments.size());

        assertEquals(
                2,
                assignments.stream()
                        .map(SessionPuzzleAssignment::getUserId)
                        .distinct()
                        .count()
        );

        assertEquals(
                2,
                assignments.stream()
                        .map(SessionPuzzleAssignment::getContributionId)
                        .distinct()
                        .count()
        );

        // Retrieve again. Existing assignments must be reused.
        CollaborativeContributionResponse recovered =
                service.getContributionForPlayer(
                        fixture.session().getId(),
                        fixture.puzzle().getId(),
                        fixture.userA()
                );

        assertEquals(
                responseA.contribution().id(),
                recovered.contribution().id()
        );

        assertEquals(2, assignmentRepository.findBySessionIdAndPuzzleId(
                fixture.session().getId(),
                fixture.puzzle().getId()
        ).size());
    }

    @Test
    void insufficientPlayersDoNotCreateAssignments() {

        Fixture fixture = createFixture(1);

        var exception = assertThrows(
                com.escapehub.escapehub.mission.session.service.SessionException.class,
                () -> service.getOrCreateAssignmentForPlayer(
                        fixture.session().getId(),
                        fixture.puzzle().getId(),
                        fixture.userA()
                )
        );

        assertEquals(
                com.escapehub.escapehub.mission.session.service.SessionException.Reason.NOT_ENOUGH_PARTICIPANTS,
                exception.getReason()
        );

        assertTrue(
                assignmentRepository.findBySessionIdAndPuzzleId(
                        fixture.session().getId(),
                        fixture.puzzle().getId()
                ).isEmpty()
        );
    }

    @Test
    void concurrentAssignmentRequestsDoNotCreateDuplicates()
            throws Exception {

        Fixture fixture = createFixture(2);

        List<SessionPuzzleAssignment> results = executeConcurrently(
                () -> service.getOrCreateAssignmentForPlayer(
                        fixture.session().getId(),
                        fixture.puzzle().getId(),
                        fixture.userA()
                ),
                () -> service.getOrCreateAssignmentForPlayer(
                        fixture.session().getId(),
                        fixture.puzzle().getId(),
                        fixture.userB()
                )
        );

        assertNotNull(results.get(0));
        assertNotNull(results.get(1));

        assertNotEquals(
                results.get(0).getContributionId(),
                results.get(1).getContributionId()
        );

        List<SessionPuzzleAssignment> persisted =
                assignmentRepository.findBySessionIdAndPuzzleId(
                        fixture.session().getId(),
                        fixture.puzzle().getId()
                );

        assertEquals(2, persisted.size());

        assertEquals(
                2,
                persisted.stream()
                        .map(SessionPuzzleAssignment::getUserId)
                        .distinct()
                        .count()
        );

        assertEquals(
                2,
                persisted.stream()
                        .map(SessionPuzzleAssignment::getContributionId)
                        .distinct()
                        .count()
        );
    }

    @Test
    void concurrentSubmissionsCompletePuzzleAndRoomExactlyOnce()
            throws Exception {

        Fixture fixture = createFixture(2);

        // Activate assignment creation and retrieve each player's contribution.
        CollaborativeContributionResponse responseA =
                service.getContributionForPlayer(
                        fixture.session().getId(),
                        fixture.puzzle().getId(),
                        fixture.userA()
                );

        CollaborativeContributionResponse responseB =
                service.getContributionForPlayer(
                        fixture.session().getId(),
                        fixture.puzzle().getId(),
                        fixture.userB()
                );

        PuzzleContribution contributionA =
                contributionRepository.findById(
                        responseA.contribution().id()
                ).orElseThrow();

        PuzzleContribution contributionB =
                contributionRepository.findById(
                        responseB.contribution().id()
                ).orElseThrow();

        assertNotEquals(
                contributionA.getId(),
                contributionB.getId()
        );

        // Both players submit correct answers concurrently.
        List<CollaborativeContributionAnswerResponse> responses =
                executeConcurrently(
                        () -> service.submitContribution(
                                fixture.session().getId(),
                                fixture.puzzle().getId(),
                                contributionA.getCorrectAnswer(),
                                fixture.userA()
                        ),
                        () -> service.submitContribution(
                                fixture.session().getId(),
                                fixture.puzzle().getId(),
                                contributionB.getCorrectAnswer(),
                                fixture.userB()
                        )
                );

        assertTrue(responses.get(0).correct());
        assertTrue(responses.get(1).correct());

        assertTrue(responses.get(0).contributionSolved());
        assertTrue(responses.get(1).contributionSolved());

        // Exactly the last successful submission completes the aggregate puzzle.
        assertEquals(
                1,
                responses.stream()
                        .filter(
                                CollaborativeContributionAnswerResponse::puzzleSolved
                        )
                        .count()
        );

        List<SessionPuzzleAssignment> assignments =
                assignmentRepository.findBySessionIdAndPuzzleId(
                        fixture.session().getId(),
                        fixture.puzzle().getId()
                );

        assertEquals(2, assignments.size());

        assertTrue(assignments.stream().allMatch(
                SessionPuzzleAssignment::isSolved
        ));

        assertTrue(assignments.stream().allMatch(
                assignment ->
                        assignment.getStatus()
                                == SessionPuzzleAssignmentStatus.SOLVED
        ));

        SessionPuzzleProgress progress =
                progressRepository.findBySessionIdAndPuzzleId(
                        fixture.session().getId(),
                        fixture.puzzle().getId()
                ).orElseThrow();

        assertTrue(progress.isSolved());
        assertEquals(2, progress.getAttemptsUsed());

        // Aggregate completion must not attribute the entire team puzzle
        // to an individual player.
        assertNull(progress.getSolvedByUserId());

        // The real RoomProgressService must complete this room.
        SessionNodeProgress nodeProgress =
                nodeProgressRepository.findBySessionIdAndNodeId(
                        fixture.session().getId(),
                        fixture.node().getId()
                ).orElseThrow();

        assertEquals(
                NodeProgressStatus.COMPLETED,
                nodeProgress.getStatus()
        );
    }

    @Test
    void databaseRejectsDuplicatePlayerAssignments() {

        Fixture fixture = createFixture(2);

        PuzzleContribution contributionA = fixture.contributions().get(0);
        PuzzleContribution contributionB = fixture.contributions().get(1);

        assignmentRepository.saveAndFlush(
                new SessionPuzzleAssignment(
                        fixture.session().getId(),
                        fixture.puzzle().getId(),
                        contributionA.getId(),
                        fixture.userA()
                )
        );

        // Same player, different contribution.
        assertThrows(
                DataIntegrityViolationException.class,
                () -> assignmentRepository.saveAndFlush(
                        new SessionPuzzleAssignment(
                                fixture.session().getId(),
                                fixture.puzzle().getId(),
                                contributionB.getId(),
                                fixture.userA()
                        )
                )
        );
    }

    @Test
    void databaseRejectsDuplicateContributionAssignments() {

        Fixture fixture = createFixture(2);

        PuzzleContribution contributionA = fixture.contributions().get(0);

        assignmentRepository.saveAndFlush(
                new SessionPuzzleAssignment(
                        fixture.session().getId(),
                        fixture.puzzle().getId(),
                        contributionA.getId(),
                        fixture.userA()
                )
        );

        // Different player, same contribution.
        assertThrows(
                DataIntegrityViolationException.class,
                () -> assignmentRepository.saveAndFlush(
                        new SessionPuzzleAssignment(
                                fixture.session().getId(),
                                fixture.puzzle().getId(),
                                contributionA.getId(),
                                fixture.userB()
                        )
                )
        );
    }
}
