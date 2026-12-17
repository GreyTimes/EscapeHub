export const ROOM_THEMES = ['archive', 'library', 'office', 'vault', 'neutral'];

const THEME_PATTERNS = [
    ['vault', /vault|safe|strongroom|treasury|bunker/],
    ['library', /library|book|reading|catalogue|study hall/],
    ['office', /office|curator|study|desk|director/],
    ['archive', /archive|entry|entrance|hall|registry|reception|lobby/]
];

export function resolveRoomTheme(room) {
    if (!room) {
        return 'neutral';
    }

    const text = `${room.nodeKey ?? ''} ${room.title ?? ''}`.toLowerCase();

    for (const [theme, pattern] of THEME_PATTERNS) {
        if (pattern.test(text)) {
            return theme;
        }
    }

    return 'neutral';
}
