package com.escapehub.escapehub.puzzle.collaborative;

import com.escapehub.escapehub.mission.map.entity.MissionNode;
import com.escapehub.escapehub.mission.map.repository.MissionNodeRepository;
import com.escapehub.escapehub.mission.progression.entity.NodeProgressStatus;
import com.escapehub.escapehub.mission.progression.entity.SessionNodeProgress;
import com.escapehub.escapehub.mission.progression.repository.SessionNodeProgressRepository;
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
import com.escapehub.escapehub.puzzle.collaborative.service.CollaborativePuzzleService;
import com.escapehub.escapehub.puzzle.dto.CollaborativeContributionAnswerResponse;
import com.escapehub.escapehub.puzzle.dto.CollaborativeContributionResponse;
import com.escapehub.escapehub.puzzle.entity.Puzzle;
import com.escapehub.escapehub.puzzle.entity.PuzzleType;
import com.escapehub.escapehub.puzzle.entity.SessionPuzzleProgress;
import com.escapehub.escapehub.puzzle.repository.PuzzleRepository;
import com.escapehub.escapehub.puzzle.repository.SessionPuzzleProgressRepository;
import org.junit.jupiter.api.function.Executable;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

abstract class CollaborativeIntegrationSupport {

    private static final List<String[]> CONTRIBUTION_DATA = List.of(
            new String[]{"ledger", "What year appears in the archive ledger?", "1894"},
            new String[]{"letter", "What surname appears on the curator's letter?", "Blackwood"},
            new String[]{"clock", "What time is the broken clock stuck at?", "Quarter past nine"},
            new String[]{"map", "Which harbour is circled on the old map?", "Port Ellis"}
    );

    @Autowired
    protected CollaborativePuzzleService service;

    @Autowired
    protected MissionSessionRepository sessionRepository;

    @Autowired
    protected SessionMemberRepository memberRepository;

    @Autowired
    protected MissionNodeRepository nodeRepository;

    @Autowired
    protected PuzzleRepository puzzleRepository;

    @Autowired
    protected PuzzleContributionRepository contributionRepository;

    @Autowired
    protected SessionPuzzleAssignmentRepository assignmentRepository;

    @Autowired
    protected SessionPuzzleProgressRepository progressRepository;

    @Autowired
    protected SessionNodeProgressRepository nodeProgressRepository;

    protected record Fixture(
            MissionSession session,
            MissionNode node,
            Puzzle puzzle,
            List<UUID> players,
            List<PuzzleContribution> contributions
    ) {
        UUID sessionId() {
            return session.getId();
        }

        UUID puzzleId() {
            return puzzle.getId();
        }

        UUID player(int index) {
            return players.get(index);
        }
    }

    protected record Outcome<T>(T value, Throwable error) {
        boolean failed() {
            return error != null;
        }
    }

    protected Fixture teamFixture(int playerCount, int requiredPlayers) {
        return fixture(SessionMode.TEAM, playerCount, requiredPlayers, false);
    }

    protected Fixture fixture(
            SessionMode mode,
            int playerCount,
            int requiredPlayers,
            boolean finalPuzzle
    ) {
        return fixture(mode, playerCount, requiredPlayers, finalPuzzle, Set.of());
    }

    protected Fixture fixture(
            SessionMode mode,
            int playerCount,
            int requiredPlayers,
            boolean finalPuzzle,
            Set<String> requiredEvidenceKeys
    ) {
        if (requiredPlayers > CONTRIBUTION_DATA.size()) {
            throw new IllegalArgumentException("Not enough contribution data.");
        }

        UUID missionVersionId = UUID.randomUUID();
        List<UUID> players = new ArrayList<>();

        for (int i = 0; i < playerCount; i++) {
            players.add(UUID.randomUUID());
        }

        MissionNode node = createNode(missionVersionId, "collaborative-room", true);

        MissionSession session = new MissionSession(
                missionVersionId,
                mode,
                mode == SessionMode.TEAM ? UUID.randomUUID() : null,
                players.get(0)
        );

        session = sessionRepository.saveAndFlush(session);

        for (UUID player : players) {
            SessionMember member = new SessionMember(session.getId(), player);
            member.setCurrentNodeId(node.getId());
            memberRepository.saveAndFlush(member);
        }

        Puzzle puzzle = new Puzzle(
                node.getId(),
                "team-investigation",
                "Work together to investigate the archive.",
                null,
                finalPuzzle
        );

        puzzle.setType(PuzzleType.COLLABORATIVE);
        puzzle.setRequiredPlayers(requiredPlayers);
        puzzle.setRequiredEvidenceKeys(requiredEvidenceKeys);
        puzzle = puzzleRepository.saveAndFlush(puzzle);

        List<PuzzleContribution> contributions = new ArrayList<>();

        for (int i = 0; i < requiredPlayers; i++) {
            String[] data = CONTRIBUTION_DATA.get(i);

            contributions.add(new PuzzleContribution(
                    puzzle.getId(),
                    data[0],
                    data[1],
                    data[2],
                    i
            ));
        }

        contributions = contributionRepository.saveAllAndFlush(contributions);

        return new Fixture(session, node, puzzle, players, contributions);
    }

    protected MissionNode createNode(
            UUID missionVersionId,
            String nodeKey,
            boolean startingNode
    ) {
        MissionNode node = new MissionNode();
        node.setMissionVersionId(missionVersionId);
        node.setNodeKey(nodeKey);
        node.setTitle("Room " + nodeKey);
        node.setDescription("Integration test room.");
        node.setMapX(50);
        node.setMapY(50);
        node.setStartingNode(startingNode);

        return nodeRepository.saveAndFlush(node);
    }

