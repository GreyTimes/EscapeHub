import { describe, expect, it } from 'vitest';

import { resolveRoomEnvironment, resolveRoomTheme } from './roomTheme';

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

describe('resolveRoomEnvironment', () => {
    it('uses the explicit environment of schema version 2 rooms', () => {
        expect(resolveRoomEnvironment({ title: 'Old Library', environment: 'OFFICE' })).toBe('office');
        expect(resolveRoomEnvironment({ title: 'Hall', environmentId: 'vault' })).toBe('vault');
    });

    it('prefers the room presentation configuration', () => {
        expect(
            resolveRoomEnvironment(
                { title: 'Old Library', environment: 'LIBRARY' },
                { environmentId: 'ARCHIVE' }
            )
        ).toBe('archive');
    });

    it('does not guess from the title when an explicit environment is unknown', () => {
        expect(resolveRoomEnvironment({ title: 'Old Library', environment: 'GARDEN' })).toBe('neutral');
    });

    it('keeps older missions without an environment working', () => {
        expect(resolveRoomEnvironment({ nodeKey: 'library', title: 'Old Library' })).toBe('library');
        expect(resolveRoomEnvironment({ nodeKey: 'entry', title: 'Central Archive', environment: '  ' })).toBe('archive');
        expect(resolveRoomEnvironment(null)).toBe('neutral');
    });
});
