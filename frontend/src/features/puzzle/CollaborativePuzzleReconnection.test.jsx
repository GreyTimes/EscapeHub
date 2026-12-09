import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';

import CollaborativePuzzle from './CollaborativePuzzle';
import {
    getCollaborativeContribution,
    submitCollaborativeContribution
} from './puzzleApi';
import {
    NOT_RECEIVED_MESSAGE,
    OFFLINE_SUBMISSION_MESSAGE,
    RECEIVED_BUT_WRONG_MESSAGE,
    SAVED_BEFORE_DISCONNECT_MESSAGE,
    UNCONFIRMED_SUBMISSION_MESSAGE
} from './submissionMessages';
import {
    CONNECTION_STATUS,
    getConnectionState,
    reportBrowserOffline,
    reportConnectionSuccess,
    resetConnectionState
} from '../../services/connectionMonitor';

vi.mock('./puzzleApi', () => ({
    getCollaborativeContribution: vi.fn(),
    submitCollaborativeContribution: vi.fn()
}));

vi.mock('../../services/sessionApi', () => ({
    notifyMissionCompleted: vi.fn()
}));

const SESSION_ID = 'session-123';

const PUZZLE = {
    id: 'collab-puzzle-1',
    type: 'COLLABORATIVE',
    question: 'Work together to unlock the central archive.',
    finalPuzzle: false,
    solved: false,
    attemptsUsed: 0
};

function contribution(overrides = {}) {
    return {
        puzzleId: PUZZLE.id,
        contribution: {
            id: 'contrib-1',
            key: 'ledger',
            question: 'What year appears in the archive ledger?'
        },
        attemptsUsed: 1,
        solved: false,
        totalContributions: 2,
        completedContributions: 0,
        puzzleSolved: false,
        ...overrides
    };
}

function renderPuzzle(syncVersion = 0) {
    return render(
        <CollaborativePuzzle
            sessionId={SESSION_ID}
            puzzle={PUZZLE}
            syncVersion={syncVersion}
        />
    );
}

async function typeAndSubmit(answer) {
    const input = await screen.findByLabelText('Your contribution answer');

    fireEvent.change(input, { target: { value: answer } });

    await act(async () => {
        fireEvent.click(screen.getByRole('button', { name: /submit contribution/i }));
    });

    return input;
}

async function loseConnectionDuringSubmit() {
    submitCollaborativeContribution.mockRejectedValueOnce(new TypeError('Failed to fetch'));

    const input = await typeAndSubmit('1894');

    await screen.findByText(UNCONFIRMED_SUBMISSION_MESSAGE);

    return input;
}

async function reconnectWith(rerender, data, syncVersion = 1) {
    getCollaborativeContribution.mockResolvedValueOnce(data);

    act(() => {
        reportConnectionSuccess();
    });

    rerender(
        <CollaborativePuzzle
            sessionId={SESSION_ID}
            puzzle={PUZZLE}
            syncVersion={syncVersion}
        />
    );
}

