import { getRoomEnvironment, ROOM_ENVIRONMENT_IDS } from './roomEnvironmentCatalog';

export { ROOM_THEMES } from './roomEnvironmentCatalog';

const THEME_PATTERNS = [
    [
        ROOM_ENVIRONMENT_IDS.VAULT,
        /vault|safe|strongroom|treasury|bunker/
    ],
    [
        ROOM_ENVIRONMENT_IDS.LIBRARY,
        /library|book|reading|catalogue|study hall/
    ],
    [
        ROOM_ENVIRONMENT_IDS.OFFICE,
        /office|curator|study|desk|director/
    ],
    [
        ROOM_ENVIRONMENT_IDS.ARCHIVE,
        /archive|entry|entrance|hall|registry|reception|lobby/
    ]
];

/**
 * Resolves a room to one of the predefined environment IDs.
 *
 * Unknown rooms use the predefined neutral environment.
 */
export function resolveRoomTheme(room) {
    if (!room) {
        return ROOM_ENVIRONMENT_IDS.NEUTRAL;
    }

    const text = `${room.nodeKey ?? ''} ${room.title ?? ''}`.toLowerCase();

    for (const [environmentId, pattern] of THEME_PATTERNS) {
        if (pattern.test(text)) {
            return environmentId;
        }
    }

    return ROOM_ENVIRONMENT_IDS.NEUTRAL;
}

function explicitEnvironmentId(room, presentation) {
    const candidate = presentation?.environmentId
        ?? presentation?.environment
        ?? room?.environmentId
        ?? room?.environment
        ?? null;

    return typeof candidate === 'string' && candidate.trim()
        ? candidate.trim().toLowerCase()
        : null;
}

export function resolveRoomEnvironment(room, presentation = null) {
    const environmentId = explicitEnvironmentId(room, presentation);

    if (environmentId === null) {
        return resolveRoomTheme(room);
    }

    return getRoomEnvironment(environmentId)
        ? environmentId
        : ROOM_ENVIRONMENT_IDS.NEUTRAL;
}
