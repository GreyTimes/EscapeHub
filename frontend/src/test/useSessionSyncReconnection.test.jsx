import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, renderHook } from '@testing-library/react';

import useSessionSync from '../hooks/useSessionSync';
import * as sessionApi from '../services/sessionApi';
import { ApiError } from '../services/apiErrorHandler';
import {
    CONNECTION_STATUS,
    getConnectionState,
    resetConnectionState
} from '../services/connectionMonitor';

const INTERVAL = 3000;

function state(version, hasChanges = false, status = 'ACTIVE') {
    return {
        sessionId: 'session-1',
        stateVersion: version,
        status,
        hasChanges
    };
}

function networkError() {
    return new TypeError('Failed to fetch');
}

async function flush() {
    await act(async () => {
        await Promise.resolve();
    });
}

async function advance(ms) {
    await act(async () => {
        await vi.advanceTimersByTimeAsync(ms);
    });
}

function renderSync(options = {}) {
    return renderHook(() =>
        useSessionSync({
            sessionId: 'session-1',
            enabled: true,
            intervalMs: INTERVAL,
            maxRetryDelayMs: 15000,
            ...options
        })
    );
}

describe('useSessionSync reconnection', () => {
    beforeEach(() => {
        vi.useFakeTimers();
    });

    afterEach(() => {
        vi.restoreAllMocks();
        vi.useRealTimers();
        resetConnectionState();
    });

    it('detects a lost connection and marks it offline after repeated failures', async () => {
        vi.spyOn(sessionApi, 'getSessionState')
            .mockResolvedValueOnce(state(1))
            .mockRejectedValue(networkError());

        renderSync();
        await flush();

        expect(getConnectionState().status).toBe(CONNECTION_STATUS.CONNECTED);

        await advance(INTERVAL);
        expect(getConnectionState().status).toBe(CONNECTION_STATUS.RECONNECTING);
        expect(getConnectionState().failures).toBe(1);

        await advance(INTERVAL);
        expect(getConnectionState().status).toBe(CONNECTION_STATUS.RECONNECTING);

        await advance(2 * INTERVAL);
        expect(getConnectionState().status).toBe(CONNECTION_STATUS.OFFLINE);
        expect(getConnectionState().failures).toBe(3);
    });

    it('retries failed synchronization with a growing delay', async () => {
        const getState = vi.spyOn(sessionApi, 'getSessionState')
            .mockResolvedValueOnce(state(1))
            .mockRejectedValue(networkError());

        renderSync();
        await flush();
        expect(getState).toHaveBeenCalledTimes(1);

        await advance(INTERVAL);
        expect(getState).toHaveBeenCalledTimes(2);

        await advance(INTERVAL - 1);
        expect(getState).toHaveBeenCalledTimes(2);
        await advance(1);
        expect(getState).toHaveBeenCalledTimes(3);

        await advance(2 * INTERVAL - 1);
        expect(getState).toHaveBeenCalledTimes(3);
        await advance(1);
        expect(getState).toHaveBeenCalledTimes(4);

        await advance(4 * INTERVAL - 1);
        expect(getState).toHaveBeenCalledTimes(4);
        await advance(1);
        expect(getState).toHaveBeenCalledTimes(5);

        await advance(15000);
        expect(getState).toHaveBeenCalledTimes(6);

        await advance(15000);
        expect(getState).toHaveBeenCalledTimes(7);
    });

    it('recovers the latest backend state after reconnecting even without new changes', async () => {
        const onStateChange = vi.fn();
        const onReconnect = vi.fn();

        vi.spyOn(sessionApi, 'getSessionState')
            .mockResolvedValueOnce(state(4))
            .mockRejectedValueOnce(networkError())
            .mockRejectedValueOnce(networkError())
            .mockResolvedValueOnce(state(4, false));

        const { result } = renderSync({ onStateChange, onReconnect });
        await flush();

        await advance(INTERVAL);
        await advance(INTERVAL);
        expect(result.current.syncVersion).toBe(0);
        expect(onReconnect).not.toHaveBeenCalled();

        await advance(2 * INTERVAL);

        expect(getConnectionState().status).toBe(CONNECTION_STATUS.CONNECTED);
        expect(result.current.syncVersion).toBe(1);
        expect(result.current.recoveryCount).toBe(1);
        expect(result.current.lastState).toEqual(state(4, false));
        expect(onStateChange).toHaveBeenCalledTimes(1);
        expect(onStateChange).toHaveBeenCalledWith(state(4, false), { recovered: true });
        expect(onReconnect).toHaveBeenCalledTimes(1);
    });

    it('continues from the last known version after reconnecting', async () => {
        const getState = vi.spyOn(sessionApi, 'getSessionState')
            .mockResolvedValueOnce(state(7))
            .mockRejectedValueOnce(networkError())
            .mockResolvedValueOnce(state(9, true))
            .mockResolvedValue(state(9));

        renderSync();
        await flush();
        await advance(INTERVAL);
        await advance(INTERVAL);
        await advance(INTERVAL);

        expect(getState).toHaveBeenNthCalledWith(2, 'session-1', 7);
        expect(getState).toHaveBeenNthCalledWith(3, 'session-1', 7);
        expect(getState).toHaveBeenNthCalledWith(4, 'session-1', 9);
    });

    it('returns to the normal interval once the connection is back', async () => {
        const getState = vi.spyOn(sessionApi, 'getSessionState')
            .mockResolvedValueOnce(state(1))
            .mockRejectedValueOnce(networkError())
            .mockRejectedValueOnce(networkError())
            .mockResolvedValue(state(1));

        renderSync();
        await flush();
        await advance(INTERVAL);
        await advance(INTERVAL);
        await advance(2 * INTERVAL);
        expect(getState).toHaveBeenCalledTimes(4);

        await advance(INTERVAL);
        expect(getState).toHaveBeenCalledTimes(5);
    });

    it('keeps polling through many consecutive failures', async () => {
        const onReconnect = vi.fn();
        const getState = vi.spyOn(sessionApi, 'getSessionState')
            .mockResolvedValueOnce(state(1));

        for (let i = 0; i < 12; i += 1) {
            getState.mockRejectedValueOnce(networkError());
        }

        getState.mockResolvedValue(state(2, true));

        const { result } = renderSync({ onReconnect });
        await flush();

        await advance(5 * 60 * 1000);

        expect(getState.mock.calls.length).toBeGreaterThan(13);
        expect(getConnectionState().status).toBe(CONNECTION_STATUS.CONNECTED);
        expect(onReconnect).toHaveBeenCalledTimes(1);
        expect(result.current.syncError).toBeNull();
    });

    it('does not treat permission errors as a lost connection', async () => {
        vi.spyOn(sessionApi, 'getSessionState')
            .mockResolvedValueOnce(state(1))
            .mockRejectedValueOnce(new ApiError('You are not a member of this session.', 403))
            .mockResolvedValue(state(1));

        const { result } = renderSync();
        await flush();
        await advance(INTERVAL);

        expect(result.current.syncError).toBeInstanceOf(ApiError);
        expect(getConnectionState().status).toBe(CONNECTION_STATUS.CONNECTED);
        expect(getConnectionState().failures).toBe(0);
    });

    it('treats server errors as a temporary connection problem', async () => {
        vi.spyOn(sessionApi, 'getSessionState')
            .mockResolvedValueOnce(state(1))
            .mockRejectedValueOnce(new ApiError('down', 503))
            .mockResolvedValue(state(1));

        renderSync();
        await flush();
        await advance(INTERVAL);

        expect(getConnectionState().status).toBe(CONNECTION_STATUS.RECONNECTING);

        await advance(INTERVAL);

        expect(getConnectionState().status).toBe(CONNECTION_STATUS.CONNECTED);
    });

    it('goes offline on the browser offline event and checks again on the online event', async () => {
        const getState = vi.spyOn(sessionApi, 'getSessionState')
            .mockResolvedValue(state(1));

        renderSync();
        await flush();
        expect(getState).toHaveBeenCalledTimes(1);

        await act(async () => {
            window.dispatchEvent(new Event('offline'));
        });

        expect(getConnectionState().status).toBe(CONNECTION_STATUS.OFFLINE);

        await act(async () => {
            window.dispatchEvent(new Event('online'));
            await Promise.resolve();
        });

        expect(getState).toHaveBeenCalledTimes(2);
        expect(getConnectionState().status).toBe(CONNECTION_STATUS.CONNECTED);
    });

    it('retries immediately when asked to', async () => {
        const getState = vi.spyOn(sessionApi, 'getSessionState')
            .mockResolvedValueOnce(state(1))
            .mockRejectedValueOnce(networkError())
            .mockResolvedValue(state(1));

        const { result } = renderSync();
        await flush();
        await advance(INTERVAL);
        expect(getState).toHaveBeenCalledTimes(2);

        await act(async () => {
            await result.current.retryNow();
        });

        expect(getState).toHaveBeenCalledTimes(3);
        expect(getConnectionState().status).toBe(CONNECTION_STATUS.CONNECTED);
        expect(result.current.recoveryCount).toBe(1);
    });

    it('does not send overlapping requests when a retry is requested during a pending poll', async () => {
        let resolvePending;
        const pending = new Promise((resolve) => {
            resolvePending = resolve;
        });

        const getState = vi.spyOn(sessionApi, 'getSessionState')
            .mockResolvedValueOnce(state(1))
            .mockReturnValueOnce(pending)
            .mockResolvedValue(state(1));

        const { result } = renderSync();
        await flush();
        await advance(INTERVAL);
        expect(getState).toHaveBeenCalledTimes(2);

        await act(async () => {
            await result.current.retryNow();
        });

        expect(getState).toHaveBeenCalledTimes(2);

        await act(async () => {
            resolvePending(state(1));
            await pending;
        });
    });

    it('stops retrying and resets the connection state when the session ends', async () => {
        const getState = vi.spyOn(sessionApi, 'getSessionState')
            .mockResolvedValueOnce(state(1))
            .mockRejectedValue(networkError());

        const { unmount } = renderSync();
        await flush();
        await advance(INTERVAL);

        expect(getConnectionState().status).toBe(CONNECTION_STATUS.RECONNECTING);

        unmount();

        expect(getConnectionState().status).toBe(CONNECTION_STATUS.CONNECTED);

        await advance(60000);
        expect(getState).toHaveBeenCalledTimes(2);
    });
});
