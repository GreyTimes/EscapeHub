import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';

import RoomObjectives from './RoomObjectives';

const objectives = [
    { id: 'puzzle-1', kind: 'puzzle', section: 'puzzles', label: 'Solve the puzzle', detail: 'Surname on the letter?', done: true, required: true },
    { id: 'evidence-1', kind: 'evidence', section: 'evidence', label: 'Examine', detail: 'Signed Note', done: false, required: true },
    { id: 'item-1', kind: 'item', section: 'items', label: 'Collect', detail: 'Brass Key', done: false, required: false }
];

const summary = { total: 2, done: 1, remaining: 1, complete: false, optionalTotal: 1, optionalDone: 0 };

describe('RoomObjectives', () => {
    it('shows a searching state until the room data is ready', () => {
        render(<RoomObjectives ready={false} />);

        expect(screen.getByText('Searching the room...')).toBeInTheDocument();
    });

    it('shows progress and every objective of the room', () => {
        render(<RoomObjectives ready objectives={objectives} summary={summary} />);

        expect(screen.getByText('1 / 2 complete')).toBeInTheDocument();
        expect(screen.getByRole('progressbar', { name: 'Room progress' }))
            .toHaveAttribute('aria-valuenow', '1');
        expect(screen.getByText('Signed Note')).toBeInTheDocument();
        expect(screen.getByText('Brass Key')).toBeInTheDocument();
        expect(screen.getByText('optional')).toBeInTheDocument();
    });

    it('marks finished objectives as done', () => {
        render(<RoomObjectives ready objectives={objectives} summary={summary} />);

        const solved = screen.getByRole('button', { name: /Solve the puzzle/ });

        expect(solved).toHaveClass('room-objective--done');
        expect(screen.getByRole('button', { name: /Examine/ }))
            .not.toHaveClass('room-objective--done');
    });

    it('opens the matching room section when an objective is clicked', () => {
        const onFocusSection = vi.fn();

        render(
            <RoomObjectives
                ready
                objectives={objectives}
                summary={summary}
                onFocusSection={onFocusSection}
            />
        );

        fireEvent.click(screen.getByRole('button', { name: /Collect/ }));

        expect(onFocusSection).toHaveBeenCalledWith('items');
    });

    it('celebrates a cleared room', () => {
        render(
            <RoomObjectives
                ready
                objectives={objectives}
                summary={{ ...summary, done: 2, remaining: 0, complete: true }}
            />
        );

        expect(screen.getByText(/Room cleared/)).toBeInTheDocument();
    });

    it('explains when there is nothing to investigate', () => {
        render(<RoomObjectives ready objectives={[]} summary={{ total: 0, done: 0 }} />);

        expect(screen.getByText('There is nothing left to investigate in this room.'))
            .toBeInTheDocument();
    });
});
