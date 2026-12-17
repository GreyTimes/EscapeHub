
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

import ExternalDataPuzzle from './ExternalDataPuzzle';
import { searchExternalPuzzle } from './puzzleApi';

vi.mock('./puzzleApi', () => ({
    searchExternalPuzzle: vi.fn()
}));

const SESSION_ID = 'session-123';

const WIKIDATA_PUZZLE = {
    id: 'wikidata-puzzle-1',
    type: 'EXTERNAL_DATA',
    question: 'What is the Wikidata identifier for Douglas Adams?',
    finalPuzzle: false,
    solved: false,
    attemptsUsed: 0,
    externalSource: 'WIKIDATA',
    externalQuery: 'Douglas Adams'
};

const OPEN_LIBRARY_PUZZLE = {
    id: 'open-library-puzzle-1',
    type: 'EXTERNAL_DATA',
    question: "What is the title of Tolkien's novel about a hobbit?",
    finalPuzzle: false,
    solved: false,
    attemptsUsed: 0,
    externalSource: 'OPEN_LIBRARY',
    externalQuery: 'The Hobbit J. R. R. Tolkien'
};

function createPuzzleState(overrides = {}) {
    return {
        puzzles: [WIKIDATA_PUZZLE],
        answers: {},
        results: {},
        submissionErrors: {},
        loading: false,
        loadError: null,
        submittingId: null,
        handleAnswerChange: vi.fn(),
        submitAnswer: vi.fn(),
        reloadPuzzles: vi.fn(),
        ...overrides
    };
}

function renderExternalPuzzle({
                                  puzzle = WIKIDATA_PUZZLE,
                                  puzzleStateOverrides = {}
                              } = {}) {
    const puzzleState = createPuzzleState({
        puzzles: [puzzle],
        ...puzzleStateOverrides
    });

    const view = render(
        <ExternalDataPuzzle
            sessionId={SESSION_ID}
            puzzleState={puzzleState}
        />
    );

    return {
        ...view,
        puzzleState
    };
}

