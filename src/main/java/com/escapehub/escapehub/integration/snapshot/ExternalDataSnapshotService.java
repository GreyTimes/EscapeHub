package com.escapehub.escapehub.integration.snapshot;

import com.escapehub.escapehub.integration.openlibrary.dto.OpenLibraryBookResult;
import com.escapehub.escapehub.integration.wikidata.dto.WikidataSearchResult;
import com.escapehub.escapehub.mission.definition.entity.MissionVersion;
import com.escapehub.escapehub.mission.definition.repository.MissionVersionRepository;
import com.escapehub.escapehub.puzzle.entity.Puzzle;
import com.escapehub.escapehub.puzzle.repository.PuzzleRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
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

    @Transactional
    public <T> T getOrCreateSnapshot(
            UUID missionVersionId,
            UUID puzzleId,
            String source,
            Supplier<T> dataFetcher,
            TypeReference<T> dataType
    )
    {


        // 1. Check for an existing snapshot
        var existingSnapshot = snapshotRepository
                .findByMissionVersion_IdAndPuzzle_IdAndSource(
                        missionVersionId,
                        puzzleId,
                        source
                );

        if (existingSnapshot.isPresent()) {
            // 2. Return the stored data without calling the API
            try {
                return objectMapper.readValue(
                        existingSnapshot.get().getNormalizedData(),
                        dataType
                );
            } catch (JsonProcessingException e) {
                throw new IllegalStateException(
                        "Failed to deserialize stored external data snapshot",
                        e
                );
            }
        }

        // 3. Fetch data if no snapshot exists
        T data = dataFetcher.get();

        if (data == null) {
            throw new IllegalStateException(
                    "External API returned null data"
            );
        }

        // 4. Convert the normalized data to JSON
        String normalizedData;

        try {
            normalizedData = objectMapper.writeValueAsString(data);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(
                    "Failed to serialize external data",
                    e
            );
        }

        // 5. Save the snapshot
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

        ExternalDataSnapshot snapshot = new ExternalDataSnapshot(
                missionVersion,
                puzzle,
                source,
                normalizedData
        );

        snapshotRepository.save(snapshot);

        // 6. Return the freshly fetched data
        return data;


    }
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