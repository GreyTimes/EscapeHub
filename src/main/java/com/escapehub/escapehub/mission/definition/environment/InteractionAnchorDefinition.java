
package com.escapehub.escapehub.mission.definition.environment;

/**
 * A fixed interaction position belonging to a room environment.
 *
 * Coordinates use the RoomBackdrop SVG viewBox:
 * 1280 x 760, including the artwork's horizontal offset.
 */
public record InteractionAnchorDefinition(
        String id,
        int x,
        int y
) {

    public InteractionAnchorDefinition {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException(
                    "Interaction anchor ID must not be blank."
            );
        }
    }
}
