import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';

import AvailableRoomItems from './AvailableRoomItems';
import {
    collectInventoryItem,
    getRoomInventoryItems
} from './inventoryApi';

vi.mock('./inventoryApi', () => ({
    getRoomInventoryItems: vi.fn(),
    collectInventoryItem: vi.fn(),
    INVENTORY_SLOTS: 5
}));

describe('AvailableRoomItems team collection synchronization', () => {
    beforeEach(() => {
        vi.clearAllMocks();
    });

    it('marks an item as collected by a teammate and removes the Collect button when syncVersion increments', async () => {
        getRoomInventoryItems
            .mockResolvedValueOnce([
                {
                    id: 'item-1',
                    title: 'Brass Key',
                    description: 'A small brass key.',
                    collected: false,
                    collectedByCurrentPlayer: false,
                    collectedByDisplayName: null
                }
            ])
            .mockResolvedValueOnce([
                {
                    id: 'item-1',
                    title: 'Brass Key',
                    description: 'A small brass key.',
                    collected: true,
                    collectedByCurrentPlayer: false,
                    collectedByDisplayName: 'Maria'
                }
            ]);

        const { rerender } = render(
            <AvailableRoomItems
                sessionId="session-1"
                roomId="room-1"
                inventoryFull={false}
                syncVersion={0}
            />
        );

        expect(await screen.findByRole('button', { name: 'Collect' })).toBeInTheDocument();

        rerender(
            <AvailableRoomItems
                sessionId="session-1"
                roomId="room-1"
                inventoryFull={false}
                syncVersion={1}
            />
        );

        await waitFor(() => {
            expect(screen.getByText('(collected by Maria)')).toBeInTheDocument();
        });

        expect(screen.queryByRole('button', { name: 'Collect' })).not.toBeInTheDocument();
    });

    it('refreshes room items and disables further collection when backend responds with 409 Conflict', async () => {
        getRoomInventoryItems
            .mockResolvedValueOnce([
                {
                    id: 'item-1',
                    title: 'Brass Key',
                    collected: false,
                    collectedByCurrentPlayer: false
                }
            ])
            .mockResolvedValueOnce([
                {
                    id: 'item-1',
                    title: 'Brass Key',
                    collected: true,
                    collectedByCurrentPlayer: false,
                    collectedByDisplayName: 'Maria'
                }
            ]);

        collectInventoryItem.mockRejectedValueOnce(
            Object.assign(
                new Error('This item has already been collected in this session.'),
                { status: 409 }
            )
        );

        render(
            <AvailableRoomItems
                sessionId="session-1"
                roomId="room-1"
                inventoryFull={false}
            />
        );

        fireEvent.click(await screen.findByRole('button', { name: 'Collect' }));

        expect(
            await screen.findByText('This item has already been collected in this session.')
        ).toBeInTheDocument();

        await waitFor(() => {
            expect(screen.getByText('(collected by Maria)')).toBeInTheDocument();
        });

        expect(screen.queryByRole('button', { name: 'Collect' })).not.toBeInTheDocument();
    });
});