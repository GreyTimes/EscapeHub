
package com.escapehub.escapehub.mission.definition.environment;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static com.escapehub.escapehub.mission.definition.environment.RoomEnvironmentId.*;

/**
 * Central immutable catalog of room environments and interaction anchors.
 *
 * These definitions are owned by the Game Engine.
 * Mission JSON cannot add, remove, or reposition environment objects.
 *
 * IMPORTANT:
 * Environment IDs, anchor IDs, and coordinates must match
 * the Frontend roomEnvironmentCatalog.js.
 */
public final class RoomEnvironmentCatalog {

    public static final int VIEWBOX_WIDTH = 1280;
    public static final int VIEWBOX_HEIGHT = 760;

    private static final List<RoomEnvironmentDefinition> ENVIRONMENTS =
            List.of(

                    // -------------------------------------------------
                    // ARCHIVE
                    // -------------------------------------------------

                    new RoomEnvironmentDefinition(
                            ARCHIVE,
                            List.of(
                                    new InteractionAnchorDefinition(
                                            "archive.accession-plaque",
                                            620,
                                            112
                                    ),
                                    new InteractionAnchorDefinition(
                                            "archive.left-cabinet",
                                            370,
                                            405
                                    ),
                                    new InteractionAnchorDefinition(
                                            "archive.right-shelving",
                                            895,
                                            405
                                    ),
                                    new InteractionAnchorDefinition(
                                            "archive.central-counter",
                                            620,
                                            495
                                    )
                            )
                    ),

                    // -------------------------------------------------
                    // LIBRARY
                    // -------------------------------------------------

                    new RoomEnvironmentDefinition(
                            LIBRARY,
                            List.of(
                                    new InteractionAnchorDefinition(
                                            "library.arch-window",
                                            620,
                                            190
                                    ),
                                    new InteractionAnchorDefinition(
                                            "library.left-bookshelf",
                                            385,
                                            340
                                    ),
                                    new InteractionAnchorDefinition(
                                            "library.right-bookshelf",
                                            875,
                                            340
                                    ),
                                    new InteractionAnchorDefinition(
                                            "library.reading-table",
                                            620,
                                            505
                                    ),
                                    new InteractionAnchorDefinition(
                                            "library.table-lamp",
                                            665,
                                            420
                                    )
                            )
                    ),

                    // -------------------------------------------------
                    // OFFICE
                    // -------------------------------------------------

                    new RoomEnvironmentDefinition(
                            OFFICE,
                            List.of(
                                    new InteractionAnchorDefinition(
                                            "office.wall-painting",
                                            625,
                                            175
                                    ),
                                    new InteractionAnchorDefinition(
                                            "office.left-chair",
                                            365,
                                            425
                                    ),
                                    new InteractionAnchorDefinition(
                                            "office.right-cabinet",
                                            890,
                                            395
                                    ),
                                    new InteractionAnchorDefinition(
                                            "office.central-desk",
                                            600,
                                            490
                                    ),
                                    new InteractionAnchorDefinition(
                                            "office.desk-document",
                                            560,
                                            411
                                    ),
                                    new InteractionAnchorDefinition(
                                            "office.desk-lamp",
                                            710,
                                            385
                                    )
                            )
                    ),

                    // -------------------------------------------------
                    // VAULT
                    // -------------------------------------------------

                    new RoomEnvironmentDefinition(
                            VAULT,
                            List.of(
                                    new InteractionAnchorDefinition(
                                            "vault.door-wheel",
                                            620,
                                            320
                                    ),
                                    new InteractionAnchorDefinition(
                                            "vault.security-panel",
                                            905,
                                            295
                                    )
                            )
                    ),

                    // -------------------------------------------------
                    // NEUTRAL
                    // -------------------------------------------------

                    new RoomEnvironmentDefinition(
                            NEUTRAL,
                            List.of(
                                    new InteractionAnchorDefinition(
                                            "neutral.wall-frame",
                                            640,
                                            190
                                    ),
                                    new InteractionAnchorDefinition(
                                            "neutral.side-table",
                                            640,
                                            500
                                    )
                            )
                    )
            );

