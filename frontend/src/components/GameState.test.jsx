
import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';

import GameState from './GameState';

describe('GameState', () => {
    it('renders the loading state', () => {
        render(
            <GameState
                variant="loading"
                message="Loading evidence..."
            />
        );

        expect(screen.getByRole('status')).toBeInTheDocument();
        expect(screen.getByText('Loading evidence...')).toBeInTheDocument();
        expect(
            document.querySelector('.game-state__spinner')
        ).toBeInTheDocument();
    });

    it('renders the empty state', () => {
        render(
            <GameState
                variant="empty"
                title="No evidence found"
                message="Explore the room to discover evidence."
            />
        );

        expect(
            screen.getByRole('status')
        ).toBeInTheDocument();

        expect(
            screen.getByText('No evidence found')
        ).toBeInTheDocument();

        expect(
            screen.getByText('Explore the room to discover evidence.')
        ).toBeInTheDocument();
    });

    it('renders the error state as an alert', () => {
        render(
            <GameState
                variant="error"
                title="Unable to load evidence"
                message="Please try again."
            />
        );

        expect(screen.getByRole('alert')).toBeInTheDocument();

        expect(
            screen.getByText('Please try again.')
        ).toBeInTheDocument();
    });

    it('renders the unavailable state', () => {
        render(
            <GameState
                variant="unavailable"
                title="Section unavailable"
                message="Mission data is not available."
            />
        );

        expect(screen.getByRole('status')).toBeInTheDocument();

        expect(
            screen.getByText('Section unavailable')
        ).toBeInTheDocument();
    });

    it('calls the retry callback when its action is clicked', () => {
        const onAction = vi.fn();

        render(
            <GameState
                variant="error"
                message="Failed to load puzzles."
                actionLabel="Retry"
                onAction={onAction}
            />
        );

        fireEvent.click(
            screen.getByRole('button', { name: 'Retry' })
        );

        expect(onAction).toHaveBeenCalledTimes(1);
    });

    it('does not render an action without a callback', () => {
        render(
            <GameState
                variant="error"
                message="Something went wrong."
                actionLabel="Retry"
            />
        );

        expect(
            screen.queryByRole('button')
        ).not.toBeInTheDocument();
    });

    it('uses the empty variant for an invalid variant', () => {
        render(
            <GameState
                variant="invalid"
                message="Fallback state"
            />
        );

        expect(
            document.querySelector('.game-state--empty')
        ).toBeInTheDocument();
    });
});
