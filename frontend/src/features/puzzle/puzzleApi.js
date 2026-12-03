
import { apiRequest } from '../../services/api';

// Mocks are available only in explicitly enabled development sessions.
// Production builds can never activate them.
const EXTERNAL_DATA_MOCKS_ENABLED =
    import.meta.env.DEV &&
    import.meta.env.VITE_ENABLE_EXTERNAL_PUZZLE_MOCKS === 'true';

const MOCK_TEMPORARY_FAILURE_ANSWER = 'MOCK_TEMPORARY_FAILURE_503';

const MOCK_EXTERNAL_PUZZLES = [
    {
        id: '00000000-0000-4000-8000-000000000060',
        type: 'EXTERNAL_DATA',
        question: 'What is the Wikidata identifier (Q-number) for Douglas Adams?',
        finalPuzzle: false,
        solved: false,
        attemptsUsed: 0,
        externalSource: 'WIKIDATA',
        externalQuery: 'Douglas Adams'
    },
    {
        id: '00000000-0000-4000-8000-000000000061',
        type: 'EXTERNAL_DATA',
        question: "What is the title of J. R. R. Tolkien's novel about a hobbit?",
        finalPuzzle: false,
        solved: false,
        attemptsUsed: 0,
        externalSource: 'OPEN_LIBRARY',
        externalQuery: 'The Hobbit J. R. R. Tolkien'
    }
];

const MOCK_EXPECTED_ANSWERS = {
    '00000000-0000-4000-8000-000000000060': 'Q42',
    '00000000-0000-4000-8000-000000000061': 'The Hobbit'
};

const MOCK_PUZZLE_IDS = new Set(
    MOCK_EXTERNAL_PUZZLES.map((puzzle) => puzzle.id)
);

// Development-only in-memory progress.
// Progress resets when the frontend is restarted or refreshed.
const mockProgress = new Map();

function getMockProgressKey(sessionId, puzzleId) {
    return `${sessionId}:${puzzleId}`;
}

function getMockProgress(sessionId, puzzleId) {
    return mockProgress.get(
        getMockProgressKey(sessionId, puzzleId)
    ) ?? {
        attemptsUsed: 0,
        solved: false
    };
}

function normalizeAnswer(answer) {
    return String(answer ?? '')
        .trim()
        .replace(/\s+/g, ' ')
        .toLowerCase();
}

function submitMockPuzzleAnswer(sessionId, puzzleId, answer) {
    const previous = getMockProgress(sessionId, puzzleId);

    if (previous.solved) {
        return Promise.resolve({
            puzzleId,
            correct: true,
            solved: true,
            attemptsUsed: previous.attemptsUsed,
            missionCompleted: false,
            message: 'This puzzle is already solved.'
        });
    }

    // Allows testing the temporary failure and retry interface.
    // This simulated failure never consumes an attempt.
    if (
        normalizeAnswer(answer) ===
        normalizeAnswer(MOCK_TEMPORARY_FAILURE_ANSWER)
    ) {
        const error = new Error(
            'Simulated temporary external data service failure.'
        );

        error.status = 503;

        return Promise.reject(error);
    }

    const expectedAnswer = MOCK_EXPECTED_ANSWERS[puzzleId];

    const correct =
        normalizeAnswer(answer) === normalizeAnswer(expectedAnswer);

    const attemptsUsed = previous.attemptsUsed + 1;

    const progress = {
        attemptsUsed,
        solved: correct
    };

    mockProgress.set(
        getMockProgressKey(sessionId, puzzleId),
        progress
    );

    return Promise.resolve({
        puzzleId,
        correct,
        solved: correct,
        attemptsUsed,
        missionCompleted: false,
        message: correct
            ? 'Correct! External Data Puzzle solved.'
            : 'Wrong answer. Try again.'
    });
}

export async function getRoomPuzzles(sessionId, nodeId) {
    const puzzles = await apiRequest(
        `/sessions/${sessionId}/nodes/${nodeId}/puzzles`
    );

    const roomPuzzles = puzzles ?? [];

    if (!EXTERNAL_DATA_MOCKS_ENABLED) {
        return roomPuzzles;
    }

    // Do not inject mocks when the Backend already provides
    // External Data puzzles for this room.
    const hasExternalPuzzles = roomPuzzles.some(
        (puzzle) => puzzle.type === 'EXTERNAL_DATA'
    );

    if (hasExternalPuzzles) {
        return roomPuzzles;
    }

    const mockPuzzles = MOCK_EXTERNAL_PUZZLES.map((puzzle) => {
        const progress = getMockProgress(sessionId, puzzle.id);

        return {
            ...puzzle,
            attemptsUsed: progress.attemptsUsed,
            solved: progress.solved
        };
    });

    return [
        ...roomPuzzles,
        ...mockPuzzles
    ];
}

export function submitPuzzleAnswer(sessionId, puzzleId, answer) {
    if (
        EXTERNAL_DATA_MOCKS_ENABLED &&
        MOCK_PUZZLE_IDS.has(puzzleId)
    ) {
        return submitMockPuzzleAnswer(
            sessionId,
            puzzleId,
            answer
        );
    }

    return apiRequest(
        `/sessions/${sessionId}/puzzles/${puzzleId}/answer`,
        {
            method: 'POST',
            body: { answer }
        }
    );
}
