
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
    screen
} from '@testing-library/react';

import InvestigationMap from './InvestigationMap';
import { getSessionMap } from './explorationApi';

vi.mock('./explorationApi', () => ({
    getSessionMap: vi.fn(),
    movePlayerLocation: vi.fn()
}));

vi.mock('../puzzle/useRoomPuzzles', () => ({
    default: () => ({
        puzzles: [],
        loading: false,
        loadError: null,
        available: false,
        syncPuzzles: vi.fn()
    })
}));

vi.mock('./MapRoom', () => ({
    default: () => null
}));

vi.mock('./MapPlayerMarker', () => ({
    default: () => null
}));

vi.mock('./RoomDetails', () => ({
    default: () => (
        <div data-testid="room-details" />
    )
}));

vi.mock('../puzzle/ExternalDataPuzzle', () => ({
    default: () => null
}));

function createMapData(overrides = {}) {
    return {
        nodes: [],
        connections: [],
        players: [],
        currentNodeId: null,
        ...overrides
    };
}

describe('InvestigationMap', () => {
    beforeEach(() => {
        vi.clearAllMocks();
        getSessionMap.mockReset();
    });

    it('shows an unavailable state without a session', () => {
        render(
            <InvestigationMap sessionId={null} />
        );

        expect(
            screen.getByText('Investigation map unavailable')
        ).toBeInTheDocument();

        expect(getSessionMap).not.toHaveBeenCalled();
    });

    it('shows a loading state while retrieving map data', () => {
        getSessionMap.mockImplementation(
            () => new Promise(() => {})
        );

        render(
            <InvestigationMap sessionId="session-1" />
        );

        expect(
            screen.getByText(
                'Retrieving mission rooms and connections...'
            )
        ).toBeInTheDocument();
    });

    it('shows unavailable when mission map data is missing', async () => {
        getSessionMap.mockResolvedValue(null);

        render(
            <InvestigationMap sessionId="session-1" />
        );

        expect(
            await screen.findByText(
                'Mission map data is missing or incomplete.'
            )
        ).toBeInTheDocument();
    });

    it('shows an unavailable state for an invalid map response', async () => {
        getSessionMap.mockResolvedValue({
            connections: [],
            players: []
        });

        render(
            <InvestigationMap sessionId="session-1" />
        );

        expect(
            await screen.findByText(
                'Mission map data is missing or incomplete.'
            )
        ).toBeInTheDocument();
    });

    it('shows an empty state when the mission contains no rooms', async () => {
        getSessionMap.mockResolvedValue(createMapData());

        render(
            <InvestigationMap sessionId="session-1" />
        );

        expect(
            await screen.findByText('No rooms available')
        ).toBeInTheDocument();
    });

    it('shows an error when the initial map request fails', async () => {
        getSessionMap.mockRejectedValue(
            new Error('Unable to retrieve map data.')
        );

        render(
            <InvestigationMap sessionId="session-1" />
        );

        expect(
            await screen.findByText(
                'Unable to load investigation map'
            )
        ).toBeInTheDocument();

        expect(
            screen.getByText('Unable to retrieve map data.')
        ).toBeInTheDocument();

        expect(
            screen.queryByText(
                'Retrieving mission rooms and connections...'
            )
        ).not.toBeInTheDocument();
    });

    it('allows retrying after an initial map request fails', async () => {
        getSessionMap
            .mockRejectedValueOnce(
                new Error('Server unavailable.')
            )
            .mockResolvedValueOnce(createMapData());

        render(
            <InvestigationMap sessionId="session-1" />
        );

        expect(
            await screen.findByText('Server unavailable.')
        ).toBeInTheDocument();

        fireEvent.click(
            screen.getByRole('button', { name: 'Retry' })
        );

        expect(
            await screen.findByText('No rooms available')
        ).toBeInTheDocument();

        expect(getSessionMap).toHaveBeenCalledTimes(2);
    });

    it('renders room details when map data contains rooms', async () => {
        getSessionMap.mockResolvedValue(
            createMapData({
                nodes: [
                    {
                        id: 'room-1',
                        title: 'Entrance Hall',
                        mapX: 50,
                        mapY: 50,
                        connectedNodeIds: [],
                        unlocked: true
                    }
                ],
                currentNodeId: 'room-1'
            })
        );

        render(
            <InvestigationMap sessionId="session-1" />
        );

        expect(
            await screen.findByTestId('room-details')
        ).toBeInTheDocument();

        expect(
            screen.getByRole('heading', {
                name: 'Investigation Map'
            })
        ).toBeInTheDocument();
    });
});
