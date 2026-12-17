import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';

import InvestigationMap from './InvestigationMap';
import { getSessionMap, movePlayerLocation } from './explorationApi';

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
    default: ({ node, onSelect }) => (
        <button type="button" onClick={() => onSelect(node.id)}>
            {`map ${node.title}`}
        </button>
    )
}));

vi.mock('./MapPlayerMarker', () => ({
    default: () => null
}));

vi.mock('./RoomDetails', () => ({
    default: ({ room, onEnterRoom, onMove, availableMoves = [], hideHeader }) => (
        <div data-testid={hideHeader ? 'scene-room-details' : 'room-details'}>
            <span>{`details ${room?.title}`}</span>

            {onEnterRoom && (
                <button type="button" onClick={onEnterRoom}>
                    enter room
                </button>
            )}

            {availableMoves.map((target) => (
                <button key={target.id} type="button" onClick={() => onMove(target.id)}>
                    {`move ${target.title}`}
                </button>
            ))}
        </div>
    )
}));

vi.mock('../puzzle/ExternalDataPuzzle', () => ({
    default: () => null
}));

const archive = {
    id: 'room-archive',
    nodeKey: 'entry',
    title: 'Central Archive',
    mapX: 50,
    mapY: 10,
    unlocked: true,
    connectedNodeIds: ['room-library']
};

const library = {
    id: 'room-library',
    nodeKey: 'library',
    title: 'Old Library',
    mapX: 20,
    mapY: 60,
    unlocked: true,
    connectedNodeIds: ['room-archive']
};

function mapData(currentNodeId) {
    return {
        nodes: [archive, library],
        connections: [{ sourceNodeId: 'room-archive', targetNodeId: 'room-library' }],
        players: [],
        currentNodeId
    };
}

describe('InvestigationMap room scenes', () => {
    beforeEach(() => {
        vi.clearAllMocks();
        getSessionMap.mockResolvedValue(mapData('room-archive'));
    });

    it('starts on the map and enters the room scene from the current room', async () => {
        render(<InvestigationMap sessionId="session-1" />);

        expect(await screen.findByRole('heading', { name: 'Investigation Map' })).toBeInTheDocument();
        expect(screen.queryByTestId('room-scene')).toBeNull();

        fireEvent.click(screen.getByRole('button', { name: 'map Central Archive' }));

        expect(screen.getByTestId('room-scene')).toHaveClass('room-scene--archive');
        expect(screen.getByTestId('scene-room-details')).toHaveTextContent('details Central Archive');
        expect(screen.queryByRole('heading', { name: 'Investigation Map' })).toBeNull();
    });

    it('enters the room from the room details button and leaves through the door', async () => {
        render(<InvestigationMap sessionId="session-1" />);

        fireEvent.click(await screen.findByRole('button', { name: 'enter room' }));

        expect(screen.getByTestId('room-scene')).toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', { name: 'Exit to map' }));

        expect(screen.queryByTestId('room-scene')).toBeNull();
        expect(screen.getByRole('heading', { name: 'Investigation Map' })).toBeInTheDocument();
    });

    it('selecting another room on the map keeps the map open', async () => {
        render(<InvestigationMap sessionId="session-1" />);

        fireEvent.click(await screen.findByRole('button', { name: 'map Old Library' }));

        expect(screen.queryByTestId('room-scene')).toBeNull();
        expect(screen.getByTestId('room-details')).toHaveTextContent('details Old Library');
    });

    it('opens the new room scene after moving to a connected room', async () => {
        movePlayerLocation.mockResolvedValue(mapData('room-library'));

        render(<InvestigationMap sessionId="session-1" />);

        fireEvent.click(await screen.findByRole('button', { name: 'enter room' }));
        fireEvent.click(screen.getByRole('button', { name: 'move Old Library' }));

        expect(await screen.findByRole('heading', { name: 'Old Library' })).toBeInTheDocument();
        expect(screen.getByTestId('room-scene')).toHaveClass('room-scene--library');
        expect(movePlayerLocation).toHaveBeenCalledWith('session-1', 'room-library');
    });
});