describe('ExternalDataPuzzle', () => {
    beforeEach(() => {
        vi.clearAllMocks();
        searchExternalPuzzle.mockReset();
    });

    describe('Puzzle rendering', () => {
        it('renders the Wikidata puzzle correctly', () => {
            renderExternalPuzzle();

            expect(
                screen.getByText('What is the Wikidata identifier for Douglas Adams?')
            ).toBeInTheDocument();

            expect(
                screen.getByText('Wikidata')
            ).toBeInTheDocument();

            expect(
                screen.getByText('Douglas Adams')
            ).toBeInTheDocument();

            expect(
                screen.getByText('EXTERNAL DATA PUZZLE')
            ).toBeInTheDocument();
        });

        it('renders an Open Library puzzle correctly', () => {
            renderExternalPuzzle({
                puzzle: OPEN_LIBRARY_PUZZLE
            });

            expect(
                screen.getByText('Open Library')
            ).toBeInTheDocument();

            expect(
                screen.getByText("What is the title of Tolkien's novel about a hobbit?")
            ).toBeInTheDocument();

            expect(
                screen.getByDisplayValue('The Hobbit J. R. R. Tolkien')
            ).toBeInTheDocument();
        });

        it('renders the empty state when no external puzzles exist', () => {
            renderExternalPuzzle({
                puzzleStateOverrides: {
                    puzzles: []
                }
            });

            expect(
                screen.getByText('No external data puzzles in this room.')
            ).toBeInTheDocument();
        });

        it('renders the loading state', () => {
            renderExternalPuzzle({
                puzzleStateOverrides: {
                    puzzles: [],
                    loading: true
                }
            });

            expect(
                screen.getByText('Loading external data puzzles...')
            ).toBeInTheDocument();
        });

        it('renders the loading error and allows retrying', () => {
            const reloadPuzzles = vi.fn();

            renderExternalPuzzle({
                puzzleStateOverrides: {
                    puzzles: [],
                    loadError: 'Failed to load puzzles.',
                    reloadPuzzles
                }
            });

            expect(
                screen.getByRole('alert')
            ).toHaveTextContent('Failed to load puzzles.');

            fireEvent.click(
                screen.getByRole('button', { name: 'Retry' })
            );

            expect(reloadPuzzles).toHaveBeenCalledOnce();
        });
    });

    describe('Player-controlled search', () => {
        it('submits a Wikidata search using the entered query', async () => {
            searchExternalPuzzle.mockResolvedValue({
                puzzleId: WIKIDATA_PUZZLE.id,
                source: 'WIKIDATA',
                query: 'Douglas Adams',
                results: [
                    {
                        id: 'Q42',
                        title: 'Douglas Adams',
                        description: 'English writer and humorist',
                        url: 'https://www.wikidata.org/wiki/Q42',
                        authors: [],
                        firstPublishYear: null,
                        editionCount: null
                    }
                ]
            });

            renderExternalPuzzle();

            const searchInput = screen.getByRole(
                'textbox',
                { name: 'Search Wikidata' }
            );

            fireEvent.change(searchInput, {
                target: { value: 'Douglas Adams' }
            });

            fireEvent.click(
                screen.getByRole('button', { name: 'Search' })
            );

            await waitFor(() => {
                expect(searchExternalPuzzle).toHaveBeenCalledWith(
                    SESSION_ID,
                    WIKIDATA_PUZZLE.id,
                    'Douglas Adams'
                );
            });

            expect(
                await screen.findByText('English writer and humorist')
            ).toBeInTheDocument();

            expect(
                screen.getByText('Q42')
            ).toBeInTheDocument();

            expect(
                screen.getByRole('link', {
                    name: 'Open original result'
                })
            ).toHaveAttribute(
                'href',
                'https://www.wikidata.org/wiki/Q42'
            );
        });

        it('submits an Open Library search and displays book information', async () => {
            searchExternalPuzzle.mockResolvedValue({
                puzzleId: OPEN_LIBRARY_PUZZLE.id,
                source: 'OPEN_LIBRARY',
                query: 'The Hobbit',
                results: [
                    {
                        id: '/works/OL123W',
                        title: 'The Hobbit',
                        description: null,
                        url: 'https://openlibrary.org/works/OL123W',
                        authors: ['J. R. R. Tolkien'],
                        firstPublishYear: 1937,
                        editionCount: 150
                    }
                ]
            });

            renderExternalPuzzle({
                puzzle: OPEN_LIBRARY_PUZZLE
            });

            const searchInput = screen.getByRole(
                'textbox',
                { name: 'Search Open Library' }
            );

            fireEvent.change(searchInput, {
                target: { value: 'The Hobbit' }
            });

            fireEvent.click(
                screen.getByRole('button', { name: 'Search' })
            );

            expect(
                await screen.findByText('J. R. R. Tolkien', {
                    exact: false
                })
            ).toBeInTheDocument();

            expect(
                screen.getByText('Published: 1937')
            ).toBeInTheDocument();

            expect(
                screen.getByText('Editions: 150')
            ).toBeInTheDocument();

            expect(
                screen.queryByText('/works/OL123W')
            ).not.toBeInTheDocument();
        });

        it('preserves the entered query while searching', async () => {
            let resolveSearch;

            searchExternalPuzzle.mockImplementation(
                () => new Promise((resolve) => {
                    resolveSearch = resolve;
                })
            );

            renderExternalPuzzle();

            const searchInput = screen.getByRole(
                'textbox',
                { name: 'Search Wikidata' }
            );

            fireEvent.change(searchInput, {
                target: { value: 'Douglas Adams' }
            });

            fireEvent.click(
                screen.getByRole('button', { name: 'Search' })
            );

            expect(
                screen.getByDisplayValue('Douglas Adams')
            ).toBeInTheDocument();

            expect(
                screen.getByRole('button', { name: 'Searching...' })
            ).toBeDisabled();

            resolveSearch({
                puzzleId: WIKIDATA_PUZZLE.id,
                source: 'WIKIDATA',
                query: 'Douglas Adams',
                results: []
            });

            expect(
                await screen.findByText(
                    'No results found. Try a different search query.'
                )
            ).toBeInTheDocument();

            expect(
                screen.getByDisplayValue('Douglas Adams')
            ).toBeInTheDocument();
        });

        it('displays an empty-results message', async () => {
            searchExternalPuzzle.mockResolvedValue({
                puzzleId: WIKIDATA_PUZZLE.id,
                source: 'WIKIDATA',
                query: 'Unknown entity',
                results: []
            });

            renderExternalPuzzle();

            fireEvent.change(
                screen.getByRole('textbox', {
                    name: 'Search Wikidata'
                }),
                {
                    target: { value: 'Unknown entity' }
                }
            );

            fireEvent.click(
                screen.getByRole('button', { name: 'Search' })
            );

            expect(
                await screen.findByText(
                    'No results found. Try a different search query.'
                )
            ).toBeInTheDocument();
        });

        it('clears previous results when the search query changes', async () => {
            searchExternalPuzzle.mockResolvedValue({
                puzzleId: WIKIDATA_PUZZLE.id,
                source: 'WIKIDATA',
                query: 'Douglas Adams',
                results: [
                    {
                        id: 'Q42',
                        title: 'Douglas Adams',
                        description: 'English writer',
                        url: 'https://www.wikidata.org/wiki/Q42'
                    }
                ]
            });

            renderExternalPuzzle();

            const searchInput = screen.getByRole(
                'textbox',
                { name: 'Search Wikidata' }
            );

            fireEvent.change(searchInput, {
                target: { value: 'Douglas Adams' }
            });

            fireEvent.click(
                screen.getByRole('button', { name: 'Search' })
            );

            expect(
                await screen.findByText('English writer')
            ).toBeInTheDocument();

            fireEvent.change(searchInput, {
                target: { value: 'Isaac Newton' }
            });

            expect(
                screen.queryByText('English writer')
            ).not.toBeInTheDocument();
        });
    });

    describe('Search error handling', () => {
        it('displays a temporary failure and supports retry', async () => {
            searchExternalPuzzle
                .mockRejectedValueOnce(
                    Object.assign(
                        new Error('External service unavailable.'),
                        { status: 503 }
                    )
                )
                .mockResolvedValueOnce({
                    puzzleId: WIKIDATA_PUZZLE.id,
                    source: 'WIKIDATA',
                    query: 'Douglas Adams',
                    results: [
                        {
                            id: 'Q42',
                            title: 'Douglas Adams',
                            description: 'English writer',
                            url: 'https://www.wikidata.org/wiki/Q42'
                        }
                    ]
                });

            renderExternalPuzzle();

            const searchInput = screen.getByRole(
                'textbox',
                { name: 'Search Wikidata' }
            );

            fireEvent.change(searchInput, {
                target: { value: 'Douglas Adams' }
            });

            fireEvent.click(
                screen.getByRole('button', { name: 'Search' })
            );

            expect(
                await screen.findByText('Temporary search failure')
            ).toBeInTheDocument();

            expect(
                screen.getByText('Your search query has been preserved. You can retry.')
            ).toBeInTheDocument();

            expect(
                screen.getByDisplayValue('Douglas Adams')
            ).toBeInTheDocument();

            fireEvent.click(
                screen.getByRole('button', {
                    name: 'Retry Search'
                })
            );

            expect(
                await screen.findByText('English writer')
            ).toBeInTheDocument();

            expect(searchExternalPuzzle).toHaveBeenCalledTimes(2);
        });

        it('does not label a client error as retryable', async () => {
            searchExternalPuzzle.mockRejectedValue(
                Object.assign(
                    new Error('Invalid search request.'),
                    { status: 400 }
                )
            );

            renderExternalPuzzle();

            fireEvent.change(
                screen.getByRole('textbox', {
                    name: 'Search Wikidata'
                }),
                {
                    target: { value: 'Invalid query' }
                }
            );

            fireEvent.click(
                screen.getByRole('button', { name: 'Search' })
            );

            expect(
                await screen.findByText('Search failed')
            ).toBeInTheDocument();

            expect(
                screen.getByRole('button', { name: 'Search' })
            ).toBeInTheDocument();
        });
    });

    describe('Answer submission', () => {
        it("submits the player's answer through the shared puzzle state", () => {
        const submitAnswer = vi.fn();

        renderExternalPuzzle({
            puzzleStateOverrides: {
                answers: {
                    [WIKIDATA_PUZZLE.id]: 'Q42'
                },
                submitAnswer
            }
        });

        fireEvent.click(
            screen.getByRole('button', {
                name: 'Submit Answer'
            })
        );

        expect(submitAnswer).toHaveBeenCalledWith(
            WIKIDATA_PUZZLE.id
        );
    });

    it('displays a successful answer result', () => {
        renderExternalPuzzle({
            puzzleStateOverrides: {
                results: {
                    [WIKIDATA_PUZZLE.id]: {
                        correct: true,
                        solved: true,
                        attemptsUsed: 1,
                        missionCompleted: false,
                        message: 'Correct!'
                    }
                }
            }
        });

        expect(
            screen.getByText('Correct answer')
        ).toBeInTheDocument();

        expect(
            screen.getByText('Correct!')
        ).toBeInTheDocument();
    });

    it('displays an incorrect answer result', () => {
        renderExternalPuzzle({
            puzzleStateOverrides: {
                results: {
                    [WIKIDATA_PUZZLE.id]: {
                        correct: false,
                        solved: false,
                        attemptsUsed: 1,
                        missionCompleted: false,
                        message: 'Wrong answer. Try again.'
                    }
                }
            }
        });

        expect(
            screen.getByText('Incorrect answer')
        ).toBeInTheDocument();

        expect(
            screen.getByText('Wrong answer. Try again.')
        ).toBeInTheDocument();
    });

    it('displays the solved state', () => {
        renderExternalPuzzle({
            puzzle: {
                ...WIKIDATA_PUZZLE,
                solved: true,
                attemptsUsed: 1
            }
        });

        expect(
            screen.getByText('Puzzle solved')
        ).toBeInTheDocument();

        expect(
            screen.queryByRole('button', {
                name: 'Submit Answer'
            })
        ).not.toBeInTheDocument();
    });

    it('displays mission completion', () => {
        renderExternalPuzzle({
            puzzleStateOverrides: {
                results: {
                    [WIKIDATA_PUZZLE.id]: {
                        correct: true,
                        solved: true,
                        attemptsUsed: 1,
                        missionCompleted: true,
                        message: 'Correct! You completed the mission.'
                    }
                }
            }
        });

        expect(
            screen.getByText('Mission completed!')
        ).toBeInTheDocument();
    });

    it('displays a temporary answer submission failure', () => {
        renderExternalPuzzle({
            puzzleStateOverrides: {
                submissionErrors: {
                    [WIKIDATA_PUZZLE.id]: {
                        message: 'External puzzle data unavailable.',
                        status: 503,
                        retryable: true
                    }
                }
            }
        });

        expect(
            screen.getByText('Temporary failure')
        ).toBeInTheDocument();

        expect(
            screen.getByText(
                'Your answer has been preserved. You can retry without losing an attempt.'
            )
        ).toBeInTheDocument();

        expect(
            screen.getByRole('button', {
                name: 'Retry Submission'
            })
        ).toBeInTheDocument();
    });
});
});