describe('CollaborativePuzzle reconnection', () => {
    beforeEach(() => {
        getCollaborativeContribution.mockReset();
        submitCollaborativeContribution.mockReset();
        getCollaborativeContribution.mockResolvedValueOnce(contribution());
    });

    afterEach(() => {
        resetConnectionState();
    });

    it('keeps the answer and does not resend it when the connection drops during submission', async () => {
        const { rerender } = renderPuzzle();

        const input = await loseConnectionDuringSubmit();

        expect(input).toHaveValue('1894');
        expect(getConnectionState().status).toBe(CONNECTION_STATUS.RECONNECTING);
        expect(screen.getByRole('button', { name: /waiting for connection/i })).toBeDisabled();

        await reconnectWith(rerender, contribution({ attemptsUsed: 2, solved: true, completedContributions: 1 }));

        expect(await screen.findByText(SAVED_BEFORE_DISCONNECT_MESSAGE)).toBeInTheDocument();
        expect(screen.queryByText(UNCONFIRMED_SUBMISSION_MESSAGE)).toBeNull();
        expect(screen.queryByLabelText('Your contribution answer')).toBeNull();
        expect(submitCollaborativeContribution).toHaveBeenCalledTimes(1);
    });

    it('explains when the answer reached the server but was wrong', async () => {
        const { rerender } = renderPuzzle();

        await loseConnectionDuringSubmit();
        await reconnectWith(rerender, contribution({ attemptsUsed: 2 }));

        expect(await screen.findByText(RECEIVED_BUT_WRONG_MESSAGE)).toBeInTheDocument();
        expect(screen.getByText('Attempts: 2')).toBeInTheDocument();
        expect(submitCollaborativeContribution).toHaveBeenCalledTimes(1);
    });

    it('lets the player send again only when the answer never reached the server', async () => {
        const { rerender } = renderPuzzle();

        await loseConnectionDuringSubmit();
        await reconnectWith(rerender, contribution({ attemptsUsed: 1 }));

        expect(await screen.findByText(NOT_RECEIVED_MESSAGE)).toBeInTheDocument();
        expect(screen.getByLabelText('Your contribution answer')).toHaveValue('1894');

        submitCollaborativeContribution.mockResolvedValueOnce({
            correct: true,
            contributionSolved: true,
            attemptsUsed: 2,
            totalContributions: 2,
            completedContributions: 1,
            puzzleSolved: false,
            missionCompleted: false,
            message: 'Correct! Your contribution is complete.'
        });

        await act(async () => {
            fireEvent.click(screen.getByRole('button', { name: /submit contribution/i }));
        });

        expect(submitCollaborativeContribution).toHaveBeenCalledTimes(2);
        expect(await screen.findByText('Correct! Your contribution is complete.')).toBeInTheDocument();
    });

    it('does not send a second copy while the first answer is unconfirmed', async () => {
        renderPuzzle();

        await loseConnectionDuringSubmit();

        await act(async () => {
            fireEvent.submit(screen.getByLabelText('Your contribution answer').closest('form'));
        });

        expect(submitCollaborativeContribution).toHaveBeenCalledTimes(1);
    });

    it('does not send answers while offline and keeps what the player typed', async () => {
        renderPuzzle();

        const input = await screen.findByLabelText('Your contribution answer');

        act(() => {
            reportBrowserOffline();
        });

        fireEvent.change(input, { target: { value: '1894' } });

        expect(screen.getByRole('button', { name: /waiting for connection/i })).toBeDisabled();

        await act(async () => {
            fireEvent.submit(input.closest('form'));
        });

        expect(submitCollaborativeContribution).not.toHaveBeenCalled();
        expect(screen.getByText(OFFLINE_SUBMISSION_MESSAGE)).toBeInTheDocument();
        expect(input).toHaveValue('1894');
    });

    it('restores the assigned contribution after reconnecting when the first load failed', async () => {
        getCollaborativeContribution.mockReset();
        getCollaborativeContribution.mockRejectedValueOnce(new TypeError('Failed to fetch'));

        const { rerender } = renderPuzzle();

        expect(await screen.findByText('Unable to load collaborative puzzle')).toBeInTheDocument();

        await reconnectWith(rerender, contribution({ attemptsUsed: 3, completedContributions: 1 }));

        await waitFor(() => {
            expect(screen.getByText('What year appears in the archive ledger?')).toBeInTheDocument();
        });

        expect(screen.getByText('Attempts: 3')).toBeInTheDocument();
        expect(screen.getByText('1 / 2 contributions completed')).toBeInTheDocument();
    });

    it('shows a normal error for answers rejected by the server', async () => {
        renderPuzzle();

        submitCollaborativeContribution.mockRejectedValueOnce(
            Object.assign(new Error('You cannot submit answers while inactive.'), { status: 403 })
        );

        await typeAndSubmit('1894');

        expect(await screen.findByText('You cannot submit answers while inactive.')).toBeInTheDocument();
        expect(getConnectionState().status).toBe(CONNECTION_STATUS.CONNECTED);
        expect(screen.getByRole('button', { name: /submit contribution/i })).toBeEnabled();
    });
});
