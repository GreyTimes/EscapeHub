import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, renderHook, waitFor } from '@testing-library/react';

import useRoomPuzzles from './useRoomPuzzles';
import { getRoomPuzzles, submitPuzzleAnswer } from './puzzleApi';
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
    getRoomPuzzles: vi.fn(),
    submitPuzzleAnswer: vi.fn()
}));

vi.mock('../../services/sessionApi', () => ({
    notifyMissionCompleted: vi.fn()
}));

function puzzle(overrides = {}) {
    return {
        id: 'puzzle-1',
        nodeId: 'room-1',
        question: 'Which word is carved above the door?',
        type: 'QUESTION',
        solved: false,
        attemptsUsed: 1,
        ...overrides
    };
}

async function renderRoom() {
    const onProgressChanged = vi.fn();

    const hook = renderHook(() =>
        useRoomPuzzles({
            sessionId: 'session-1',
            roomId: 'room-1',
            onProgressChanged
        })
    );

    await waitFor(() => {
        expect(hook.result.current.hasCurrentContextData).toBe(true);
    });

    return { ...hook, onProgressChanged };
}

async function typeAnswer(result, value) {
    act(() => {
        result.current.handleAnswerChange('puzzle-1', value);
    });
}

async function submit(result) {
    await act(async () => {
        await result.current.submitAnswer('puzzle-1');
    });
}

async function sync(result) {
    await act(async () => {
        await result.current.syncPuzzles();
    });
}

async function loseConnectionDuringSubmit(result) {
    submitPuzzleAnswer.mockRejectedValueOnce(new TypeError('Failed to fetch'));

    await typeAnswer(result, 'Lantern');
    await submit(result);

    expect(result.current.submissionErrors['puzzle-1'].message).toBe(
        UNCONFIRMED_SUBMISSION_MESSAGE
    );
}

describe('useRoomPuzzles reconnection', () => {
    beforeEach(() => {
        getRoomPuzzles.mockReset();
        submitPuzzleAnswer.mockReset();
        getRoomPuzzles.mockResolvedValueOnce([puzzle()]);
    });

    afterEach(() => {
        resetConnectionState();
    });

    it('marks an unconfirmed answer, keeps it and reports the connection problem', async () => {
        const { result } = await renderRoom();

        await loseConnectionDuringSubmit(result);

        expect(result.current.answers['puzzle-1']).toBe('Lantern');
        expect(result.current.submissionErrors['puzzle-1'].retryable).toBe(false);
        expect(getConnectionState().status).toBe(CONNECTION_STATUS.RECONNECTING);
    });

    it('confirms a solved puzzle after reconnecting without sending the answer again', async () => {
        const { result } = await renderRoom();

        await loseConnectionDuringSubmit(result);

        act(() => {
            reportConnectionSuccess();
        });

        getRoomPuzzles.mockResolvedValueOnce([puzzle({ solved: true, attemptsUsed: 2 })]);
        await sync(result);

        expect(result.current.results['puzzle-1'].message).toBe(SAVED_BEFORE_DISCONNECT_MESSAGE);
        expect(result.current.submissionErrors['puzzle-1']).toBeUndefined();
        expect(result.current.answers['puzzle-1']).toBe('');
        expect(result.current.puzzles[0].solved).toBe(true);
        expect(submitPuzzleAnswer).toHaveBeenCalledTimes(1);
    });

    it('reports a wrong answer that reached the server before the connection dropped', async () => {
        const { result } = await renderRoom();

        await loseConnectionDuringSubmit(result);
        act(() => {
            reportConnectionSuccess();
        });

        getRoomPuzzles.mockResolvedValueOnce([puzzle({ attemptsUsed: 2 })]);
        await sync(result);

        expect(result.current.results['puzzle-1'].message).toBe(RECEIVED_BUT_WRONG_MESSAGE);
        expect(result.current.results['puzzle-1'].correct).toBe(false);
        expect(submitPuzzleAnswer).toHaveBeenCalledTimes(1);
    });

    it('allows sending again when the answer never reached the server', async () => {
        const { result } = await renderRoom();

        await loseConnectionDuringSubmit(result);
        act(() => {
            reportConnectionSuccess();
        });

        getRoomPuzzles.mockResolvedValueOnce([puzzle({ attemptsUsed: 1 })]);
        await sync(result);

        expect(result.current.submissionErrors['puzzle-1'].message).toBe(NOT_RECEIVED_MESSAGE);
        expect(result.current.answers['puzzle-1']).toBe('Lantern');

        submitPuzzleAnswer.mockResolvedValueOnce({
            puzzleId: 'puzzle-1',
            correct: true,
            solved: true,
            attemptsUsed: 2,
            missionCompleted: false,
            message: 'Correct!'
        });

        await submit(result);

        expect(submitPuzzleAnswer).toHaveBeenCalledTimes(2);
        expect(result.current.results['puzzle-1'].solved).toBe(true);
    });

    it('ignores a second submission while the first answer is unconfirmed', async () => {
        const { result } = await renderRoom();

        await loseConnectionDuringSubmit(result);
        act(() => {
            reportConnectionSuccess();
        });

        await submit(result);

        expect(submitPuzzleAnswer).toHaveBeenCalledTimes(1);
    });

    it('does not send answers while offline', async () => {
        const { result } = await renderRoom();

        act(() => {
            reportBrowserOffline();
        });

        await typeAnswer(result, 'Lantern');
        await submit(result);

        expect(submitPuzzleAnswer).not.toHaveBeenCalled();
        expect(result.current.submissionErrors['puzzle-1'].message).toBe(OFFLINE_SUBMISSION_MESSAGE);
        expect(result.current.answers['puzzle-1']).toBe('Lantern');
    });

    it('recovers the room puzzles after a failed load once synchronization succeeds', async () => {
        getRoomPuzzles.mockReset();
        getRoomPuzzles.mockRejectedValueOnce(new TypeError('Failed to fetch'));

        const { result } = renderHook(() =>
            useRoomPuzzles({
                sessionId: 'session-1',
                roomId: 'room-1'
            })
        );

        await waitFor(() => {
            expect(result.current.contextLoadError).not.toBeNull();
        });

        getRoomPuzzles.mockResolvedValueOnce([puzzle({ attemptsUsed: 4 })]);
        await sync(result);

        expect(result.current.hasCurrentContextData).toBe(true);
        expect(result.current.contextLoadError).toBeNull();
        expect(result.current.puzzles[0].attemptsUsed).toBe(4);
    });

    it('keeps typed answers when the room is refreshed after reconnecting', async () => {
        const { result } = await renderRoom();

        await typeAnswer(result, 'Half typed');

        getRoomPuzzles.mockResolvedValueOnce([puzzle()]);
        await sync(result);

        expect(result.current.answers['puzzle-1']).toBe('Half typed');
    });
});
