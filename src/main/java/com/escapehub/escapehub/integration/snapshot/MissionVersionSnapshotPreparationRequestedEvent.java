package com.escapehub.escapehub.integration.snapshot;

import java.util.UUID;

public record MissionVersionSnapshotPreparationRequestedEvent(
        UUID missionVersionId
) {
}