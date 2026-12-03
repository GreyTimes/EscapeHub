package com.escapehub.escapehub.integration.snapshot;

import com.escapehub.escapehub.mission.definition.entity.MissionVersion;
import com.escapehub.escapehub.mission.definition.repository.MissionVersionRepository;
import com.escapehub.escapehub.puzzle.entity.Puzzle;
import com.escapehub.escapehub.puzzle.repository.PuzzleRepository;

import org.junit.jupiter.api.Test;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ExternalDataSnapshotServiceTest {

    @Test
    void shouldSaveSnapshotWhenNoExistingSnapshot() {

        ExternalDataSnapshotRepository snapshotRepository =
                mock(ExternalDataSnapshotRepository.class);

        MissionVersionRepository missionVersionRepository =
                mock(MissionVersionRepository.class);

        PuzzleRepository puzzleRepository =
                mock(PuzzleRepository.class);

        ObjectMapper objectMapper = new ObjectMapper();

        ExternalDataSnapshotService service =
                new ExternalDataSnapshotService(
                        snapshotRepository,
                        missionVersionRepository,
                        puzzleRepository,
                        objectMapper
                );

        UUID missionVersionId = UUID.randomUUID();
        UUID puzzleId = UUID.randomUUID();

        MissionVersion missionVersion = mock(MissionVersion.class);
        Puzzle puzzle = mock(Puzzle.class);

        when(missionVersionRepository.findById(missionVersionId))
                .thenReturn(Optional.of(missionVersion));

        when(puzzleRepository.findById(puzzleId))
                .thenReturn(Optional.of(puzzle));

        when(snapshotRepository
                .findByMissionVersion_IdAndPuzzle_IdAndSource(
                        missionVersionId,
                        puzzleId,
                        "TEST_SOURCE"
                ))
                .thenReturn(Optional.empty());

        List<String> fetchedData = List.of("data1", "data2");

        List<String> result = service.getOrCreateSnapshot(
                missionVersionId,
                puzzleId,
                "TEST_SOURCE",
                () -> fetchedData,
                new TypeReference<List<String>>() {}
        );

        assertEquals(fetchedData, result);

        verify(snapshotRepository).save(any(ExternalDataSnapshot.class));
    }

    @Test
    void shouldReturnExistingSnapshotWithoutFetchingNewData() {

        ExternalDataSnapshotRepository snapshotRepository =
                mock(ExternalDataSnapshotRepository.class);

        MissionVersionRepository missionVersionRepository =
                mock(MissionVersionRepository.class);

        PuzzleRepository puzzleRepository =
                mock(PuzzleRepository.class);

        ObjectMapper objectMapper = new ObjectMapper();

        ExternalDataSnapshotService service =
                new ExternalDataSnapshotService(
                        snapshotRepository,
                        missionVersionRepository,
                        puzzleRepository,
                        objectMapper
                );

        UUID missionVersionId = UUID.randomUUID();
        UUID puzzleId = UUID.randomUUID();

        List<String> oldData = List.of("oldData1", "oldData2");
        List<String> newData = List.of("newData1", "newData2");

        MissionVersion missionVersion = mock(MissionVersion.class);
        Puzzle puzzle = mock(Puzzle.class);

        ExternalDataSnapshot existingSnapshot = new ExternalDataSnapshot(
                missionVersion,
                puzzle,
                "TEST_SOURCE",
                "[\"oldData1\",\"oldData2\"]"
        );

        when(snapshotRepository
                .findByMissionVersion_IdAndPuzzle_IdAndSource(
                        missionVersionId,
                        puzzleId,
                        "TEST_SOURCE"
                ))
                .thenReturn(Optional.of(existingSnapshot));

        List<String> result = service.getOrCreateSnapshot(
                missionVersionId,
                puzzleId,
                "TEST_SOURCE",
                () -> newData,
                new TypeReference<List<String>>() {}
        );

        assertEquals(oldData, result);

        verify(snapshotRepository, never()).save(any());
    }

    @Test
    void shouldCreateSeparateSnapshotsForDifferentMissionVersions() {

        ExternalDataSnapshotRepository snapshotRepository =
                mock(ExternalDataSnapshotRepository.class);

        MissionVersionRepository missionVersionRepository =
                mock(MissionVersionRepository.class);

        PuzzleRepository puzzleRepository =
                mock(PuzzleRepository.class);

        ObjectMapper objectMapper = new ObjectMapper();

        ExternalDataSnapshotService service =
                new ExternalDataSnapshotService(
                        snapshotRepository,
                        missionVersionRepository,
                        puzzleRepository,
                        objectMapper
                );

        UUID missionVersionId1 = UUID.randomUUID();
        UUID missionVersionId2 = UUID.randomUUID();
        UUID puzzleId = UUID.randomUUID();

        MissionVersion missionVersion1 = mock(MissionVersion.class);
        MissionVersion missionVersion2 = mock(MissionVersion.class);
        Puzzle puzzle = mock(Puzzle.class);

        when(snapshotRepository
                .findByMissionVersion_IdAndPuzzle_IdAndSource(
                        missionVersionId1,
                        puzzleId,
                        "TEST_SOURCE"
                ))
                .thenReturn(Optional.empty());

        when(snapshotRepository
                .findByMissionVersion_IdAndPuzzle_IdAndSource(
                        missionVersionId2,
                        puzzleId,
                        "TEST_SOURCE"
                ))
                .thenReturn(Optional.empty());

        when(missionVersionRepository.findById(missionVersionId1))
                .thenReturn(Optional.of(missionVersion1));

        when(missionVersionRepository.findById(missionVersionId2))
                .thenReturn(Optional.of(missionVersion2));

        when(puzzleRepository.findById(puzzleId))
                .thenReturn(Optional.of(puzzle));

        List<String> version1Data = List.of("data from version 1");
        List<String> version2Data = List.of("data from version 2");

        List<String> result1 = service.getOrCreateSnapshot(
                missionVersionId1,
                puzzleId,
                "TEST_SOURCE",
                () -> version1Data,
                new TypeReference<List<String>>() {}
        );

        List<String> result2 = service.getOrCreateSnapshot(
                missionVersionId2,
                puzzleId,
                "TEST_SOURCE",
                () -> version2Data,
                new TypeReference<List<String>>() {}
        );

        assertEquals(version1Data, result1);
        assertEquals(version2Data, result2);

        verify(snapshotRepository, times(2))
                .save(any(ExternalDataSnapshot.class));
    }

    @Test
    void shouldNotSaveSnapshotWhenDataFetchFails() {

        ExternalDataSnapshotRepository snapshotRepository =
                mock(ExternalDataSnapshotRepository.class);

        MissionVersionRepository missionVersionRepository =
                mock(MissionVersionRepository.class);

        PuzzleRepository puzzleRepository =
                mock(PuzzleRepository.class);

        ObjectMapper objectMapper = new ObjectMapper();

        ExternalDataSnapshotService service =
                new ExternalDataSnapshotService(
                        snapshotRepository,
                        missionVersionRepository,
                        puzzleRepository,
                        objectMapper
                );

        UUID missionVersionId = UUID.randomUUID();
        UUID puzzleId = UUID.randomUUID();

        when(snapshotRepository
                .findByMissionVersion_IdAndPuzzle_IdAndSource(
                        missionVersionId,
                        puzzleId,
                        "TEST_SOURCE"
                ))
                .thenReturn(Optional.empty());

        assertThrows(
                RuntimeException.class,
                () -> service.getOrCreateSnapshot(
                        missionVersionId,
                        puzzleId,
                        "TEST_SOURCE",
                        () -> {
                            throw new RuntimeException("API request failed");
                        },
                        new TypeReference<List<String>>() {}
                )
        );

        verify(snapshotRepository, never()).save(any());

        verify(missionVersionRepository, never()).findById(any());
        verify(puzzleRepository, never()).findById(any());
    }

    @Test
    void shouldNotCreateDuplicateSnapshotsForSamePuzzleAndMissionVersion() {

        ExternalDataSnapshotRepository snapshotRepository =
                mock(ExternalDataSnapshotRepository.class);

        MissionVersionRepository missionVersionRepository =
                mock(MissionVersionRepository.class);

        PuzzleRepository puzzleRepository =
                mock(PuzzleRepository.class);

        ObjectMapper objectMapper = new ObjectMapper();

        ExternalDataSnapshotService service =
                new ExternalDataSnapshotService(
                        snapshotRepository,
                        missionVersionRepository,
                        puzzleRepository,
                        objectMapper
                );

        UUID missionVersionId = UUID.randomUUID();
        UUID puzzleId = UUID.randomUUID();

        MissionVersion missionVersion = mock(MissionVersion.class);
        Puzzle puzzle = mock(Puzzle.class);

        List<String> data = List.of("snapshot data");

        ExternalDataSnapshot existingSnapshot = new ExternalDataSnapshot(
                missionVersion,
                puzzle,
                "TEST_SOURCE",
                "[\"snapshot data\"]"
        );

        when(snapshotRepository
                .findByMissionVersion_IdAndPuzzle_IdAndSource(
                        missionVersionId,
                        puzzleId,
                        "TEST_SOURCE"
                ))
                .thenReturn(
                        Optional.empty(),
                        Optional.of(existingSnapshot)
                );

        when(missionVersionRepository.findById(missionVersionId))
                .thenReturn(Optional.of(missionVersion));

        when(puzzleRepository.findById(puzzleId))
                .thenReturn(Optional.of(puzzle));

        java.util.concurrent.atomic.AtomicInteger fetchCounter =
                new java.util.concurrent.atomic.AtomicInteger();

        List<String> firstResult = service.getOrCreateSnapshot(
                missionVersionId,
                puzzleId,
                "TEST_SOURCE",
                () -> {
                    fetchCounter.incrementAndGet();
                    return data;
                },
                new TypeReference<List<String>>() {}
        );

        List<String> secondResult = service.getOrCreateSnapshot(
                missionVersionId,
                puzzleId,
                "TEST_SOURCE",
                () -> {
                    fetchCounter.incrementAndGet();
                    return List.of("different data");
                },
                new TypeReference<List<String>>() {}
        );

        assertEquals(data, firstResult);
        assertEquals(data, secondResult);

        assertEquals(1, fetchCounter.get());

        verify(snapshotRepository, times(1))
                .save(any(ExternalDataSnapshot.class));
    }

    @Test
    void shouldFindExistingSnapshotWithoutCreatingOrFetchingData() {

        ExternalDataSnapshotRepository snapshotRepository =
                mock(ExternalDataSnapshotRepository.class);

        MissionVersionRepository missionVersionRepository =
                mock(MissionVersionRepository.class);

        PuzzleRepository puzzleRepository =
                mock(PuzzleRepository.class);

        ExternalDataSnapshotService service =
                new ExternalDataSnapshotService(
                        snapshotRepository,
                        missionVersionRepository,
                        puzzleRepository,
                        new ObjectMapper()
                );

        UUID missionVersionId = UUID.randomUUID();
        UUID puzzleId = UUID.randomUUID();

        ExternalDataSnapshot existingSnapshot = new ExternalDataSnapshot(
                mock(MissionVersion.class),
                mock(Puzzle.class),
                "WIKIDATA_SEARCH",
                "[{\"id\":\"Q517\",\"label\":\"Napoleon Bonaparte\"}]"
        );

        when(snapshotRepository.findByMissionVersion_IdAndPuzzle_IdAndSource(
                missionVersionId,
                puzzleId,
                "WIKIDATA_SEARCH"
        )).thenReturn(Optional.of(existingSnapshot));

        Optional<ExternalDataSnapshot> result = service.findExistingSnapshot(
                missionVersionId,
                puzzleId,
                "WIKIDATA_SEARCH"
        );

        assertTrue(result.isPresent());
        assertSame(existingSnapshot, result.get());

        verify(snapshotRepository).findByMissionVersion_IdAndPuzzle_IdAndSource(
                missionVersionId,
                puzzleId,
                "WIKIDATA_SEARCH"
        );

        verifyNoMoreInteractions(snapshotRepository);
        verifyNoInteractions(missionVersionRepository, puzzleRepository);
    }

    @Test
    void shouldReturnEmptyWhenSnapshotDoesNotExist() {

        ExternalDataSnapshotRepository snapshotRepository =
                mock(ExternalDataSnapshotRepository.class);

        MissionVersionRepository missionVersionRepository =
                mock(MissionVersionRepository.class);

        PuzzleRepository puzzleRepository =
                mock(PuzzleRepository.class);

        ExternalDataSnapshotService service =
                new ExternalDataSnapshotService(
                        snapshotRepository,
                        missionVersionRepository,
                        puzzleRepository,
                        new ObjectMapper()
                );

        UUID missionVersionId = UUID.randomUUID();
        UUID puzzleId = UUID.randomUUID();

        when(snapshotRepository.findByMissionVersion_IdAndPuzzle_IdAndSource(
                missionVersionId,
                puzzleId,
                "OPEN_LIBRARY_SEARCH"
        )).thenReturn(Optional.empty());

        Optional<ExternalDataSnapshot> result = service.findExistingSnapshot(
                missionVersionId,
                puzzleId,
                "OPEN_LIBRARY_SEARCH"
        );

        assertTrue(result.isEmpty());

        verify(snapshotRepository).findByMissionVersion_IdAndPuzzle_IdAndSource(
                missionVersionId,
                puzzleId,
                "OPEN_LIBRARY_SEARCH"
        );

        verifyNoInteractions(missionVersionRepository, puzzleRepository);
    }
}
