import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';

import RoomScene from './RoomScene';
import { ROOM_ENVIRONMENT_CATALOG } from './roomEnvironmentCatalog';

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
        expect(container.querySelector('.room-scene__backdrop')).toHaveAttribute('data-environment-id', 'office');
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

    it('never writes mission text into the background', () => {
        const archive = {
            id: 'entry',
            nodeKey: 'entry',
            title: 'Central Archive',
            description: 'A plaque above the entrance displays the accession code B-1894.'
        };

        const { container } = render(<RoomScene room={archive} onExit={() => {}} />);
        const backdrop = container.querySelector('.room-scene__backdrop');

        expect(backdrop).toHaveAttribute('data-environment-id', 'archive');
        expect(backdrop).not.toHaveTextContent('B-1894');
        expect(backdrop.querySelectorAll('text')).toHaveLength(0);
    });

    it('uses the environment from the room presentation instead of guessing from the title', () => {
        render(
            <RoomScene
                room={{ id: 'r1', nodeKey: 'library', title: 'Old Library' }}
                presentation={{ environmentId: 'VAULT' }}
                onExit={() => {}}
            />
        );

        expect(screen.getByTestId('room-scene')).toHaveClass('room-scene--vault');
    });

    it('places content on every anchor of the room environment', () => {
        const { container } = render(
            <RoomScene
                room={office}
                onExit={() => {}}
                renderAnchor={(anchor) => <span>{anchor.id}</span>}
            />
        );

        const placed = Array.from(container.querySelectorAll('.room-scene__anchor'));
        const expected = ROOM_ENVIRONMENT_CATALOG.office.anchors;

        expect(placed.map((element) => element.dataset.anchorId)).toEqual(
            expected.map((anchor) => anchor.id)
        );

        const desk = container.querySelector('.room-scene__anchor[data-anchor-id="office.central-desk"]');

        expect(parseFloat(desk.style.left)).toBeCloseTo((600 / 1280) * 100, 3);
        expect(parseFloat(desk.style.top)).toBeCloseTo((490 / 760) * 100, 3);
    });

    it('skips anchors without content and renders no anchor layer by default', () => {
        const { container, rerender } = render(<RoomScene room={office} onExit={() => {}} />);

        expect(container.querySelector('.room-scene__anchors')).toBeNull();

        rerender(
            <RoomScene
                room={office}
                onExit={() => {}}
                renderAnchor={(anchor) => (anchor.id === 'office.desk-lamp' ? <span>lamp</span> : null)}
            />
        );

        expect(container.querySelectorAll('.room-scene__anchor')).toHaveLength(1);
        expect(screen.getByText('lamp')).toBeInTheDocument();
    });
});
