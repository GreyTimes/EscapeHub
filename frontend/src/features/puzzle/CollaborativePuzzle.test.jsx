import {
    beforeEach,
    describe,
    expect,
    it,
    vi
} from 'vitest';

import {
    fireEvent,
    render,
    screen,
    waitFor
} from '@testing-library/react';

import CollaborativePuzzle from './CollaborativePuzzle';
import {
    getCollaborativeContribution,
    submitCollaborativeContribution
} from './puzzleApi';
import { notifyMissionCompleted } from '../../services/sessionApi';

vi.mock('./puzzleApi', () => ({
    getCollaborativeContribution: vi.fn(),
    submitCollaborativeContribution: vi.fn()
}));

vi.mock('../../services/sessionApi', () => ({
    notifyMissionCompleted: vi.fn()
}));

const SESSION_ID = 'session-123';

const COLLAB_PUZZLE = {
    id: 'collab-puzzle-1',
    type: 'COLLABORATIVE',
    question: 'Work together to unlock the central archive.',
    finalPuzzle: false,
    solved: false,
    attemptsUsed: 0
};

function createContributionResponse(overrides = {}) {
    return {
        puzzleId: COLLAB_PUZZLE.id,
        contribution: {
            id: 'contrib-1',
            key: 'ledger',
            question: 'What year appears in the archive ledger?'
        },
        attemptsUsed: 0,
        solved: false,
        totalContributions: 2,
        completedContributions: 0,
        puzzleSolved: false,
        ...overrides
    };
}

