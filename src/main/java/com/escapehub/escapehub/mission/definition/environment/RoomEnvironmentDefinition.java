
package com.escapehub.escapehub.mission.definition.environment;

import java.util.List;
import java.util.Objects;

/**
 * Immutable definition of a supported room environment.
 */
public record RoomEnvironmentDefinition(
        RoomEnvironmentId id,
        List<InteractionAnchorDefinition> anchors
) {

    public RoomEnvironmentDefinition {
        Objects.requireNonNull(id, "Environment ID must not be null.");
        anchors = List.copyOf(
                Objects.requireNonNull(anchors, "Anchors must not be null.")
        );
    }
}
