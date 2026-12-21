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
    default: ({ node, isCurrent, onSelect }) => (
        <button
            type="button"
            data-current={String(Boolean(isCurrent))}
            onClick={() => onSelect(node.id)}
        >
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
    connectedNodeIds: ['room-library', 'room-vault']
};

const library = {
    id: 'room-library',
    nodeKey: 'library',
    title: 'Old Library',
    mapX: 20,
    mapY: 60,
    unlocked: true,
    connectedNodeIds: ['room-archive', 'room-office']
};

const vault = {
    id: 'room-vault',
    nodeKey: 'vault',
    title: 'Secret Vault',
    mapX: 80,
    mapY: 60,
    unlocked: false,
    connectedNodeIds: ['room-archive']
};

const office = {
    id: 'room-office',
    nodeKey: 'office',
    title: 'Curator Office',
    mapX: 20,
    mapY: 90,
    unlocked: true,
    connectedNodeIds: ['room-library']
};

function mapData(currentNodeId) {
    return {
        nodes: [archive, library, vault, office],
        connections: [
            { sourceNodeId: 'room-archive', targetNodeId: 'room-library' },
            { sourceNodeId: 'room-archive', targetNodeId: 'room-vault' },
            { sourceNodeId: 'room-library', targetNodeId: 'room-office' }
        ],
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

    it('keeps the room door decorative and opens navigation only via the map overlay button', async () => {
        render(<InvestigationMap sessionId="session-1" />);

        fireEvent.click(await screen.findByRole('button', { name: 'enter room' }));

        expect(screen.getByTestId('room-scene')).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /exit/i })).toBeNull();

        fireEvent.click(screen.getByTestId('room-scene-door'));

        expect(screen.getByTestId('room-scene')).toBeInTheDocument();
        expect(screen.queryByRole('heading', { name: 'Investigation Map' })).toBeNull();

        fireEvent.click(screen.getByRole('button', { name: 'Open Investigation Map' }));

        expect(screen.getByRole('heading', { name: 'Investigation Map' })).toBeInTheDocument();
    });

    it('selecting another room on the map keeps the map open', async () => {
        render(<InvestigationMap sessionId="session-1" />);

        fireEvent.click(await screen.findByRole('button', { name: 'map Old Library' }));

        expect(screen.queryByTestId('room-scene')).toBeNull();
        expect(screen.getByTestId('room-details')).toHaveTextContent('details Old Library');
    });

    it('moves to a connected room from the map overlay, closes the map, and updates the current node', async () => {
        movePlayerLocation.mockResolvedValue(mapData('room-library'));

        render(<InvestigationMap sessionId="session-1" />);

        fireEvent.click(await screen.findByRole('button', { name: 'enter room' }));
        fireEvent.click(screen.getByRole('button', { name: 'Open Investigation Map' }));

        expect(screen.getByRole('button', { name: 'map Central Archive' })).toHaveAttribute('data-current', 'true');

        fireEvent.click(screen.getByRole('button', { name: 'map Old Library' }));

        expect(await screen.findByRole('heading', { name: 'Old Library' })).toBeInTheDocument();
        expect(screen.getByTestId('room-scene')).toHaveClass('room-scene--library');
        expect(screen.getByTestId('scene-room-details')).toHaveTextContent('details Old Library');
        expect(movePlayerLocation).toHaveBeenCalledWith('session-1', 'room-library');
        expect(screen.queryByRole('heading', { name: 'Investigation Map' })).toBeNull();

        fireEvent.click(screen.getByRole('button', { name: 'Open Investigation Map' }));

        expect(screen.getByRole('button', { name: 'map Old Library' })).toHaveAttribute('data-current', 'true');
        expect(screen.getByRole('button', { name: 'map Central Archive' })).toHaveAttribute('data-current', 'false');
    });

    it('prevents movement to a non-connected room from the map overlay', async () => {
        render(<InvestigationMap sessionId="session-1" />);

        fireEvent.click(await screen.findByRole('button', { name: 'enter room' }));
        fireEvent.click(screen.getByRole('button', { name: 'Open Investigation Map' }));

        fireEvent.click(screen.getByRole('button', { name: 'map Curator Office' }));

        expect(movePlayerLocation).not.toHaveBeenCalled();
        expect(screen.getByRole('status')).toHaveTextContent(
            'Curator Office is not directly connected to your current location.'
        );
        expect(screen.getByRole('heading', { name: 'Investigation Map' })).toBeInTheDocument();
        expect(screen.getByRole('heading', { name: 'Central Archive' })).toBeInTheDocument();
    });

    it('prevents movement to a locked room from the map overlay', async () => {
        render(<InvestigationMap sessionId="session-1" />);

        fireEvent.click(await screen.findByRole('button', { name: 'enter room' }));
        fireEvent.click(screen.getByRole('button', { name: 'Open Investigation Map' }));

        fireEvent.click(screen.getByRole('button', { name: 'map Secret Vault' }));

        expect(movePlayerLocation).not.toHaveBeenCalled();
        expect(screen.getByRole('status')).toHaveTextContent(
            'Secret Vault is locked. Complete the required unlock conditions before entering.'
        );
        expect(screen.getByRole('heading', { name: 'Investigation Map' })).toBeInTheDocument();
        expect(screen.getByRole('heading', { name: 'Central Archive' })).toBeInTheDocument();
    });

    it('keeps the current room and displays an error when movement fails', async () => {
        movePlayerLocation.mockRejectedValue(new Error('Failed to move to room.'));

        render(<InvestigationMap sessionId="session-1" />);

        fireEvent.click(await screen.findByRole('button', { name: 'enter room' }));
        fireEvent.click(screen.getByRole('button', { name: 'Open Investigation Map' }));

        fireEvent.click(screen.getByRole('button', { name: 'map Old Library' }));

        const errors = await screen.findAllByText('Failed to move to room.');

        expect(errors.length).toBeGreaterThan(0);
        expect(movePlayerLocation).toHaveBeenCalledWith('session-1', 'room-library');
        expect(screen.getByRole('heading', { name: 'Central Archive' })).toBeInTheDocument();
        expect(screen.queryByRole('heading', { name: 'Old Library' })).toBeNull();
    });
});
