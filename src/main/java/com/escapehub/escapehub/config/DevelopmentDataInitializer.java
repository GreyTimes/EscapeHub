package com.escapehub.escapehub.config;

import com.escapehub.escapehub.mission.definition.importer.MissionDefinitionDocument;
import com.escapehub.escapehub.mission.definition.importer.MissionImportService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Comparator;

@Component
@Profile("dev")
public class DevelopmentDataInitializer implements ApplicationRunner {

    private static final Logger log =
            LoggerFactory.getLogger(DevelopmentDataInitializer.class);

    private final JsonMapper jsonMapper;
    private final MissionImportService missionImportService;
    private final ResourcePatternResolver resourcePatternResolver;
    private final String missionResourcesPattern;

    public DevelopmentDataInitializer(
            JsonMapper jsonMapper,
            MissionImportService missionImportService,
            ResourceLoader resourceLoader,
            @Value("${app.dev.mission-resources}") String missionResourcesPattern
    ) {
        this.jsonMapper = jsonMapper;
        this.missionImportService = missionImportService;
        this.resourcePatternResolver =
                new PathMatchingResourcePatternResolver(resourceLoader);
        this.missionResourcesPattern = missionResourcesPattern;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {

        Resource[] missionResources =
                resourcePatternResolver.getResources(missionResourcesPattern);

        if (missionResources.length == 0) {
            throw new IllegalStateException(
                    "No mission JSON resources found for pattern: "
                            + missionResourcesPattern
            );
        }

        // Ensure resources are processed in a deterministic order.
        Arrays.sort(
                missionResources,
                Comparator.comparing(Resource::getDescription)
        );

        log.info(
                "[dev] Found {} mission JSON resource(s).",
                missionResources.length
        );

        for (Resource missionResource : missionResources) {
            importMission(missionResource);
        }

        log.info(
                "[dev] Successfully processed {} mission JSON resource(s).",
                missionResources.length
        );
    }

    private void importMission(Resource missionResource) throws IOException {

        try (var input = missionResource.getInputStream()) {

            String sourceJson = new String(
                    input.readAllBytes(),
                    StandardCharsets.UTF_8
            );

            MissionDefinitionDocument definition = jsonMapper.readValue(
                    sourceJson,
                    MissionDefinitionDocument.class
            );

            var importedVersion = missionImportService.importMission(
                    definition,
                    sourceJson
            );

            log.info(
                    "[dev] Imported mission '{}' version {} (id {}) from {}",
                    definition.mission().key(),
                    definition.mission().versionNumber(),
                    importedVersion.getId(),
                    missionResource.getDescription()
            );

        } catch (IOException | RuntimeException exception) {
            throw new IllegalStateException(
                    "Failed to import development mission from: "
                            + missionResource.getDescription(),
                    exception
            );
        }
    }
}
