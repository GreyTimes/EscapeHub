
package com.escapehub.escapehub.mission.definition.environment;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class RoomEnvironmentCatalogTest {

    private static final Set<String> EXPECTED_ENVIRONMENT_IDS = Set.of(
            "archive",
            "library",
            "office",
            "vault",
            "neutral"
    );

    @Test
    void exposesAllSupportedEnvironmentIds() {
        assertEquals(
                EXPECTED_ENVIRONMENT_IDS,
                RoomEnvironmentCatalog.environmentIds()
        );
    }

    @Test
    void environmentIdsAreUnique() {
        List<String> environmentIds = RoomEnvironmentCatalog.all()
                .stream()
                .map(environment -> environment.id().value())
                .toList();

        assertEquals(
                environmentIds.size(),
                new HashSet<>(environmentIds).size()
        );
    }

    @Test
    void anchorIdsAreGloballyUnique() {
        List<String> anchorIds = RoomEnvironmentCatalog.all()
                .stream()
                .flatMap(environment -> environment.anchors().stream())
                .map(InteractionAnchorDefinition::id)
                .toList();

        assertEquals(
                anchorIds.size(),
                new HashSet<>(anchorIds).size()
        );
    }

    @Test
    void everyEnvironmentHasAtLeastOneAnchor() {
        for (RoomEnvironmentDefinition environment :
                RoomEnvironmentCatalog.all()) {

            assertFalse(
                    environment.anchors().isEmpty(),
                    "Environment has no anchors: "
                            + environment.id().value()
            );
        }
    }

    @Test
    void anchorsBelongToTheirRegisteredEnvironment() {
        for (RoomEnvironmentDefinition environment :
                RoomEnvironmentCatalog.all()) {

            String expectedPrefix = environment.id().value() + ".";

            for (InteractionAnchorDefinition anchor :
                    environment.anchors()) {

                assertTrue(
                        anchor.id().startsWith(expectedPrefix),
                        "Invalid anchor mapping: " + anchor.id()
                );

                assertTrue(
                        RoomEnvironmentCatalog.isValidInteractionAnchor(
                                environment.id().value(),
                                anchor.id()
                        ),
                        "Anchor is not registered: " + anchor.id()
                );
            }
        }
    }

    @Test
    void allAnchorPositionsAreInsideTheSvgViewBox() {
        for (RoomEnvironmentDefinition environment :
                RoomEnvironmentCatalog.all()) {

            for (InteractionAnchorDefinition anchor :
                    environment.anchors()) {

                assertTrue(anchor.x() >= 0);
                assertTrue(
                        anchor.x() <= RoomEnvironmentCatalog.VIEWBOX_WIDTH
                );

                assertTrue(anchor.y() >= 0);
                assertTrue(
                        anchor.y() <= RoomEnvironmentCatalog.VIEWBOX_HEIGHT
                );
            }
        }
    }

    @Test
    void findsAnchorWithinItsEnvironment() {
        assertTrue(
                RoomEnvironmentCatalog.isValidInteractionAnchor(
                        "archive",
                        "archive.accession-plaque"
                )
        );
    }

    @Test
    void rejectsAnchorRegisteredUnderAnotherEnvironment() {
        assertFalse(
                RoomEnvironmentCatalog.isValidInteractionAnchor(
                        "library",
                        "archive.accession-plaque"
                )
        );
    }

    @Test
    void rejectsUnknownEnvironment() {
        assertFalse(
                RoomEnvironmentCatalog.isSupportedEnvironment("laboratory")
        );

        assertTrue(
                RoomEnvironmentCatalog.findEnvironment("laboratory").isEmpty()
        );
    }

    @Test
    void rejectsUnknownAnchor() {
        assertFalse(
                RoomEnvironmentCatalog.isValidInteractionAnchor(
                        "archive",
                        "archive.unknown-object"
                )
        );
    }
}
