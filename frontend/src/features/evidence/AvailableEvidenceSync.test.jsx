import { beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';

import AvailableEvidence from './AvailableEvidence';
import { getAvailableRoomEvidence } from './evidenceApi';

vi.mock('./evidenceApi', () => ({
    getAvailableRoomEvidence: vi.fn(),
    discoverEvidence: vi.fn()
}));

describe('AvailableEvidence multiplayer synchronization', () => {
    beforeEach(() => {
        vi.clearAllMocks();
    });

    it('removes evidence automatically when syncVersion increments after a teammate discovers it', async () => {
        getAvailableRoomEvidence
            .mockResolvedValueOnce([
                { id: 'ev-1', title: 'Catalogue Card', description: 'Catalogued in 1894.' }
            ])
            .mockResolvedValueOnce([]);

        const { rerender } = render(
            <AvailableEvidence
                sessionId="session-1"
                roomId="room-1"
                syncVersion={0}
            />
        );

        expect(await screen.findByText('Catalogue Card')).toBeInTheDocument();

        rerender(
            <AvailableEvidence
                sessionId="session-1"
                roomId="room-1"
                syncVersion={1}
            />
        );

        await waitFor(() => {
            expect(screen.queryByText('Catalogue Card')).not.toBeInTheDocument();
        });

        expect(screen.getByText('No undiscovered evidence')).toBeInTheDocument();
    });
});