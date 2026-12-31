import {
    beforeEach,
    describe,
    expect,
    it,
    vi
} from 'vitest';

import {
    fireEvent,
    render,
    screen,
    waitFor
} from '@testing-library/react';

import AvailableEvidence from './AvailableEvidence';

import {
    getAvailableRoomEvidence,
    discoverEvidence
} from './evidenceApi';

vi.mock('./evidenceApi', () => ({
    getAvailableRoomEvidence: vi.fn(),
    discoverEvidence: vi.fn()
}));

describe('AvailableEvidence', () => {
    beforeEach(() => {
        vi.clearAllMocks();
    });

    it('shows a loading state while retrieving evidence', () => {
        getAvailableRoomEvidence.mockImplementation(
            () => new Promise(() => {})
        );

        render(
            <AvailableEvidence
                sessionId="session-1"
                roomId="room-1"
            />
        );

        expect(
            screen.getByText('Loading available evidence...')
        ).toBeInTheDocument();
    });

    it('shows an unavailable state without a valid room', async () => {
        render(
            <AvailableEvidence
                sessionId="session-1"
                roomId={null}
            />
        );

        expect(
            await screen.findByText('Evidence unavailable')
        ).toBeInTheDocument();

        expect(getAvailableRoomEvidence).not.toHaveBeenCalled();
    });

    it('shows an empty state when the room has no undiscovered evidence', async () => {
        getAvailableRoomEvidence.mockResolvedValue([]);

        render(
            <AvailableEvidence
                sessionId="session-1"
                roomId="room-1"
            />
        );

        expect(
            await screen.findByText('No undiscovered evidence')
        ).toBeInTheDocument();
    });

    it('renders available evidence items', async () => {
        getAvailableRoomEvidence.mockResolvedValue([
            {
                id: 'evidence-1',
                title: 'Old Letter',
                description: 'A suspicious handwritten note.'
            }
        ]);

        render(
            <AvailableEvidence
                sessionId="session-1"
                roomId="room-1"
            />
        );

        expect(
            await screen.findByText('Old Letter')
        ).toBeInTheDocument();

        expect(
            screen.getByText('A suspicious handwritten note.')
        ).toBeInTheDocument();

        expect(
            screen.getByRole('button', { name: 'Examine' })
        ).toBeInTheDocument();
    });

    it('shows an error instead of an empty state when loading fails', async () => {
        getAvailableRoomEvidence.mockRejectedValue(
            new Error('Could not retrieve room evidence.')
        );

        render(
            <AvailableEvidence
                sessionId="session-1"
                roomId="room-1"
            />
        );

        expect(
            await screen.findByText(
                'Could not retrieve room evidence.'
            )
        ).toBeInTheDocument();

        expect(
            screen.queryByText('No undiscovered evidence')
        ).not.toBeInTheDocument();
    });

    it('allows retrying after a failed request', async () => {
        getAvailableRoomEvidence
            .mockRejectedValueOnce(
                new Error('Temporary failure.')
            )
            .mockResolvedValueOnce([
                {
                    id: 'evidence-1',
                    title: 'Old Letter'
                }
            ]);

        render(
            <AvailableEvidence
                sessionId="session-1"
                roomId="room-1"
            />
        );

        expect(
            await screen.findByText('Temporary failure.')
        ).toBeInTheDocument();

        fireEvent.click(
            screen.getByRole('button', { name: 'Retry' })
        );

        expect(
            await screen.findByText('Old Letter')
        ).toBeInTheDocument();

        expect(getAvailableRoomEvidence).toHaveBeenCalledTimes(2);
    });

    it('discovers evidence and notifies the parent about progress', async () => {
        const onProgressChanged = vi.fn();

        getAvailableRoomEvidence.mockResolvedValue([
            {
                id: 'evidence-1',
                title: 'Old Letter',
                description: 'A suspicious note.'
            }
        ]);

        discoverEvidence.mockResolvedValue({
            title: 'Old Letter'
        });

        render(
            <AvailableEvidence
                sessionId="session-1"
                roomId="room-1"
                onProgressChanged={onProgressChanged}
            />
        );

        await screen.findByText('Old Letter');

        fireEvent.click(
            screen.getByRole('button', { name: 'Examine' })
        );

        expect(
            await screen.findByText('Discovered: Old Letter')
        ).toBeInTheDocument();

        expect(
            screen.queryByText('Old Letter')
        ).not.toBeInTheDocument();

        expect(discoverEvidence).toHaveBeenCalledWith(
            'session-1',
            'evidence-1'
        );

        expect(onProgressChanged).toHaveBeenCalledTimes(1);

        expect(
            screen.getByText('No undiscovered evidence')
        ).toBeInTheDocument();
    });

    it('shows an error when discovering evidence fails', async () => {
        getAvailableRoomEvidence.mockResolvedValue([
            {
                id: 'evidence-1',
                title: 'Old Letter'
            }
        ]);

        discoverEvidence.mockRejectedValue(
            new Error('Unable to discover evidence.')
        );

        render(
            <AvailableEvidence
                sessionId="session-1"
                roomId="room-1"
            />
        );

        await screen.findByText('Old Letter');

        fireEvent.click(
            screen.getByRole('button', { name: 'Examine' })
        );

        expect(
            await screen.findByText('Unable to discover evidence.')
        ).toBeInTheDocument();

        expect(
            screen.getByText('Old Letter')
        ).toBeInTheDocument();
    });
});
