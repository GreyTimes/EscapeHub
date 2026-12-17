import { describe, expect, it } from 'vitest';

import { resolveRoomTheme } from './roomTheme';

describe('resolveRoomTheme', () => {
    it('uses the node key to pick the room background', () => {
        expect(resolveRoomTheme({ nodeKey: 'entry', title: 'Central Archive' })).toBe('archive');
        expect(resolveRoomTheme({ nodeKey: 'library', title: 'Old Library' })).toBe('library');
        expect(resolveRoomTheme({ nodeKey: 'office', title: 'Curator Office' })).toBe('office');
        expect(resolveRoomTheme({ nodeKey: 'vault', title: 'Hidden Vault' })).toBe('vault');
    });

    it('falls back to the room title when the key is unknown', () => {
        expect(resolveRoomTheme({ nodeKey: 'room-7', title: 'Reading Room' })).toBe('library');
        expect(resolveRoomTheme({ title: 'Strongroom' })).toBe('vault');
    });

    it('uses the neutral background for unrecognised or missing rooms', () => {
        expect(resolveRoomTheme({ nodeKey: 'garden', title: 'Rose Garden' })).toBe('neutral');
        expect(resolveRoomTheme(null)).toBe('neutral');
    });
});
