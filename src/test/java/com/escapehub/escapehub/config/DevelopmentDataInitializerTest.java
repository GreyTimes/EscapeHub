
package com.escapehub.escapehub.config;

import com.escapehub.escapehub.mission.definition.importer.MissionDefinitionDocument;
import com.escapehub.escapehub.mission.definition.importer.MissionImportService;
import com.escapehub.escapehub.mission.definition.entity.MissionVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.core.io.DefaultResourceLoader;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DevelopmentDataInitializerTest {

    @TempDir
    private Path tempDir;

    @Mock
    private MissionImportService missionImportService;

    @Test
    void importsAllMissionFilesIncludingNestedDirectories() throws Exception {
        Path missionsDirectory = tempDir.resolve("missions");

        writeMission(
                missionsDirectory.resolve("alpha.json"),
                "alpha",
                1
        );

        writeMission(
                missionsDirectory.resolve("haunted-hotel/mission.json"),
                "haunted-hotel",
                1
        );

        when(missionImportService.importMission(any(), anyString()))
                .thenReturn(new MissionVersion());

        DevelopmentDataInitializer initializer =
                createInitializer(missionsDirectory);

        initializer.run(new DefaultApplicationArguments(new String[0]));

        ArgumentCaptor<MissionDefinitionDocument> captor =
                ArgumentCaptor.forClass(MissionDefinitionDocument.class);

        verify(missionImportService, times(2))
                .importMission(captor.capture(), anyString());

        Set<String> importedMissionKeys = captor.getAllValues()
                .stream()
                .map(definition -> definition.mission().key())
                .collect(Collectors.toSet());

        assertEquals(
                Set.of("alpha", "haunted-hotel"),
                importedMissionKeys
        );
    }

    @Test
    void importsMultipleVersionsOfTheSameMission() throws Exception {
        Path missionsDirectory = tempDir.resolve("missions");

        writeMission(
                missionsDirectory.resolve("blackwood/v1.json"),
                "blackwood",
                1
        );

        writeMission(
                missionsDirectory.resolve("blackwood/v2.json"),
                "blackwood",
                2
        );

        when(missionImportService.importMission(any(), anyString()))
                .thenReturn(new MissionVersion());

        DevelopmentDataInitializer initializer =
                createInitializer(missionsDirectory);

        initializer.run(new DefaultApplicationArguments(new String[0]));

        ArgumentCaptor<MissionDefinitionDocument> captor =
                ArgumentCaptor.forClass(MissionDefinitionDocument.class);

        verify(missionImportService, times(2))
                .importMission(captor.capture(), anyString());

        assertEquals(
                Set.of(1, 2),
                captor.getAllValues()
                        .stream()
                        .map(definition -> definition.mission().versionNumber())
                        .collect(Collectors.toSet())
        );

        assertTrue(
                captor.getAllValues()
                        .stream()
                        .allMatch(definition ->
                                definition.mission().key().equals("blackwood"))
        );
    }

    @Test
    void repeatedInitializationProcessesResourcesAgain() throws Exception {
        Path missionsDirectory = tempDir.resolve("missions");

        writeMission(
                missionsDirectory.resolve("sample.json"),
                "sample",
                1
        );

        when(missionImportService.importMission(any(), anyString()))
                .thenReturn(new MissionVersion());

        DevelopmentDataInitializer initializer =
                createInitializer(missionsDirectory);

        DefaultApplicationArguments arguments =
                new DefaultApplicationArguments(new String[0]);

        initializer.run(arguments);
        initializer.run(arguments);

        verify(missionImportService, times(2))
                .importMission(any(), anyString());
    }

    @Test
    void failsWhenNoMissionResourcesAreFound() throws Exception {
        Path missionsDirectory = tempDir.resolve("missions");
        Files.createDirectories(missionsDirectory);

        DevelopmentDataInitializer initializer =
                createInitializer(missionsDirectory);

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> initializer.run(
                        new DefaultApplicationArguments(new String[0])
                )
        );

        assertTrue(exception.getMessage().contains("No mission JSON resources"));

        verifyNoInteractions(missionImportService);
    }

    private DevelopmentDataInitializer createInitializer(
            Path missionsDirectory
    ) {
        String resourcePattern =
                missionsDirectory.toUri().toString() + "**/*.json";

        return new DevelopmentDataInitializer(
                JsonMapper.builder().build(),
                missionImportService,
                new DefaultResourceLoader(),
                resourcePattern
        );
    }

    private void writeMission(
            Path file,
            String missionKey,
            int version
    ) throws IOException {

        Files.createDirectories(file.getParent());

        String json = """
                {
                  "schemaVersion": 1,
                  "mission": {
                    "key": "%s",
                    "title": "Test Mission",
                    "description": "Development test mission",
                    "versionNumber": %d
                  },
                  "nodes": [],
                  "connections": [],
                  "puzzles": [],
                  "evidence": [],
                  "inventoryItems": [],
                  "unlockRules": [],
                  "alternativePuzzles": []
                }
                """.formatted(missionKey, version);

        Files.writeString(file, json);
    }
}
