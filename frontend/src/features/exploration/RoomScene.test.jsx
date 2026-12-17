import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';

import RoomScene, { findPlaqueText } from './RoomScene';

const office = {
    id: 'room-office',
    nodeKey: 'office',
    title: 'Curator Office',
    progressStatus: 'IN_PROGRESS'
};

describe('RoomScene', () => {
    it('shows the room title, its status and a background for that room', () => {
        const { container } = render(
            <RoomScene room={office} onExit={() => {}}>
                <p>Room content</p>
            </RoomScene>
        );

        expect(screen.getByRole('heading', { name: 'Curator Office' })).toBeInTheDocument();
        expect(screen.getByText('In Progress')).toBeInTheDocument();
        expect(screen.getByText('Room content')).toBeInTheDocument();
        expect(screen.getByTestId('room-scene')).toHaveClass('room-scene--office');
        expect(container.querySelector('.room-scene__backdrop')).toHaveAttribute('data-theme', 'office');
    });

    it('returns to the map through the exit door', () => {
        const onExit = vi.fn();

        render(<RoomScene room={office} onExit={onExit} />);

        fireEvent.click(screen.getByRole('button', { name: 'Exit to map' }));

        expect(onExit).toHaveBeenCalledTimes(1);
    });

    it('disables the exit door while a move is in progress', () => {
        render(<RoomScene room={office} onExit={() => {}} exitDisabled />);

        expect(screen.getByRole('button', { name: 'Exit to map' })).toBeDisabled();
    });

    it('uses the neutral background for rooms without a known theme', () => {
        render(<RoomScene room={{ id: 'g', title: 'Rose Garden' }} onExit={() => {}} />);

        expect(screen.getByTestId('room-scene')).toHaveClass('room-scene--neutral');
        expect(screen.getByText('Not Visited')).toBeInTheDocument();
    });

    it('writes the code from the room description on the archive plaque', () => {
        const archive = {
            id: 'entry',
            nodeKey: 'entry',
            title: 'Central Archive',
            description: 'A plaque above the entrance displays the accession code B-1894.'
        };

        const { container } = render(<RoomScene room={archive} onExit={() => {}} />);

        expect(findPlaqueText(archive)).toBe('B-1894');
        expect(container.querySelector('.room-scene__backdrop')).toHaveTextContent('B-1894');
        expect(findPlaqueText({ description: 'No code here.' })).toBeNull();
    });
});
