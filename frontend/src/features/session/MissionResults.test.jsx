import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';

import MissionResults from './MissionResults';
import { getSessionResults } from '../../services/sessionApi';

vi.mock('../../services/sessionApi', () => ({
    getSessionResults: vi.fn()
}));

const results = {
    sessionId: 's-1',
    mode: 'TEAM',
    status: 'COMPLETED',
    startedAt: '2026-12-09T19:30:00Z',
    completedAt: '2026-12-09T20:14:32Z',
    totalDurationSeconds: 2672,
    solvedPuzzles: [
        { puzzleId: 'p1', question: 'What year?', finalPuzzle: false, attemptsUsed: 2, solvedByDisplayName: 'Maria' },
        { puzzleId: 'p2', question: 'Final code?', finalPuzzle: true, attemptsUsed: 1, solvedByDisplayName: 'Xaris' }
    ],
    discoveredEvidence: [
        { evidenceId: 'e1', title: 'Catalogue Card', discoveredByDisplayName: 'Maria' }
    ],
    playerContributions: [
        { userId: 'u1', displayName: 'Xaris', puzzlesSolved: 1, evidenceDiscovered: 0 },
        { userId: 'u2', displayName: 'Maria', puzzlesSolved: 1, evidenceDiscovered: 1 }
    ]
};

describe('MissionResults', () => {
    it('shows the summary of the completed mission', async () => {
        getSessionResults.mockResolvedValue(results);

        render(<MissionResults sessionId="s-1" />);

        expect(await screen.findByRole('heading', { name: 'Mission Completed!' }))
            .toBeInTheDocument();
        expect(screen.getByText('44m 32s')).toBeInTheDocument();
        expect(screen.getByText('Solved Puzzles (2)')).toBeInTheDocument();
        expect(screen.getByText('Discovered Evidence (1)')).toBeInTheDocument();
        expect(screen.getByText('Solved by Maria · 2 attempts')).toBeInTheDocument();
        expect(screen.getByText('Solved by Xaris · 1 attempt')).toBeInTheDocument();
        expect(screen.getByText('Found by Maria')).toBeInTheDocument();
    });

    it('lists the most active player first', async () => {
        getSessionResults.mockResolvedValue(results);

        render(<MissionResults sessionId="s-1" />);

        await screen.findByRole('heading', { name: 'Players' });

        const rows = screen.getAllByRole('row');

        expect(rows[1]).toHaveTextContent('Maria');
        expect(rows[2]).toHaveTextContent('Xaris');
    });

    it('goes back to the missions', async () => {
        getSessionResults.mockResolvedValue(results);
        const onBackToMissions = vi.fn();

        render(<MissionResults sessionId="s-1" onBackToMissions={onBackToMissions} />);

        fireEvent.click(await screen.findByRole('button', { name: 'Back to Missions' }));

        expect(onBackToMissions).toHaveBeenCalled();
    });

    it('shows an error when the results cannot be loaded', async () => {
        getSessionResults.mockRejectedValue(new Error('Results are not available.'));

        render(<MissionResults sessionId="s-1" />);

        expect(await screen.findByRole('alert')).toHaveTextContent('Results are not available.');
    });
});
