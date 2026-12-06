package com.escapehub.escapehub.config;

import com.escapehub.escapehub.mission.definition.importer.MissionDefinitionDocument;
import com.escapehub.escapehub.mission.definition.importer.MissionImportService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
@Profile("dev")
public class DevelopmentDataInitializer implements ApplicationRunner {

    private final JsonMapper jsonMapper;
    private final MissionImportService missionImportService;
    private final Resource missionResource;

    public DevelopmentDataInitializer(
            JsonMapper jsonMapper,
            MissionImportService missionImportService,
            @Value("${app.dev.mission-resource}") Resource missionResource
    ) {
        this.jsonMapper = jsonMapper;
        this.missionImportService = missionImportService;
        this.missionResource = missionResource;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        String sourceJson;

        try (var input = missionResource.getInputStream()) {
            sourceJson = new String(
                    input.readAllBytes(),
                    StandardCharsets.UTF_8
            );
        }

        MissionDefinitionDocument definition = jsonMapper.readValue(
                sourceJson,
                MissionDefinitionDocument.class
        );

        var importedVersion = missionImportService.importMission(
                definition,
                sourceJson
        );

        System.out.println(
                "[dev] Sample mission loaded: "
                        + definition.mission().key()
                        + " (version "
                        + definition.mission().versionNumber()
                        + ", id "
                        + importedVersion.getId()
                        + ")"
        );
    }
}