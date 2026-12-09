import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';

import RoomPuzzles from './RoomPuzzles';

vi.mock('./CollaborativePuzzle', () => ({
    default: ({ sessionId, puzzle, syncVersion }) => (
        <div
            data-testid="collaborative-puzzle"
            data-session-id={sessionId}
            data-puzzle-id={puzzle.id}
            data-sync-version={syncVersion}
        >
            {puzzle.question}
        </div>
    )
}));

function createPuzzleState(overrides = {}) {
    return {
        puzzles: [],
        answers: {},
        results: {},
        submissionErrors: {},
        loading: false,
        loadError: null,
        available: true,
        contextLoading: false,
        contextLoadError: null,
        hasCurrentContextData: true,
        submittingId: null,
        handleAnswerChange: vi.fn(),
        submitAnswer: vi.fn(),
        reloadPuzzles: vi.fn(),
        ...overrides
    };
}

describe('RoomPuzzles', () => {
    it('shows an unavailable state when puzzle data is missing', () => {
        render(<RoomPuzzles puzzleState={null} />);

        expect(
            screen.getByText('Puzzles unavailable')
        ).toBeInTheDocument();
    });

    it('shows an unavailable state when the room context is invalid', () => {
        render(
            <RoomPuzzles
                puzzleState={createPuzzleState({
                    available: false
                })}
            />
        );

        expect(
            screen.getByText('Select an available room to view its puzzles.')
        ).toBeInTheDocument();
    });

    it('shows a loading state during the initial request', () => {
        render(
            <RoomPuzzles
                puzzleState={createPuzzleState({
                    loading: true,
                    contextLoading: true,
                    hasCurrentContextData: false
                })}
            />
        );

        expect(
            screen.getByText('Loading room puzzles...')
        ).toBeInTheDocument();
    });

    it('shows an error state and allows retrying', () => {
        const reloadPuzzles = vi.fn();

        render(
            <RoomPuzzles
                puzzleState={createPuzzleState({
                    loading: false,
                    loadError: 'Failed to load puzzles.',
                    contextLoadError: 'Failed to load puzzles.',
                    hasCurrentContextData: false,
                    reloadPuzzles
                })}
            />
        );

        expect(
            screen.getByText('Failed to load puzzles.')
        ).toBeInTheDocument();

        fireEvent.click(
            screen.getByRole('button', { name: 'Retry' })
        );

        expect(reloadPuzzles).toHaveBeenCalledTimes(1);
    });

    it('shows the empty state when no puzzles exist', () => {
        render(
            <RoomPuzzles
                puzzleState={createPuzzleState()}
            />
        );

        expect(
            screen.getByText('No puzzles available')
        ).toBeInTheDocument();
    });

    it('distinguishes rooms that only contain non-question puzzles', () => {
        render(
            <RoomPuzzles
                puzzleState={createPuzzleState({
                    puzzles: [
                        {
                            id: 'external-1',
                            type: 'EXTERNAL_DATA'
                        }
                    ]
                })}
            />
        );

        expect(
            screen.getByText('No classic puzzles in this room')
        ).toBeInTheDocument();
    });

    it('renders existing QUESTION puzzles normally', () => {
        render(
            <RoomPuzzles
                puzzleState={createPuzzleState({
                    puzzles: [
                        {
                            id: 'question-1',
                            type: 'QUESTION',
                            question: 'Who is the suspect?',
                            attemptsUsed: 0,
                            solved: false
                        }
                    ]
                })}
            />
        );

        expect(
            screen.getByText('Who is the suspect?')
        ).toBeInTheDocument();

        expect(
            screen.getByRole('button', {
                name: 'Submit Answer'
            })
        ).toBeInTheDocument();
    });

    it('renders COLLABORATIVE puzzles via the CollaborativePuzzle component', () => {
        render(
            <RoomPuzzles
                sessionId="session-79"
                syncVersion={3}
                puzzleState={createPuzzleState({
                    puzzles: [
                        {
                            id: 'collab-1',
                            type: 'COLLABORATIVE',
                            question: 'Work together to solve this.',
                            attemptsUsed: 0,
                            solved: false
                        }
                    ]
                })}
            />
        );

        const collab = screen.getByTestId('collaborative-puzzle');
        expect(collab).toBeInTheDocument();
        expect(collab).toHaveAttribute('data-session-id', 'session-79');
        expect(collab).toHaveAttribute('data-puzzle-id', 'collab-1');
        expect(collab).toHaveAttribute('data-sync-version', '3');
        expect(collab).toHaveTextContent('Work together to solve this.');
    });

    it('preserves the answer submission behavior', () => {
        const handleAnswerChange = vi.fn();
        const submitAnswer = vi.fn();

        render(
            <RoomPuzzles
                puzzleState={createPuzzleState({
                    puzzles: [
                        {
                            id: 'question-1',
                            type: 'QUESTION',
                            question: 'Who is the suspect?',
                            attemptsUsed: 0,
                            solved: false
                        }
                    ],
                    answers: {
                        'question-1': 'John'
                    },
                    handleAnswerChange,
                    submitAnswer
                })}
            />
        );

        fireEvent.click(
            screen.getByRole('button', {
                name: 'Submit Answer'
            })
        );

        expect(submitAnswer).toHaveBeenCalledWith('question-1');
    });

    it('shows existing puzzles when a refresh fails', () => {
        render(
            <RoomPuzzles
                puzzleState={createPuzzleState({
                    puzzles: [
                        {
                            id: 'question-1',
                            type: 'QUESTION',
                            question: 'Existing question',
                            attemptsUsed: 1
                        }
                    ],
                    loadError: 'Refresh failed.',
                    contextLoadError: 'Refresh failed.'
                })}
            />
        );

        expect(
            screen.getByText('Refresh failed.')
        ).toBeInTheDocument();

        expect(
            screen.getByText('Existing question')
        ).toBeInTheDocument();
    });
});