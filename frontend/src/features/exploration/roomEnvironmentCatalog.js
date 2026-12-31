
export const ROOM_ENVIRONMENT_IDS = Object.freeze({
    ARCHIVE: 'archive',
    LIBRARY: 'library',
    OFFICE: 'office',
    VAULT: 'vault',
    NEUTRAL: 'neutral'
});

export const ROOM_ENVIRONMENT_VIEWBOX = Object.freeze({
    width: 1280,
    height: 760
});

function anchor(id, x, y) {
    return Object.freeze({ id, x, y });
}

function environment(id, anchors) {
    return Object.freeze({
        id,
        anchors: Object.freeze(anchors)
    });
}

/**
 * Central immutable catalog of room environments and their interaction
 * positions.
 *
 * These IDs and coordinates must match the Backend
 * RoomEnvironmentCatalog.java.
 *
 * Mission definitions cannot add, remove, or reposition these anchors.
 */
export const ROOM_ENVIRONMENT_CATALOG = Object.freeze({

    // -------------------------------------------------------------
    // ARCHIVE
    // -------------------------------------------------------------

    [ROOM_ENVIRONMENT_IDS.ARCHIVE]: environment(
        ROOM_ENVIRONMENT_IDS.ARCHIVE,
        [
            anchor('archive.accession-plaque', 620, 112),
            anchor('archive.left-cabinet', 370, 405),
            anchor('archive.right-shelving', 895, 405),
            anchor('archive.central-counter', 620, 495)
        ]
    ),

    // -------------------------------------------------------------
    // LIBRARY
    // -------------------------------------------------------------

    [ROOM_ENVIRONMENT_IDS.LIBRARY]: environment(
        ROOM_ENVIRONMENT_IDS.LIBRARY,
        [
            anchor('library.arch-window', 620, 190),
            anchor('library.left-bookshelf', 385, 340),
            anchor('library.right-bookshelf', 875, 340),
            anchor('library.reading-table', 620, 505),
            anchor('library.table-lamp', 665, 420)
        ]
    ),

    // -------------------------------------------------------------
    // OFFICE
    // -------------------------------------------------------------

    [ROOM_ENVIRONMENT_IDS.OFFICE]: environment(
        ROOM_ENVIRONMENT_IDS.OFFICE,
        [
            anchor('office.wall-painting', 625, 175),
            anchor('office.left-chair', 365, 425),
            anchor('office.right-cabinet', 890, 395),
            anchor('office.central-desk', 600, 490),
            anchor('office.desk-document', 560, 411),
            anchor('office.desk-lamp', 710, 385)
        ]
    ),

    // -------------------------------------------------------------
    // VAULT
    // -------------------------------------------------------------

    [ROOM_ENVIRONMENT_IDS.VAULT]: environment(
        ROOM_ENVIRONMENT_IDS.VAULT,
        [
            anchor('vault.door-wheel', 620, 320),
            anchor('vault.security-panel', 905, 295)
        ]
    ),

    // -------------------------------------------------------------
    // NEUTRAL
    // -------------------------------------------------------------

    [ROOM_ENVIRONMENT_IDS.NEUTRAL]: environment(
        ROOM_ENVIRONMENT_IDS.NEUTRAL,
        [
            anchor('neutral.wall-frame', 640, 190),
            anchor('neutral.side-table', 640, 500)
        ]
    )
});

/**
 * Existing roomTheme.js consumers can continue using ROOM_THEMES.
 */
export const ROOM_THEMES = Object.freeze(
    Object.values(ROOM_ENVIRONMENT_IDS)
);

/**
 * Returns an environment definition or null if its ID is unknown.
 */
export function getRoomEnvironment(environmentId) {
    if (!Object.prototype.hasOwnProperty.call(
        ROOM_ENVIRONMENT_CATALOG,
        environmentId
    )) {
        return null;
    }

    return ROOM_ENVIRONMENT_CATALOG[environmentId];
}

/**
 * Returns an anchor only when it belongs to the specified environment.
 */
export function getInteractionAnchor(environmentId, anchorId) {
    if (!anchorId) {
        return null;
    }

    return getRoomEnvironment(environmentId)
        ?.anchors.find(anchor => anchor.id === anchorId) ?? null;
}

/**
 * Checks whether an anchor is registered under an environment.
 */
export function isValidInteractionAnchor(environmentId, anchorId) {
    return getInteractionAnchor(environmentId, anchorId) !== null;
}
