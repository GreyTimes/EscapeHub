
package com.escapehub.escapehub.integration.snapshot;

import com.escapehub.escapehub.integration.openlibrary.dto.OpenLibraryBookResult;
import com.escapehub.escapehub.integration.wikidata.dto.WikidataSearchResult;
import com.escapehub.escapehub.mission.definition.entity.MissionVersion;
import com.escapehub.escapehub.mission.definition.repository.MissionVersionRepository;
import com.escapehub.escapehub.puzzle.entity.Puzzle;
import com.escapehub.escapehub.puzzle.repository.PuzzleRepository;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

@Service
public class ExternalDataSnapshotService {

    private final ExternalDataSnapshotRepository snapshotRepository;
    private final ObjectMapper objectMapper;
    private final MissionVersionRepository missionVersionRepository;
    private final PuzzleRepository puzzleRepository;

    public ExternalDataSnapshotService(
            ExternalDataSnapshotRepository snapshotRepository,
            MissionVersionRepository missionVersionRepository,
            PuzzleRepository puzzleRepository,
            ObjectMapper objectMapper
    ) {
        this.snapshotRepository = snapshotRepository;
        this.missionVersionRepository = missionVersionRepository;
        this.puzzleRepository = puzzleRepository;
        this.objectMapper = objectMapper;
    }

    /**
     * Retrieves an existing snapshot without making external API requests
     * or creating a new snapshot.
     */
    @Transactional(readOnly = true)
    public Optional<ExternalDataSnapshot> findExistingSnapshot(
            UUID missionVersionId,
            UUID puzzleId,
            String source
    ) {
        return snapshotRepository.findByMissionVersion_IdAndPuzzle_IdAndSource(
                missionVersionId,
                puzzleId,
                source
        );
    }

    /**
     * Retrieves an existing snapshot or creates one using the supplied
     * external data fetcher when no usable snapshot exists.
     *
     * Each snapshot is handled in its own transaction so that a failure
     * for one external source does not affect other snapshots.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public <T> T getOrCreateSnapshot(
            UUID missionVersionId,
            UUID puzzleId,
            String source,
            Supplier<T> dataFetcher,
            TypeReference<T> dataType
    ) {

        ExternalDataSnapshot unusableSnapshot = null;

        var existingSnapshot =
                snapshotRepository.findByMissionVersion_IdAndPuzzle_IdAndSource(
                        missionVersionId,
                        puzzleId,
                        source
                );

        if (existingSnapshot.isPresent()) {

            ExternalDataSnapshot existing = existingSnapshot.get();

            try {
                T existingData = objectMapper.readValue(
                        existing.getNormalizedData(),
                        dataType
                );

                if (hasUsableData(existingData)) {
                    return existingData;
                }

                unusableSnapshot = existing;

            } catch (JacksonException exception) {
                // A corrupted snapshot can be replaced after a successful fetch.
                unusableSnapshot = existing;
            }
        }

        // Fetch new data only when no usable snapshot exists.
        T data = dataFetcher.get();

        if (!hasUsableData(data)) {
            throw new IllegalStateException(
                    "External API returned no usable data for source: " + source
            );
        }

        String normalizedData;

        try {
            normalizedData = objectMapper.writeValueAsString(data);
        } catch (JacksonException exception) {
            throw new IllegalStateException(
                    "Failed to serialize external data",
                    exception
            );
        }

        MissionVersion missionVersion = missionVersionRepository
                .findById(missionVersionId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Mission Version not found: " + missionVersionId
                ));

        Puzzle puzzle = puzzleRepository
                .findById(puzzleId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Puzzle not found: " + puzzleId
                ));

        // Replace an unusable snapshot only after the new data is available.
        if (unusableSnapshot != null) {
            snapshotRepository.delete(unusableSnapshot);
            snapshotRepository.flush();
        }

        ExternalDataSnapshot snapshot = new ExternalDataSnapshot(
                missionVersion,
                puzzle,
                source,
                normalizedData
        );

        snapshotRepository.save(snapshot);

        return data;
    }

    /**
     * Checks whether a snapshot contains usable data.
     */
    private boolean hasUsableData(Object data) {

        if (data == null) {
            return false;
        }

        return !(data instanceof Collection<?> collection
                && collection.isEmpty());
    }

    /**
     * Retrieves or creates a Wikidata search snapshot.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public List<WikidataSearchResult> getWikidataSearchSnapshot(
            UUID missionVersionId,
            UUID puzzleId,
            Supplier<List<WikidataSearchResult>> dataFetcher
    ) {
        return getOrCreateSnapshot(
                missionVersionId,
                puzzleId,
                "WIKIDATA_SEARCH",
                dataFetcher,
                new TypeReference<List<WikidataSearchResult>>() {}
        );
    }

    /**
     * Retrieves or creates an Open Library search snapshot.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public List<OpenLibraryBookResult> getOpenLibrarySearchSnapshot(
            UUID missionVersionId,
            UUID puzzleId,
            Supplier<List<OpenLibraryBookResult>> dataFetcher
    ) {
        return getOrCreateSnapshot(
                missionVersionId,
                puzzleId,
                "OPEN_LIBRARY_SEARCH",
                dataFetcher,
                new TypeReference<List<OpenLibraryBookResult>>() {}
        );
    }
}
