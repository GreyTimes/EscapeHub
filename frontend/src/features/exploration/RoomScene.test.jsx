import { describe, expect, it } from 'vitest';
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
            <RoomScene room={office}>
                <p>Room content</p>
            </RoomScene>
        );

        expect(screen.getByRole('heading', { name: 'Curator Office' })).toBeInTheDocument();
        expect(screen.getByText('In Progress')).toBeInTheDocument();
        expect(screen.getByText('Room content')).toBeInTheDocument();
        expect(screen.getByTestId('room-scene')).toHaveClass('room-scene--office');
        expect(container.querySelector('.room-scene__backdrop')).toHaveAttribute('data-theme', 'office');
    });

    it('renders the door as a decorative element without navigation behavior', () => {
        render(<RoomScene room={office} />);

        const door = screen.getByTestId('room-scene-door');

        expect(door).toBeInTheDocument();
        expect(door.tagName).not.toBe('BUTTON');
        expect(screen.queryByRole('button', { name: /exit/i })).toBeNull();
        expect(screen.queryByText(/back to map/i)).toBeNull();

        fireEvent.click(door);
        expect(screen.getByTestId('room-scene')).toBeInTheDocument();
    });

    it('uses the neutral background for rooms without a known theme', () => {
        render(<RoomScene room={{ id: 'g', title: 'Rose Garden' }} />);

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

        const { container } = render(<RoomScene room={archive} />);

        expect(findPlaqueText(archive)).toBe('B-1894');
        expect(container.querySelector('.room-scene__backdrop')).toHaveTextContent('B-1894');
        expect(findPlaqueText({ description: 'No code here.' })).toBeNull();
    });
});
