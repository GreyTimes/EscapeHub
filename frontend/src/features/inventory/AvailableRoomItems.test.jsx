
import {
    beforeEach,
    describe,
    expect,
    it,
    vi
} from 'vitest';

import {
    act,
    fireEvent,
    render,
    screen,
    waitFor
} from '@testing-library/react';

import AvailableRoomItems from './AvailableRoomItems';

import {
    getRoomInventoryItems,
    collectInventoryItem
} from './inventoryApi';

vi.mock('./inventoryApi', () => ({
    getRoomInventoryItems: vi.fn(),
    collectInventoryItem: vi.fn(),
    INVENTORY_SLOTS: 5
}));

describe('AvailableRoomItems', () => {
    beforeEach(() => {
        vi.clearAllMocks();
    });

    it('shows a loading state while retrieving room items', () => {
        getRoomInventoryItems.mockImplementation(
            () => new Promise(() => {})
        );

        render(
            <AvailableRoomItems
                sessionId="session-1"
                roomId="room-1"
                inventoryFull={false}
            />
        );

        expect(
            screen.getByText('Loading room items...')
        ).toBeInTheDocument();
    });

    it('shows an unavailable state without a valid room', async () => {
        render(
            <AvailableRoomItems
                sessionId="session-1"
                roomId={null}
                inventoryFull={false}
            />
        );

        expect(
            await screen.findByText('Room items unavailable')
        ).toBeInTheDocument();

        expect(getRoomInventoryItems).not.toHaveBeenCalled();
    });

    it('shows an empty state when the room contains no items', async () => {
        getRoomInventoryItems.mockResolvedValue([]);

        render(
            <AvailableRoomItems
                sessionId="session-1"
                roomId="room-1"
                inventoryFull={false}
            />
        );

        expect(
            await screen.findByText('No items in this room')
        ).toBeInTheDocument();
    });

    it('renders available room items', async () => {
        getRoomInventoryItems.mockResolvedValue([
            {
                id: 'item-1',
                title: 'Old Key',
                description: 'A rusty key.'
            }
        ]);

        render(
            <AvailableRoomItems
                sessionId="session-1"
                roomId="room-1"
                inventoryFull={false}
            />
        );

        expect(
            await screen.findByText('Old Key')
        ).toBeInTheDocument();

        expect(
            screen.getByRole('listitem')
        ).toHaveTextContent('A rusty key.');

        expect(
            screen.getByRole('button', { name: 'Collect' })
        ).toBeInTheDocument();
    });

    it('shows an error instead of an empty state when loading fails', async () => {
        getRoomInventoryItems.mockRejectedValue(
            new Error('Failed to retrieve room items.')
        );

        render(
            <AvailableRoomItems
                sessionId="session-1"
                roomId="room-1"
                inventoryFull={false}
            />
        );

        expect(
            await screen.findByText(
                'Failed to retrieve room items.'
            )
        ).toBeInTheDocument();

        expect(
            screen.queryByText('No items in this room')
        ).not.toBeInTheDocument();
    });

    it('allows retrying after a failed request', async () => {
        getRoomInventoryItems
            .mockRejectedValueOnce(
                new Error('Temporary failure.')
            )
            .mockResolvedValueOnce([
                {
                    id: 'item-1',
                    title: 'Old Key'
                }
            ]);

        render(
            <AvailableRoomItems
                sessionId="session-1"
                roomId="room-1"
                inventoryFull={false}
            />
        );

        expect(
            await screen.findByText('Temporary failure.')
        ).toBeInTheDocument();

        fireEvent.click(
            screen.getByRole('button', { name: 'Retry' })
        );

        expect(
            await screen.findByText('Old Key')
        ).toBeInTheDocument();

        expect(getRoomInventoryItems).toHaveBeenCalledTimes(2);
    });

    it('collects an item and notifies the parent', async () => {
        const onInventoryChanged = vi.fn();

        getRoomInventoryItems.mockResolvedValue([
            {
                id: 'item-1',
                title: 'Old Key',
                description: 'A rusty key.',
                collected: false
            }
        ]);

        collectInventoryItem.mockResolvedValue({
            title: 'Old Key'
        });

        render(
            <AvailableRoomItems
                sessionId="session-1"
                roomId="room-1"
                inventoryFull={false}
                onInventoryChanged={onInventoryChanged}
            />
        );

        await screen.findByText('Old Key');

        fireEvent.click(
            screen.getByRole('button', { name: 'Collect' })
        );

        expect(
            await screen.findByText('Added to your inventory: Old Key')
        ).toBeInTheDocument();

        expect(
            screen.getByText('(in your inventory)')
        ).toBeInTheDocument();

        expect(collectInventoryItem).toHaveBeenCalledWith(
            'session-1',
            'item-1'
        );

        expect(onInventoryChanged).toHaveBeenCalledTimes(1);
    });

    it('preserves the item and shows an error when collection fails', async () => {
        getRoomInventoryItems.mockResolvedValue([
            {
                id: 'item-1',
                title: 'Old Key',
                collected: false
            }
        ]);

        collectInventoryItem.mockRejectedValue(
            new Error('Collection failed.')
        );

        render(
            <AvailableRoomItems
                sessionId="session-1"
                roomId="room-1"
                inventoryFull={false}
            />
        );

        await screen.findByText('Old Key');

        fireEvent.click(
            screen.getByRole('button', { name: 'Collect' })
        );

        expect(
            await screen.findByText('Collection failed.')
        ).toBeInTheDocument();

        expect(
            screen.getByText('Old Key')
        ).toBeInTheDocument();
    });

    it('shows a specific message when the inventory is full', async () => {
        getRoomInventoryItems.mockResolvedValue([
            {
                id: 'item-1',
                title: 'Old Key',
                collected: false
            }
        ]);

        render(
            <AvailableRoomItems
                sessionId="session-1"
                roomId="room-1"
                inventoryFull={true}
            />
        );

        expect(
            await screen.findByText(
                'Your inventory is full (5 items).'
            )
        ).toBeInTheDocument();

        expect(
            screen.getByRole('button', { name: 'Collect' })
        ).toBeDisabled();
    });

    it('does not display stale items after switching rooms', async () => {
        let resolveSecondRequest;

        getRoomInventoryItems
            .mockResolvedValueOnce([
                {
                    id: 'room-1-item',
                    title: 'Room One Item'
                }
            ])
            .mockImplementationOnce(
                () => new Promise((resolve) => {
                    resolveSecondRequest = resolve;
                })
            );

        const { rerender } = render(
            <AvailableRoomItems
                sessionId="session-1"
                roomId="room-1"
                inventoryFull={false}
            />
        );

        expect(
            await screen.findByText('Room One Item')
        ).toBeInTheDocument();

        rerender(
            <AvailableRoomItems
                sessionId="session-1"
                roomId="room-2"
                inventoryFull={false}
            />
        );

        await waitFor(() => {
            expect(getRoomInventoryItems).toHaveBeenCalledTimes(2);
        });

        expect(
            screen.queryByText('Room One Item')
        ).not.toBeInTheDocument();

        expect(
            screen.getByText('Loading room items...')
        ).toBeInTheDocument();

        await act(async () => {
            resolveSecondRequest([
                {
                    id: 'room-2-item',
                    title: 'Room Two Item'
                }
            ]);
        });

        expect(
            await screen.findByText('Room Two Item')
        ).toBeInTheDocument();
    });

    it('refreshes room items', async () => {
        getRoomInventoryItems.mockResolvedValue([]);

        render(
            <AvailableRoomItems
                sessionId="session-1"
                roomId="room-1"
                inventoryFull={false}
            />
        );

        await screen.findByText('No items in this room');

        fireEvent.click(
            screen.getByRole('button', { name: 'Refresh Items' })
        );

        await waitFor(() => {
            expect(getRoomInventoryItems).toHaveBeenCalledTimes(2);
        });
    });

    it('shows a generic message for server errors during collection', async () => {
        getRoomInventoryItems.mockResolvedValue([
            {
                id: 'item-1',
                title: 'Old Key'
            }
        ]);

        collectInventoryItem.mockRejectedValue(
            Object.assign(
                new Error('Internal server error.'),
                { status: 500 }
            )
        );

        render(
            <AvailableRoomItems
                sessionId="session-1"
                roomId="room-1"
                inventoryFull={false}
            />
        );

        await screen.findByText('Old Key');

        fireEvent.click(
            screen.getByRole('button', { name: 'Collect' })
        );

        expect(
            await screen.findByText(
                'Could not collect this item. Your inventory may be full or the item is no longer available.'
            )
        ).toBeInTheDocument();
    });
});
