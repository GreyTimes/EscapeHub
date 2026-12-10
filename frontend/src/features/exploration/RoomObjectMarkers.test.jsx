import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';

import RoomObjectMarkers from './RoomObjectMarkers';

describe('RoomObjectMarkers', () => {
    it('shows one clickable marker for each kind of open object', () => {
        render(
            <RoomObjectMarkers
                roomTitle="Curator Office"
                openBySection={{ evidence: 1, puzzles: 2, items: 1 }}
            />
        );

        expect(screen.getByRole('button', { name: 'Open 1 clue in Curator Office' }))
            .toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Open 2 puzzles in Curator Office' }))
            .toHaveTextContent('2');
        expect(screen.getByRole('button', { name: 'Open 1 item in Curator Office' }))
            .toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /research/ })).not.toBeInTheDocument();
    });

    it('opens the matching section when a marker is clicked', () => {
        const onOpen = vi.fn();

        render(
            <RoomObjectMarkers
                roomTitle="Curator Office"
                openBySection={{ external: 1 }}
                onOpen={onOpen}
            />
        );

        fireEvent.click(
            screen.getByRole('button', { name: 'Open 1 research puzzle in Curator Office' })
        );

        expect(onOpen).toHaveBeenCalledWith('external');
    });

    it('shows that the room is clear when everything is done', () => {
        render(
            <RoomObjectMarkers
                roomTitle="Central Archive"
                openBySection={{}}
                complete
            />
        );

        expect(screen.getByText('Room clear')).toBeInTheDocument();
        expect(screen.queryByRole('button')).not.toBeInTheDocument();
    });

    it('renders nothing when the room has no objects', () => {
        const { container } = render(
            <RoomObjectMarkers roomTitle="Hallway" openBySection={{}} />
        );

        expect(container).toBeEmptyDOMElement();
    });
});
