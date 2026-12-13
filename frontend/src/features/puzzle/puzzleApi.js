import { apiRequest } from '../../services/api';

export async function getRoomPuzzles(sessionId, nodeId) {
    const puzzles = await apiRequest(
        `/sessions/${sessionId}/nodes/${nodeId}/puzzles`
    );

    return puzzles ?? [];
}

export function submitPuzzleAnswer(sessionId, puzzleId, answer) {
    return apiRequest(
        `/sessions/${sessionId}/puzzles/${puzzleId}/answer`,
        {
            method: 'POST',
            body: { answer }
        }
    );
}

export function searchExternalPuzzle(sessionId, puzzleId, query) {
    return apiRequest(
        `/sessions/${sessionId}/puzzles/${puzzleId}/search`,
        {
            method: 'POST',
            body: { query },
            silentError: true
        }
    );
}

export function getCollaborativeContribution(sessionId, puzzleId) {
    return apiRequest(
        `/sessions/${sessionId}/puzzles/${puzzleId}/contribution`,
        {
            silentError: true
        }
    );
}

export function submitCollaborativeContribution(sessionId, puzzleId, answer) {
    return apiRequest(
        `/sessions/${sessionId}/puzzles/${puzzleId}/contributions/submit`,
        {
            method: 'POST',
            body: { answer }
        }
    );
}