    private static final Map<String, RoomEnvironmentDefinition>
            ENVIRONMENTS_BY_ID = createEnvironmentIndex();

    private RoomEnvironmentCatalog() {
    }

    /**
     * Returns every supported environment.
     */
    public static List<RoomEnvironmentDefinition> all() {
        return ENVIRONMENTS;
    }

    /**
     * Returns all supported environment IDs.
     */
    public static Set<String> environmentIds() {
        return Set.copyOf(ENVIRONMENTS_BY_ID.keySet());
    }

    /**
     * Finds an environment by its stable ID.
     */
    public static Optional<RoomEnvironmentDefinition> findEnvironment(
            String environmentId
    ) {
        return Optional.ofNullable(
                ENVIRONMENTS_BY_ID.get(environmentId)
        );
    }

    /**
     * Finds an anchor only if it belongs to the requested environment.
     *
     * An anchor belonging to another environment is not considered valid.
     */
    public static Optional<InteractionAnchorDefinition> findAnchor(
            String environmentId,
            String anchorId
    ) {
        if (anchorId == null) {
            return Optional.empty();
        }

        return findEnvironment(environmentId)
                .flatMap(environment ->
                        environment.anchors()
                                .stream()
                                .filter(anchor -> anchor.id().equals(anchorId))
                                .findFirst()
                );
    }

    /**
     * Checks whether an environment ID is supported.
     */
    public static boolean isSupportedEnvironment(String environmentId) {
        return ENVIRONMENTS_BY_ID.containsKey(environmentId);
    }

    /**
     * Checks whether an anchor belongs to the specified environment.
     */
    public static boolean isValidInteractionAnchor(
            String environmentId,
            String anchorId
    ) {
        return findAnchor(environmentId, anchorId).isPresent();
    }

    /**
     * Builds and validates the catalog index.
     *
     * Invalid definitions cause initialization to fail instead of
     * silently creating an inconsistent environment catalog.
     */
    private static Map<String, RoomEnvironmentDefinition>
    createEnvironmentIndex() {

        Map<String, RoomEnvironmentDefinition> environments =
                new LinkedHashMap<>();

        Set<String> anchorIds = new HashSet<>();

        for (RoomEnvironmentDefinition environment : ENVIRONMENTS) {

            String environmentId = environment.id().value();

            if (environments.putIfAbsent(
                    environmentId,
                    environment
            ) != null) {
                throw new IllegalStateException(
                        "Duplicate environment ID: " + environmentId
                );
            }

            if (environment.anchors().isEmpty()) {
                throw new IllegalStateException(
                        "Environment has no interaction anchors: "
                                + environmentId
                );
            }

            for (InteractionAnchorDefinition anchor :
                    environment.anchors()) {

                // Anchor IDs must be globally unique.
                if (!anchorIds.add(anchor.id())) {
                    throw new IllegalStateException(
                            "Duplicate interaction anchor ID: "
                                    + anchor.id()
                    );
                }

                // Anchor IDs must identify their owning environment.
                if (!anchor.id().startsWith(environmentId + ".")) {
                    throw new IllegalStateException(
                            "Anchor ID does not belong to environment "
                                    + environmentId + ": " + anchor.id()
                    );
                }

                // Positions must remain inside the SVG viewBox.
                if (anchor.x() < 0
                        || anchor.x() > VIEWBOX_WIDTH
                        || anchor.y() < 0
                        || anchor.y() > VIEWBOX_HEIGHT) {

                    throw new IllegalStateException(
                            "Anchor position is outside the SVG viewBox: "
                                    + anchor.id()
                    );
                }
            }
        }

        return Collections.unmodifiableMap(environments);
    }
}
