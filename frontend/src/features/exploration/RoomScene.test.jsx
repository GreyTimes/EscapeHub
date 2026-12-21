import { describe, expect, it } from 'vitest';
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
            <RoomScene room={office}>
                <p>Room content</p>
            </RoomScene>
        );

        expect(screen.getByRole('heading', { name: 'Curator Office' })).toBeInTheDocument();
        expect(screen.getByText('In Progress')).toBeInTheDocument();
        expect(screen.getByText('Room content')).toBeInTheDocument();
        expect(screen.getByTestId('room-scene')).toHaveClass('room-scene--office');
        expect(container.querySelector('.room-scene__backdrop')).toHaveAttribute('data-environment-id', 'office');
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