    protected Puzzle createQuestionPuzzle(
            Fixture fixture,
            String puzzleKey,
            String correctAnswer
    ) {
        Puzzle puzzle = new Puzzle(
                fixture.node().getId(),
                puzzleKey,
                "Which word is carved above the door?",
                correctAnswer,
                false
        );

        return puzzleRepository.saveAndFlush(puzzle);
    }

    protected CollaborativeContributionResponse contributionOf(
            Fixture fixture,
            UUID player
    ) {
        return service.getContributionForPlayer(
                fixture.sessionId(),
                fixture.puzzleId(),
                player
        );
    }

    protected void activate(Fixture fixture) {
        contributionOf(fixture, fixture.player(0));
    }

    protected CollaborativeContributionAnswerResponse submit(
            Fixture fixture,
            UUID player,
            String answer
    ) {
        return service.submitContribution(
                fixture.sessionId(),
                fixture.puzzleId(),
                answer,
                player
        );
    }

    protected CollaborativeContributionAnswerResponse submitCorrect(
            Fixture fixture,
            UUID player
    ) {
        return submit(fixture, player, correctAnswerFor(fixture, player));
    }

    protected Optional<SessionPuzzleAssignment> assignmentOf(
            Fixture fixture,
            UUID player
    ) {
        return assignmentRepository.findBySessionIdAndPuzzleIdAndUserId(
                fixture.sessionId(),
                fixture.puzzleId(),
                player
        );
    }

    protected SessionPuzzleAssignment requireAssignment(
            Fixture fixture,
            UUID player
    ) {
        return assignmentOf(fixture, player).orElseThrow();
    }

    protected List<SessionPuzzleAssignment> assignments(Fixture fixture) {
        return assignmentRepository.findBySessionIdAndPuzzleId(
                fixture.sessionId(),
                fixture.puzzleId()
        );
    }

    protected String correctAnswerFor(Fixture fixture, UUID player) {
        UUID contributionId = requireAssignment(fixture, player).getContributionId();

        return fixture.contributions().stream()
                .filter(contribution -> contribution.getId().equals(contributionId))
                .findFirst()
                .orElseThrow()
                .getCorrectAnswer();
    }

    protected String correctAnswerOfAnotherPlayer(Fixture fixture, UUID player) {
        UUID contributionId = requireAssignment(fixture, player).getContributionId();

        return fixture.contributions().stream()
                .filter(contribution -> !contribution.getId().equals(contributionId))
                .findFirst()
                .orElseThrow()
                .getCorrectAnswer();
    }

    protected Optional<SessionPuzzleProgress> progress(Fixture fixture) {
        return progressRepository.findBySessionIdAndPuzzleId(
                fixture.sessionId(),
                fixture.puzzleId()
        );
    }

    protected Optional<NodeProgressStatus> roomStatus(Fixture fixture) {
        return nodeProgressRepository.findBySessionIdAndNodeId(
                        fixture.sessionId(),
                        fixture.node().getId()
                )
                .map(SessionNodeProgress::getStatus);
    }

    protected MissionSession reloadSession(Fixture fixture) {
        return sessionRepository.findById(fixture.sessionId()).orElseThrow();
    }

    protected SessionMember member(Fixture fixture, UUID player) {
        return memberRepository.findBySessionIdAndUserId(
                fixture.sessionId(),
                player
        ).orElseThrow();
    }

    protected void setParticipation(
            Fixture fixture,
            UUID player,
            ParticipationStatus status
    ) {
        SessionMember member = member(fixture, player);
        member.setParticipationStatus(status);
        memberRepository.saveAndFlush(member);
    }

    protected void moveTo(Fixture fixture, UUID player, UUID nodeId) {
        SessionMember member = member(fixture, player);
        member.setCurrentNodeId(nodeId);
        memberRepository.saveAndFlush(member);
    }

    protected SessionException.Reason rejectionReason(Executable executable) {
        return assertThrows(SessionException.class, executable).getReason();
    }

    protected void assertRejected(
            SessionException.Reason expected,
            Executable executable
    ) {
        assertEquals(expected, rejectionReason(executable));
    }

    protected <T> List<Outcome<T>> runConcurrently(List<Callable<T>> tasks)
            throws InterruptedException {

        ExecutorService executor = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch ready = new CountDownLatch(tasks.size());
        CountDownLatch start = new CountDownLatch(1);
        List<Future<T>> futures = new ArrayList<>();

        try {
            for (Callable<T> task : tasks) {
                futures.add(executor.submit(() -> {
                    ready.countDown();

                    if (!start.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Concurrent start timed out.");
                    }

                    return task.call();
                }));
            }

            assertTrue(
                    ready.await(10, TimeUnit.SECONDS),
                    "All concurrent operations must be ready."
            );

            start.countDown();

            List<Outcome<T>> outcomes = new ArrayList<>();

            for (Future<T> future : futures) {
                try {
                    outcomes.add(new Outcome<>(future.get(30, TimeUnit.SECONDS), null));
                } catch (ExecutionException exception) {
                    outcomes.add(new Outcome<>(null, exception.getCause()));
                } catch (java.util.concurrent.TimeoutException exception) {
                    outcomes.add(new Outcome<>(null, exception));
                }
            }

            return outcomes;
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    protected <T> List<T> valuesOf(List<Outcome<T>> outcomes) {
        List<T> values = new ArrayList<>();

        for (Outcome<T> outcome : outcomes) {
            if (outcome.failed()) {
                throw new AssertionError(
                        "Concurrent operation failed unexpectedly.",
                        outcome.error()
                );
            }

            values.add(outcome.value());
        }

        return values;
    }
}
