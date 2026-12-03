package com.escapehub.escapehub.integration.snapshot;

import com.escapehub.escapehub.integration.openlibrary.service.OpenLibraryService;
import com.escapehub.escapehub.integration.wikidata.service.WikidataService;
import com.escapehub.escapehub.mission.map.entity.MissionNode;
import com.escapehub.escapehub.mission.map.repository.MissionNodeRepository;
import com.escapehub.escapehub.puzzle.entity.Puzzle;
import com.escapehub.escapehub.puzzle.entity.PuzzleType;
import com.escapehub.escapehub.puzzle.repository.PuzzleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class ExternalDataSnapshotPreparationService {

    private static final Logger log =
            LoggerFactory.getLogger(ExternalDataSnapshotPreparationService.class);

    private final MissionNodeRepository nodeRepository;
    private final PuzzleRepository puzzleRepository;
    private final ExternalDataSnapshotService snapshotService;
    private final WikidataService wikidataService;
    private final OpenLibraryService openLibraryService;

    public ExternalDataSnapshotPreparationService(
            MissionNodeRepository nodeRepository,
            PuzzleRepository puzzleRepository,
            ExternalDataSnapshotService snapshotService,
            WikidataService wikidataService,
            OpenLibraryService openLibraryService
    ) {
        this.nodeRepository = nodeRepository;
        this.puzzleRepository = puzzleRepository;
        this.snapshotService = snapshotService;
        this.wikidataService = wikidataService;
        this.openLibraryService = openLibraryService;
    }

    /**
     * Runs only after the mission import transaction has committed.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handlePreparationRequest(
            MissionVersionSnapshotPreparationRequestedEvent event
    ) {
        try {
            prepareSnapshots(event.missionVersionId());
        } catch (RuntimeException exception) {
            log.error(
                    "Failed to prepare external snapshots for mission version {}.",
                    event.missionVersionId(),
                    exception
            );
        }
    }

    /**
     * Prepares snapshots for every EXTERNAL_DATA puzzle in a mission version.
     *
     * This method can also be called directly to retry preparation.
     */
    public void prepareSnapshots(UUID missionVersionId) {

        if (missionVersionId == null) {
            throw new IllegalArgumentException(
                    "Mission version ID is required."
            );
        }

        List<MissionNode> nodes =
                nodeRepository.findByMissionVersionId(missionVersionId);

        if (nodes.isEmpty()) {
            return;
        }

        List<UUID> nodeIds = nodes.stream()
                .map(MissionNode::getId)
                .toList();

        List<Puzzle> puzzles =
                puzzleRepository.findByNodeIdIn(nodeIds);

        for (Puzzle puzzle : puzzles) {

            if (puzzle.getType() != PuzzleType.EXTERNAL_DATA) {
                continue;
            }

            try {
                preparePuzzleSnapshot(missionVersionId, puzzle);

                log.info(
                        "External snapshot is available for puzzle '{}'.",
                        puzzle.getPuzzleKey()
                );

            } catch (RuntimeException exception) {
                log.warn(
                        "Could not prepare external snapshot for puzzle '{}'. "
                                + "It can be retried by importing the same mission version again.",
                        puzzle.getPuzzleKey(),
                        exception
                );
            }
        }
    }

    private void preparePuzzleSnapshot(
            UUID missionVersionId,
            Puzzle puzzle
    ) {
        String source = puzzle.getExternalSource();

        if (source == null || source.isBlank()) {
            throw new IllegalStateException(
                    "External source is missing for puzzle: "
                            + puzzle.getPuzzleKey()
            );
        }

        String query = puzzle.getExternalQuery();

        if (query == null || query.isBlank()) {
            throw new IllegalStateException(
                    "External query is missing for puzzle: "
                            + puzzle.getPuzzleKey()
            );
        }

        switch (source.trim().toUpperCase(Locale.ROOT)) {

            case "WIKIDATA" -> snapshotService.getWikidataSearchSnapshot(
                    missionVersionId,
                    puzzle.getId(),
                    () -> requireResults(
                            wikidataService.searchEntities(query),
                            "Wikidata",
                            puzzle
                    )
            );

            case "OPEN_LIBRARY" -> snapshotService.getOpenLibrarySearchSnapshot(
                    missionVersionId,
                    puzzle.getId(),
                    () -> requireResults(
                            openLibraryService.searchBooks(query),
                            "Open Library",
                            puzzle
                    )
            );

            default -> throw new IllegalStateException(
                    "Unsupported external source '"
                            + source
                            + "' for puzzle: "
                            + puzzle.getPuzzleKey()
            );
        }
    }

    private <T> List<T> requireResults(
            List<T> results,
            String source,
            Puzzle puzzle
    ) {
        if (results == null || results.isEmpty()) {
            throw new IllegalStateException(
                    source
                            + " returned no results for puzzle: "
                            + puzzle.getPuzzleKey()
            );
        }

        return results;
    }
}