describe('CollaborativePuzzle', () => {
    beforeEach(() => {
        vi.clearAllMocks();
        getCollaborativeContribution.mockReset();
        submitCollaborativeContribution.mockReset();
        notifyMissionCompleted.mockReset();
    });

    it('renders loading state and then displays the assigned contribution, instructions and team progress', async () => {
        getCollaborativeContribution.mockResolvedValue(
            createContributionResponse({
                totalContributions: 3,
                completedContributions: 1
            })
        );

        render(
            <CollaborativePuzzle
                sessionId={SESSION_ID}
                puzzle={COLLAB_PUZZLE}
            />
        );

        expect(
            screen.getByText('Loading your assigned contribution...')
        ).toBeInTheDocument();

        expect(
            await screen.findByText('What year appears in the archive ledger?')
        ).toBeInTheDocument();

        expect(
            screen.getByText('Work together to unlock the central archive.')
        ).toBeInTheDocument();

        expect(
            screen.getByText(/Each team member receives an individual contribution/i)
        ).toBeInTheDocument();

        expect(
            screen.getByText('1 / 3 contributions completed')
        ).toBeInTheDocument();

        const progressBar = screen.getByRole('progressbar', {
            name: 'Team collaborative puzzle progress'
        });
        expect(progressBar).toHaveAttribute('aria-valuenow', '1');
        expect(progressBar).toHaveAttribute('aria-valuemax', '3');

        // Only the current player's contribution has an interactive input.
        expect(
            screen.getAllByRole('textbox')
        ).toHaveLength(1);

        expect(
            screen.getByText('Your Contribution:')
        ).toBeInTheDocument();

        expect(
            screen.getByText('Teammate #1:')
        ).toBeInTheDocument();

        expect(
            screen.getByText('Teammate #2:')
        ).toBeInTheDocument();
    });

    it('submits an incorrect answer, shows feedback, and allows independent retry', async () => {
        const onProgressChanged = vi.fn();

        getCollaborativeContribution.mockResolvedValue(
            createContributionResponse()
        );

        submitCollaborativeContribution
            .mockResolvedValueOnce({
                puzzleId: COLLAB_PUZZLE.id,
                contributionId: 'contrib-1',
                correct: false,
                contributionSolved: false,
                attemptsUsed: 1,
                totalContributions: 2,
                completedContributions: 0,
                puzzleSolved: false,
                missionCompleted: false,
                message: 'Wrong answer. Try again.'
            })
            .mockResolvedValueOnce({
                puzzleId: COLLAB_PUZZLE.id,
                contributionId: 'contrib-1',
                correct: true,
                contributionSolved: true,
                attemptsUsed: 2,
                totalContributions: 2,
                completedContributions: 1,
                puzzleSolved: false,
                missionCompleted: false,
                message: 'Correct! Your contribution is complete.'
            });

        render(
            <CollaborativePuzzle
                sessionId={SESSION_ID}
                puzzle={COLLAB_PUZZLE}
                onProgressChanged={onProgressChanged}
            />
        );

        const input = await screen.findByRole('textbox', {
            name: 'Your contribution answer'
        });

        fireEvent.change(input, { target: { value: '1900' } });
        fireEvent.click(
            screen.getByRole('button', { name: 'Submit Contribution' })
        );

        expect(
            await screen.findByText('Incorrect answer')
        ).toBeInTheDocument();
        expect(
            screen.getByText('Wrong answer. Try again.')
        ).toBeInTheDocument();
        expect(
            screen.getByText('Attempts: 1')
        ).toBeInTheDocument();
        expect(onProgressChanged).not.toHaveBeenCalled();

        // Retry independently with the correct answer.
        fireEvent.change(input, { target: { value: '1894' } });
        fireEvent.click(
            screen.getByRole('button', { name: 'Submit Contribution' })
        );

        expect(
            await screen.findByText('Correct answer')
        ).toBeInTheDocument();
        expect(
            screen.getByText('Correct! Your contribution is complete.')
        ).toBeInTheDocument();
        expect(
            screen.getByText('1 / 2 contributions completed')
        ).toBeInTheDocument();
        expect(
            screen.getByText('Contribution solved')
        ).toBeInTheDocument();
        expect(
            screen.queryByRole('button', { name: 'Submit Contribution' })
        ).not.toBeInTheDocument();

        expect(submitCollaborativeContribution).toHaveBeenCalledWith(
            SESSION_ID,
            COLLAB_PUZZLE.id,
            '1894'
        );
        expect(onProgressChanged).toHaveBeenCalledTimes(1);
    });

    it('displays completion notification and notifies mission completion when final collaborative puzzle is solved', async () => {
        const finalCollabPuzzle = {
            ...COLLAB_PUZZLE,
            finalPuzzle: true
        };

        getCollaborativeContribution.mockResolvedValue(
            createContributionResponse({
                totalContributions: 2,
                completedContributions: 1
            })
        );

        submitCollaborativeContribution.mockResolvedValue({
            puzzleId: COLLAB_PUZZLE.id,
            contributionId: 'contrib-1',
            correct: true,
            contributionSolved: true,
            attemptsUsed: 1,
            totalContributions: 2,
            completedContributions: 2,
            puzzleSolved: true,
            missionCompleted: true,
            message: 'Correct! Your team completed the mission.'
        });

        render(
            <CollaborativePuzzle
                sessionId={SESSION_ID}
                puzzle={finalCollabPuzzle}
            />
        );

        const input = await screen.findByRole('textbox', {
            name: 'Your contribution answer'
        });

        fireEvent.change(input, { target: { value: '1894' } });
        fireEvent.click(
            screen.getByRole('button', { name: 'Submit Contribution' })
        );

        expect(
            await screen.findByText('Collaborative puzzle completed!')
        ).toBeInTheDocument();
        expect(
            screen.getByText('Mission completed!')
        ).toBeInTheDocument();
        expect(
            screen.getByText('2 / 2 contributions completed')
        ).toBeInTheDocument();

        expect(notifyMissionCompleted).toHaveBeenCalledWith(SESSION_ID);
    });

    it('displays a waiting state when there are not enough active teammates and allows checking again', async () => {
        getCollaborativeContribution
            .mockRejectedValueOnce(
                Object.assign(
                    new Error(
                        'Not enough active players to activate this collaborative puzzle.'
                    ),
                    { status: 400 }
                )
            )
            .mockResolvedValueOnce(createContributionResponse());

        render(
            <CollaborativePuzzle
                sessionId={SESSION_ID}
                puzzle={COLLAB_PUZZLE}
            />
        );

        expect(
            await screen.findByText(
                'Not enough active players to activate this collaborative puzzle.'
            )
        ).toBeInTheDocument();

        fireEvent.click(
            screen.getByRole('button', { name: 'Check Again' })
        );

        expect(
            await screen.findByText('What year appears in the archive ledger?')
        ).toBeInTheDocument();

        expect(getCollaborativeContribution).toHaveBeenCalledTimes(2);
    });

    it('updates team progress automatically when syncVersion increments', async () => {
        getCollaborativeContribution
            .mockResolvedValueOnce(
                createContributionResponse({
                    totalContributions: 2,
                    completedContributions: 0,
                    puzzleSolved: false
                })
            )
            .mockResolvedValueOnce(
                createContributionResponse({
                    totalContributions: 2,
                    completedContributions: 1,
                    puzzleSolved: false
                })
            );

        const { rerender } = render(
            <CollaborativePuzzle
                sessionId={SESSION_ID}
                puzzle={COLLAB_PUZZLE}
                syncVersion={0}
            />
        );

        expect(
            await screen.findByText('0 / 2 contributions completed')
        ).toBeInTheDocument();

        rerender(
            <CollaborativePuzzle
                sessionId={SESSION_ID}
                puzzle={COLLAB_PUZZLE}
                syncVersion={1}
            />
        );

        await waitFor(() => {
            expect(
                screen.getByText('1 / 2 contributions completed')
            ).toBeInTheDocument();
        });

        expect(getCollaborativeContribution).toHaveBeenCalledTimes(2);
    });

    it('restores the existing assigned contribution and solved state after reconnect', async () => {
        const persistedAssignment = createContributionResponse({
            contribution: {
                id: 'contrib-persisted',
                key: 'letter',
                question: 'What surname appears on the signed letter?'
            },
            attemptsUsed: 2,
            solved: true,
            totalContributions: 2,
            completedContributions: 1,
            puzzleSolved: false
        });

        getCollaborativeContribution.mockResolvedValue(persistedAssignment);

        const { unmount } = render(
            <CollaborativePuzzle
                sessionId={SESSION_ID}
                puzzle={COLLAB_PUZZLE}
            />
        );

        expect(
            await screen.findByText('What surname appears on the signed letter?')
        ).toBeInTheDocument();

        unmount();

        // Simulate player reconnecting and re-mounting the component.
        render(
            <CollaborativePuzzle
                sessionId={SESSION_ID}
                puzzle={COLLAB_PUZZLE}
            />
        );

        expect(
            await screen.findByText('What surname appears on the signed letter?')
        ).toBeInTheDocument();
        expect(
            screen.getByText('Contribution solved')
        ).toBeInTheDocument();
        expect(
            screen.getByText('Attempts: 2')
        ).toBeInTheDocument();
        expect(
            screen.getByText('1 / 2 contributions completed')
        ).toBeInTheDocument();
        expect(getCollaborativeContribution).toHaveBeenCalledTimes(2);
    });

    it('displays an error state and supports retry when loading fails', async () => {
        getCollaborativeContribution
            .mockRejectedValueOnce(
                Object.assign(new Error('Server unavailable.'), { status: 503 })
            )
            .mockResolvedValueOnce(createContributionResponse());

        render(
            <CollaborativePuzzle
                sessionId={SESSION_ID}
                puzzle={COLLAB_PUZZLE}
            />
        );

        expect(
            await screen.findByText('Server unavailable.')
        ).toBeInTheDocument();

        fireEvent.click(
            screen.getByRole('button', { name: 'Retry' })
        );

        expect(
            await screen.findByText('What year appears in the archive ledger?')
        ).toBeInTheDocument();
    });
});